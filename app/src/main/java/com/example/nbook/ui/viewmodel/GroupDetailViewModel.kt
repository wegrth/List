package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.GroupColors
import com.example.nbook.data.util.Dates
import com.example.nbook.export.ExportItem
import com.example.nbook.export.ExportContent
import com.example.nbook.export.ExportMode
import com.example.nbook.export.ExportPeriod
import com.example.nbook.export.ExportRequest
import com.example.nbook.export.ExportResult
import com.example.nbook.export.ExportSection
import com.example.nbook.export.TodoImageExporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 清单详情页 UI 状态。 */
data class GroupDetailUiState(
    val groupName: String = "",
    val todos: List<TodoEntity> = emptyList(),
    val loading: Boolean = true,
    val deleted: Boolean = false,
)

/** 顶栏清单名的编辑态。 */
data class GroupNameEditState(
    val editing: Boolean = false,
    val draft: String = "",
    val errorRes: Int? = null,
    val duplicateName: String? = null,
)

/** 导出一次性事件，UI 消费后调用 clearExportEvent 复位。 */
sealed interface ExportEvent {
    data object None : ExportEvent
    data object EmptyList : ExportEvent
    data object NeedsPermission : ExportEvent
    data object PermissionDenied : ExportEvent
    data object Saved : ExportEvent
    data class Failure(val message: String) : ExportEvent
}

/** 删除后待撤销提示（快照保存在 ViewModel 内，UI 只消费标题与 nonce）。 */
data class UndoDeleteState(val title: String, val nonce: Long = System.nanoTime())

/**
 * 清单详情页 ViewModel：groupId 由导航参数经 SavedStateHandle 传入（禁止自定义 Factory）。
 * 进入详情页即触发跨天处理（契约 5.3 第二处触发）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupDetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val groupRepository = container.groupRepository
    private val todoRepository = container.todoRepository
    private val carryOverEngine = container.carryOverEngine

    private val groupId: Long = savedStateHandle.get<Long>(NAV_ARG_GROUP_ID)
        ?: throw IllegalArgumentException("缺少导航参数 groupId")

    /** 路由显式传入的日期（空串 = 未指定，跟随今天）。 */
    private val routeDate: String = savedStateHandle.get<String>(NAV_ARG_DATE).orEmpty()

    /**
     * 当前展示日期（契约 §15.4）：路由显式日期保持固定；未指定时跟随「今天」，
     * 跨午夜后由 refresh() 推进到新的今天并重新订阅 observeByDate。
     */
    private val dateKeyFlow = MutableStateFlow(routeDate.ifBlank { Dates.key() })

    /** 当前展示日期（只读）。 */
    private val currentDateKey: String get() = dateKeyFlow.value

    private val _uiState = MutableStateFlow(GroupDetailUiState())
    val uiState: StateFlow<GroupDetailUiState> = _uiState.asStateFlow()

    /** 最近一次删除的恢复动作（lambda 内联快照类型，避免依赖 T1 的具体快照类名）。 */
    private var restoreDeleted: (suspend () -> Unit)? = null

    private val _undoDelete = MutableStateFlow<UndoDeleteState?>(null)
    val undoDelete: StateFlow<UndoDeleteState?> = _undoDelete.asStateFlow()

    /** 该日已完成 todoId 集合（周期任务完成态以 completions 为准，契约 §16.4B）。 */
    val dayCompletions: StateFlow<Set<Long>> = dateKeyFlow
        .flatMapLatest { key -> todoRepository.observeCompletionsOnDate(key) }
        .map { list -> list.map { it.todoId }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet(),
        )

    private val _nameEdit = MutableStateFlow(GroupNameEditState())
    val nameEdit: StateFlow<GroupNameEditState> = _nameEdit.asStateFlow()

    private val _exportEvent = MutableStateFlow<ExportEvent>(ExportEvent.None)
    val exportEvent: StateFlow<ExportEvent> = _exportEvent.asStateFlow()

    private val _preview = MutableStateFlow<ExportResult.Success?>(null)
    val preview: StateFlow<ExportResult.Success?> = _preview.asStateFlow()

    /**
     * 分组标签色（契约 §21.2）：取该分组 color，未设置时按其在分组列表中的顺序取调色板。
     * 仅用于详情页顶部色标展示，不影响查询。
     */
    val groupTagColor: StateFlow<String> = groupRepository.observeSummaries(Dates.key())
        .map { groups ->
            val index = groups.indexOfFirst { it.groupId == groupId }
            GroupColors.resolve(groups.getOrNull(index)?.color.orEmpty(), index.coerceAtLeast(0))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = GroupColors.resolve("", 0),
        )

    init {
        refresh()
        viewModelScope.launch {
            groupRepository.observeGroup(groupId).collect { group ->
                _uiState.update { state ->
                    state.copy(groupName = group?.name ?: state.groupName, loading = false)
                }
            }
        }
        viewModelScope.launch {
            dateKeyFlow
                .flatMapLatest { key -> todoRepository.observeByDate(groupId, key) }
                .collect { todos ->
                    _uiState.update { state -> state.copy(todos = todos, loading = false) }
                }
        }
    }

    /**
     * 进入详情页 / 跨天刷新：
     * 路由未显式指定日期时，若「今天」已变化则推进订阅日期（跨午夜不卡在昨天）；
     * 跨天处理只在展示今天时执行（历史日期纯只读，引擎本身幂等）。
     */
    fun refresh() {
        viewModelScope.launch {
            val today = Dates.key()
            if (routeDate.isEmpty() && dateKeyFlow.value != today) {
                dateKeyFlow.value = today
            }
            if (dateKeyFlow.value == today) {
                runCatching { carryOverEngine.applyIfNeeded() }
            }
        }
    }

    /** 周期任务区间内已完成次数（data-core dayDoneCountInRange，避免全量计数虚高）。 */
    suspend fun progressDone(todo: TodoEntity): Int = runCatching {
        todoRepository.dayDoneCountInRange(todo.id, todo.durationStart, todo.durationEnd)
    }.getOrDefault(0)

    /** 周期任务区间总次数 = 起止日期闭区间天数。 */
    fun progressTotal(todo: TodoEntity): Int = runCatching {
        if (todo.durationStart.isEmpty() || todo.durationEnd.isEmpty()) {
            0
        } else {
            (ChronoUnit.DAYS.between(
                LocalDate.parse(todo.durationStart),
                LocalDate.parse(todo.durationEnd),
            ) + 1L).toInt()
        }
    }.getOrDefault(0)

    // ---- 待办操作 ----

    fun addTodo(content: String) {
        val text = content.trim()
        if (text.isEmpty() || text.length > TODO_MAX_LENGTH) return
        viewModelScope.launch {
            todoRepository.add(groupId, text, currentDateKey)
        }
    }

    fun toggleTodo(id: Long, done: Boolean) {
        viewModelScope.launch { todoRepository.setDone(id, done) }
    }

    /** 周期任务当天打勾 / 取消（契约 §16.4B）。 */
    fun toggleCycleDone(id: Long, doneOnDate: Boolean) {
        viewModelScope.launch {
            if (doneOnDate) {
                todoRepository.unmarkDayDone(id, currentDateKey)
            } else {
                todoRepository.markDayDone(id, currentDateKey)
            }
        }
    }

    /** 当前页面展示的日期（默认今天）。 */
    val displayDateKey: String get() = dateKeyFlow.value

    /** 删除并保留快照（T1 deleteWithSnapshot），UI 弹 Snackbar 撤销；再次删除时以后一个为准。 */
    fun deleteTodo(id: Long, title: String) {
        viewModelScope.launch {
            val snapshot = runCatching { todoRepository.deleteWithSnapshot(id) }.getOrNull()
                ?: return@launch
            restoreDeleted = { todoRepository.restore(snapshot) }
            _undoDelete.value = UndoDeleteState(title)
        }
    }

    /** 撤销最近一次删除（快照恢复）。 */
    fun undoDelete() {
        val action = restoreDeleted ?: return
        restoreDeleted = null
        _undoDelete.value = null
        viewModelScope.launch { runCatching { action() } }
    }

    /** Snackbar 超时/被顶替时清理撤销入口。 */
    fun clearUndoDelete() {
        restoreDeleted = null
        _undoDelete.value = null
    }

    /** 编辑待办内容（契约 §9.3.4）：调用方保证 trim 后 1..200 字，不改归属日期与清单。 */
    fun updateTodoContent(id: Long, text: String) {
        val content = text.trim()
        if (content.isEmpty() || content.length > TODO_MAX_LENGTH) return
        viewModelScope.launch { todoRepository.updateContent(id, content) }
    }

    // ---- 清单重命名 ----

    fun startRename() {
        _nameEdit.value = GroupNameEditState(editing = true, draft = _uiState.value.groupName)
    }

    fun onRenameDraftChange(value: String) {
        _nameEdit.update { it.copy(draft = value, errorRes = null) }
    }

    fun cancelRename() {
        _nameEdit.value = GroupNameEditState()
    }

    /** 保存重命名：trim 后 1-20 字；与原名称相同视为无变化；重名走二次确认。 */
    fun submitRename() {
        val name = _nameEdit.value.draft.trim()
        when {
            name.length !in NAME_MIN_LENGTH..NAME_MAX_LENGTH ->
                _nameEdit.update { it.copy(errorRes = R.string.group_name_invalid) }

            name == _uiState.value.groupName -> _nameEdit.value = GroupNameEditState()

            else -> viewModelScope.launch {
                if (groupRepository.existsByName(name)) {
                    _nameEdit.update { it.copy(duplicateName = name) }
                } else {
                    doRename(name)
                }
            }
        }
    }

    fun confirmDuplicateRename() {
        val name = _nameEdit.value.duplicateName ?: return
        viewModelScope.launch { doRename(name) }
    }

    fun cancelDuplicateRename() {
        _nameEdit.update { it.copy(duplicateName = null) }
    }

    fun clearRenameError() {
        _nameEdit.update { it.copy(errorRes = null) }
    }

    private suspend fun doRename(name: String) {
        groupRepository.rename(groupId, name)
        _nameEdit.value = GroupNameEditState()
    }

    // ---- 删除清单（二次确认由 UI 弹窗完成）----

    fun deleteGroup() {
        viewModelScope.launch {
            groupRepository.delete(groupId)
            _uiState.update { it.copy(deleted = true) }
        }
    }

    // ---- 导出 ----

    /**
     * 导出（契约 §9.3.5）：
     * TODAY = 单节（今日）；ALL = 读取全部日期，按 date DESC 分组、组内 createdAt ASC，每日期一节（含已完成）。
     * 无任何待办 → EmptyList 事件（Toast 提示，不生成图片）。
     */
    fun export(mode: ExportMode = ExportMode.TODAY) {
        viewModelScope.launch {
            val state = _uiState.value
            val sections = when (mode) {
                ExportMode.TODAY -> {
                    val items = state.todos.map { todo -> exportItemOf(todo) }
                    if (items.isEmpty()) {
                        emptyList()
                    } else {
                        listOf(
                            ExportSection(
                                dateText = Dates.chineseDate(Dates.parse(currentDateKey)),
                                items = items,
                            ),
                        )
                    }
                }

                ExportMode.ALL -> buildAllSections()
                // 详情页不提供多选合并导出（列表页多选使用 MERGED），兜底按「全部」处理
                ExportMode.MERGED -> buildAllSections()
            }
            if (sections.sumOf { section -> section.items.size } == 0) {
                _exportEvent.value = ExportEvent.EmptyList
                return@launch
            }
            // 标题（契约 §17A）：单组今日 = 清单名；全部日期 = 「全部清单」
            val title = when (mode) {
                ExportMode.TODAY -> state.groupName
                ExportMode.ALL, ExportMode.MERGED ->
                    getApplication<Application>().getString(R.string.export_title_all_groups)
            }
            val request = ExportRequest(
                title = title,
                content = ExportContent.Days(sections),
                footerText = getApplication<Application>().getString(R.string.export_footer),
            )
            when (val result = TodoImageExporter.export(getApplication(), request, mode)) {
                is ExportResult.Success -> {
                    _preview.value = result
                    _exportEvent.value = ExportEvent.Saved
                }

                ExportResult.Empty -> _exportEvent.value = ExportEvent.EmptyList
                ExportResult.PermissionRequired -> _exportEvent.value = ExportEvent.NeedsPermission
                is ExportResult.Failure -> _exportEvent.value = ExportEvent.Failure(result.message)
            }
        }
    }

    /**
     * 全部导出分节：repository 已按 date DESC、createdAt ASC 返回，groupBy 保持该顺序。
     * 周期任务的日期归属取 durationStart（区间语义），区间标签由 exportItemOf 放到标题后缀。
     */
    private suspend fun buildAllSections(): List<ExportSection> =
        todoRepository.loadAllForGroup(groupId)
            .groupBy { todo ->
                ExportPeriod.aggregationDateKey(todo.date, todo.durationStart, todo.durationEnd)
            }
            .map { (groupKey, todos) ->
                ExportSection(
                    dateText = Dates.chineseDate(Dates.parse(groupKey)),
                    items = todos.map { todo -> exportItemOf(todo) },
                )
            }

    /**
     * 构造导出条目（契约周期语义）：周期任务标题后缀区间「（11.26–01.14）」，导出恒按未完成；
     * 备注只放用户备注，不再拼区间；非周期任务保持原样。
     */
    private fun exportItemOf(todo: TodoEntity): ExportItem = ExportItem(
        text = todo.content,
        done = ExportPeriod.exportDone(todo.durationStart, todo.durationEnd, todo.isDone),
        note = todo.note,
        subtitle = ExportPeriod.titleSuffix(todo.durationStart, todo.durationEnd),
    )

    fun onPermissionDenied() {
        _exportEvent.value = ExportEvent.PermissionDenied
    }

    fun clearExportEvent() {
        _exportEvent.value = ExportEvent.None
    }

    fun dismissPreview() {
        _preview.value = null
    }

    private companion object {
        const val NAV_ARG_GROUP_ID = "groupId"
        const val NAV_ARG_DATE = "date"
        const val NAME_MIN_LENGTH = 1
        const val NAME_MAX_LENGTH = 20
        const val TODO_MAX_LENGTH = 200
    }
}
