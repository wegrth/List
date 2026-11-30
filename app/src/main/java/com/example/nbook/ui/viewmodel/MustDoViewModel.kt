package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.data.entity.MustDoEntity
import com.example.nbook.data.entity.TodoDayCompletionEntity
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.TodoOrdering
import com.example.nbook.data.util.Dates
import com.example.nbook.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** 必做内容长度上限（契约 §10.2：content 1..200）。 */
const val MUST_DO_CONTENT_MAX_LENGTH = 200

/** 周一..周五（契约 §10.2：weekday ∈ 1..5）。 */
private val MUST_DO_WEEKDAYS = 1..5

/** 表格单元格条目类型（契约 §18.3 四种状态样式）。 */
enum class DayEntryKind {
    /** 周期任务（紫 #8687E7，完成态看当天 completion）。 */
    PERIODIC,

    /** 正常清单任务（主色蓝，完成态看 isDone）。 */
    NORMAL,

    /** 每周必做（橙 #FFA500，不判定完成）。 */
    MUST_DO,
}

/** 单元格内一条任务/必做项。 */
data class DayEntry(
    val id: Long,
    val title: String,
    val kind: DayEntryKind,
    val done: Boolean,
)

/** 月历单元格：42 格（6 周 × 7 列）。 */
data class MonthCell(
    val dateKey: String,
    val day: Int,
    val inMonth: Boolean,
    val isToday: Boolean,
    val entries: List<DayEntry>,
)

/** 必做星页 UI 状态（契约 §18：月历表格）。 */
data class MustDoUiState(
    val year: Int = LocalDate.now().year,
    val month: Int = LocalDate.now().monthValue,
    val todayKey: String = Dates.key(),
    val todayInMonth: Boolean = false,
    val cells: List<MonthCell> = emptyList(),
    /** 必做定义列表（长按编辑用，来源 observeAll，UI 不留副本）。 */
    val mustDos: List<MustDoEntity> = emptyList(),
    val loading: Boolean = true,
)

/** 必做项编辑弹窗状态（标题 / 星期几 / 时间）。 */
data class MustDoEditState(
    val visible: Boolean = false,
    val id: Long = 0L,
    val content: String = "",
    val weekday: Int = 1,
    val hour: Int = 9,
    val minute: Int = 0,
    val error: Boolean = false,
)

/** 新建必做项弹窗状态。 */
data class MustDoAddState(
    val visible: Boolean = false,
    val content: String = "",
    val weekday: Int = 1,
    val hour: Int = 9,
    val minute: Int = 0,
    val error: Boolean = false,
)

/** combine 中间态。 */
private data class MonthData(
    val month: YearMonth,
    val gridStart: LocalDate,
    val todos: List<TodoEntity>,
    val completions: List<TodoDayCompletionEntity>,
    val mustDos: List<MustDoEntity>,
)

/**
 * 必做星页 ViewModel（契约 §18）：
 * 月历表格数据 = observeTodosInRange(网格首尾) + observeCompletionsInRange(同区间) + mustDoRepository.observeAll()，
 * 全部来自 Repository Flow（UI 不留私有缓存）；切月只改查询区间。
 * 必做项编辑走 MustDoRepository.update（定义级修改，所有周次同时生效）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MustDoViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val todoRepository = container.todoRepository
    private val mustDoRepository = container.mustDoRepository
    private val appContext = application.applicationContext

    private val monthFlow = MutableStateFlow(YearMonth.now())

    private val _uiState = MutableStateFlow(MustDoUiState())
    val uiState: StateFlow<MustDoUiState> = _uiState.asStateFlow()

    private val _editState = MutableStateFlow(MustDoEditState())
    val editState: StateFlow<MustDoEditState> = _editState.asStateFlow()

    private val _addState = MutableStateFlow(MustDoAddState())
    val addState: StateFlow<MustDoAddState> = _addState.asStateFlow()

    private val monthDataFlow = monthFlow.flatMapLatest { month ->
        val gridStart = gridStart(month)
        val startKey = Dates.key(gridStart)
        val endKey = Dates.key(gridStart.plusDays(GRID_DAYS - 1L))
        combine(
            todoRepository.observeTodosInRange(startKey, endKey),
            todoRepository.observeCompletionsInRange(startKey, endKey),
            mustDoRepository.observeAll(),
        ) { todos, completions, mustDos ->
            MonthData(
                month = month,
                gridStart = gridStart,
                todos = todos,
                completions = completions,
                mustDos = mustDos,
            )
        }
    }

    init {
        // 切月立即刷新年月/今天是否在当月并铺出空网格：即使数据流稍慢，也不会整页停在旧月份或空白
        viewModelScope.launch {
            monthFlow.collect { month ->
                _uiState.update { current ->
                    buildState(
                        MonthData(
                            month = month,
                            gridStart = gridStart(month),
                            todos = emptyList(),
                            completions = emptyList(),
                            mustDos = emptyList(),
                        ),
                    ).copy(loading = true)
                }
            }
        }
        viewModelScope.launch {
            monthDataFlow.collect { data ->
                // 单次构建失败不终止整个收集协程（避免页面永久空白），下一条数据会自愈
                runCatching { buildState(data) }.onSuccess { state ->
                    _uiState.update { state }
                }
            }
        }
    }

    // ---- 月份切换 ----

    fun previousMonth() {
        monthFlow.update { month -> month.minusMonths(1) }
    }

    fun nextMonth() {
        monthFlow.update { month -> month.plusMonths(1) }
    }

    /** 顶栏「今天」：回到当月（表格里今天格的聚焦由 UI 负责）。 */
    fun goToday() {
        monthFlow.value = YearMonth.now()
    }

    /**
     * 跨天刷新（refreshTick 调用）：更新今天；
     * 当前月份包含新的今天 → 保持月份并重算今天格（UI 会因 focusTodayKey 变化重新聚焦），否则不动月份。
     */
    fun refreshToday() {
        val today = LocalDate.now()
        val todayKey = Dates.key(today)
        val inMonth = monthFlow.value.year == today.year &&
            monthFlow.value.monthValue == today.monthValue
        _uiState.update { state ->
            state.copy(
                todayKey = todayKey,
                todayInMonth = inMonth,
                cells = state.cells.map { cell -> cell.copy(isToday = cell.dateKey == todayKey) },
            )
        }
    }

    // ---- 必做项编辑（长按橙色条目）----

    fun openEditDialog(id: Long) {
        val item = _uiState.value.mustDos.firstOrNull { it.id == id } ?: return
        val parts = item.timeOfDay.split(":")
        _editState.value = MustDoEditState(
            visible = true,
            id = item.id,
            content = item.content,
            weekday = item.weekday.coerceIn(MUST_DO_WEEKDAYS.first, MUST_DO_WEEKDAYS.last),
            hour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
            minute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
        )
    }

    fun dismissEditDialog() {
        _editState.value = MustDoEditState()
    }

    fun onEditContentChange(value: String) {
        _editState.update { state ->
            state.copy(content = value.take(MUST_DO_CONTENT_MAX_LENGTH), error = false)
        }
    }

    fun onEditWeekdayChange(weekday: Int) {
        if (weekday !in MUST_DO_WEEKDAYS) return
        _editState.update { state -> state.copy(weekday = weekday) }
    }

    fun onEditTimeChange(hour: Int, minute: Int) {
        _editState.update { state -> state.copy(hour = hour, minute = minute) }
    }

    /** 保存：content trim 后 1..200 字 → MustDoRepository.update（所有周次同时生效）。 */
    fun confirmEdit() {
        val state = _editState.value
        val content = state.content.trim()
        if (content.isEmpty()) {
            _editState.update { current -> current.copy(error = true) }
            return
        }
        viewModelScope.launch {
            mustDoRepository.update(
                id = state.id,
                weekday = state.weekday,
                content = content,
                timeOfDay = formatTimeOfDay(state.hour, state.minute),
            )
            reschedule()
            _editState.value = MustDoEditState()
        }
    }

    /** 删除当前编辑中的必做项（所有周次同时移除）。 */
    fun deleteEditing() {
        val id = _editState.value.id
        if (id == 0L) return
        viewModelScope.launch {
            mustDoRepository.delete(id)
            reschedule()
            _editState.value = MustDoEditState()
        }
    }

    // ---- 新建必做项（顶栏 +）----

    fun openAddDialog() {
        _addState.value = MustDoAddState(visible = true)
    }

    fun dismissAddDialog() {
        _addState.value = MustDoAddState()
    }

    fun onAddContentChange(value: String) {
        _addState.update { state ->
            state.copy(content = value.take(MUST_DO_CONTENT_MAX_LENGTH), error = false)
        }
    }

    fun onAddWeekdayChange(weekday: Int) {
        if (weekday !in MUST_DO_WEEKDAYS) return
        _addState.update { state -> state.copy(weekday = weekday) }
    }

    fun onAddTimeChange(hour: Int, minute: Int) {
        _addState.update { state -> state.copy(hour = hour, minute = minute) }
    }

    /** 新建：content trim 后 1..200 字 → MustDoRepository.insert（定义级，每周生效）。 */
    fun confirmAdd() {
        val state = _addState.value
        val content = state.content.trim()
        if (content.isEmpty()) {
            _addState.update { current -> current.copy(error = true) }
            return
        }
        viewModelScope.launch {
            mustDoRepository.insert(
                MustDoEntity(
                    weekday = state.weekday,
                    content = content,
                    timeOfDay = formatTimeOfDay(state.hour, state.minute),
                ),
            )
            reschedule()
            _addState.value = MustDoAddState()
        }
    }

    // ---- 内部 ----

    private fun buildState(data: MonthData): MustDoUiState {
        val todayKey = Dates.key()
        val completionKeys = data.completions.mapTo(HashSet()) { it.todoId to it.date }
        val mustDosByWeekday = data.mustDos.groupBy { it.weekday }

        val cells = (0 until GRID_DAYS).map { index ->
            val date = data.gridStart.plusDays(index.toLong())
            val key = Dates.key(date)
            // 契约 §21.1：格子内 chip 顺序 = 有效完成态升序 → priority 降序 → createdAt 升序 → id 兜底；
            // 有效完成态：周期任务看当天 completions，普通任务看 isDone（与列表页同口径 TodoOrdering）。
            val dayTodos = data.todos.filter { todo ->
                val periodic = todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()
                if (periodic) {
                    key >= todo.durationStart && key <= todo.durationEnd
                } else {
                    todo.date == key
                }
            }
            val completedIdsOfDay = HashSet<Long>()
            dayTodos.forEach { todo ->
                val periodic = todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()
                val done = if (periodic) completionKeys.contains(todo.id to key) else todo.isDone
                if (done) completedIdsOfDay += todo.id
            }
            val orderedTodos = TodoOrdering.sortedForDisplay(dayTodos, completedIdsOfDay)
            // 必做项没有完成态（按未完成处理），priority 0，保持必做项自身列表顺序，
            // 统一放在「未完成段末尾、已完成段之前」，不会沉到已完成下面。
            val mustDoEntries = mustDosByWeekday[date.dayOfWeek.value].orEmpty().map { item ->
                DayEntry(
                    id = item.id,
                    title = item.content,
                    kind = DayEntryKind.MUST_DO,
                    done = false,
                )
            }
            val notDoneCount = orderedTodos.count { todo ->
                !TodoOrdering.isCompletedForDisplay(todo, completedIdsOfDay)
            }
            val entries = ArrayList<DayEntry>(orderedTodos.size + mustDoEntries.size)
            orderedTodos.forEachIndexed { i, todo ->
                if (i == notDoneCount) entries += mustDoEntries
                val periodic = todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()
                entries += DayEntry(
                    id = todo.id,
                    title = todo.content,
                    kind = if (periodic) DayEntryKind.PERIODIC else DayEntryKind.NORMAL,
                    done = TodoOrdering.isCompletedForDisplay(todo, completedIdsOfDay),
                )
            }
            if (notDoneCount == orderedTodos.size) entries += mustDoEntries
            MonthCell(
                dateKey = key,
                day = date.dayOfMonth,
                inMonth = date.year == data.month.year && date.monthValue == data.month.monthValue,
                isToday = key == todayKey,
                entries = entries,
            )
        }
        return MustDoUiState(
            year = data.month.year,
            month = data.month.monthValue,
            todayKey = todayKey,
            todayInMonth = data.month.year == LocalDate.now().year &&
                data.month.monthValue == LocalDate.now().monthValue,
            cells = cells,
            mustDos = data.mustDos,
            loading = false,
        )
    }

    /** 网格首日：当月 1 号所在周（周日起首列），固定 6 行。 */
    private fun gridStart(month: YearMonth): LocalDate {
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value % 7 // 周一=1…周六=6，周日=0
        return first.minusDays(offset.toLong())
    }

    /** 增删改后重排闹钟（契约 §10.4）。 */
    private suspend fun reschedule() {
        withContext(Dispatchers.IO) {
            runCatching { ReminderScheduler.scheduleAll(appContext) }
        }
    }

    private fun formatTimeOfDay(hour: Int, minute: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    private companion object {
        const val GRID_DAYS = 42
    }
}
