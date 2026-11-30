package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.data.entity.TodoDayCompletionEntity
import com.example.nbook.data.util.Dates
import com.example.nbook.reminder.ReminderScheduler
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 标题 / 备注长度上限（沿用 1..200 约束）。 */
const val TASK_CONTENT_MAX_LENGTH = 200
const val TASK_NOTE_MAX_LENGTH = 200

/** 持续时间上限：分钟模式 1..1440（契约 §14.3）。 */
const val TASK_DURATION_MAX_MINUTES = 1440

/**
 * 任务详情页 UI 状态（契约 §12.4）：
 * 持续时间二选一 —— 日期区间（durationStart/durationEnd 非空，周期任务）或分钟（durationMinutes > 0），皆空 = 未设置（契约 §14.3 / §16.4）。
 */
data class TaskDetailUiState(
    val loaded: Boolean = false,
    val todoId: Long = 0L,
    val content: String = "",
    val note: String = "",
    val dateKey: String = "",
    val durationMinutes: Int = 0,
    val durationStart: String = "",
    val durationEnd: String = "",
    /** 周期任务区间天数 N（非周期 = 0）。 */
    val rangeDays: Int = 0,
    /** 周期任务已完成天数 n（仅统计 durationStart..durationEnd 区间内的 completion）。 */
    val completionCount: Int = 0,
    val reminderTime: String = "",
    val priority: Int = 0,
    val groupId: Long = 0L,
    val groupName: String = "",
    val groupColorIndex: Int = 0,
    val deleted: Boolean = false,
) {
    /** 周期任务：起止日均非空且跨度 ≥ 1 天（契约 §16.4-B）。 */
    val isPeriodic: Boolean
        get() = rangeDays > 0
}

/** 可编辑文本目标：标题 / 备注。 */
enum class TaskTextTarget { TITLE, NOTE }

/** 标题 / 备注编辑弹窗状态。 */
data class TaskTextEditState(
    val target: TaskTextTarget? = null,
    val draft: String = "",
    val error: Boolean = false,
)

/**
 * 任务详情页 ViewModel（契约 §12.4）：
 * todoId 取导航参数 todoId（SavedStateHandle），缺失时退回页面传参；
 * 日期不可修改，任何字段修改立即 updateTask + ReminderScheduler.scheduleAll。
 * 持续时间：分钟（durationMinutes）或日期区间（durationStart/durationEnd），两模式互斥。
 */
class TaskDetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val todoRepository = container.todoRepository
    private val groupRepository = container.groupRepository
    private val appContext = application.applicationContext

    private val navTodoId: Long? = savedStateHandle.get<Long>(NAV_ARG_TODO_ID)
    private var startedId: Long? = null

    /** 该任务全部 completion 缓存；进度 n 只统计当前区间（durationStart..durationEnd）内的日期。 */
    private var completionsCache: List<TodoDayCompletionEntity> = emptyList()

    private val _uiState = MutableStateFlow(TaskDetailUiState())
    val uiState: StateFlow<TaskDetailUiState> = _uiState.asStateFlow()

    private val _textEdit = MutableStateFlow(TaskTextEditState())
    val textEdit: StateFlow<TaskTextEditState> = _textEdit.asStateFlow()

    /** 保存/删除完成事件，UI 收到后 onBack。 */
    private val _finished = MutableStateFlow(false)
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    /** 载入任务；以导航参数优先，缺失时退回页面传入的 todoId（幂等）。 */
    fun start(todoId: Long) {
        val id = navTodoId ?: todoId
        if (startedId == id) return
        startedId = id
        viewModelScope.launch {
            val todo = runCatching { todoRepository.load(id) }.getOrNull()
            if (todo == null) {
                // 任务已被删除/不存在：直接返回上一页
                _finished.value = true
                return@launch
            }
            val rangeDays = periodicRangeDays(todo.durationStart, todo.durationEnd)
            _uiState.value = TaskDetailUiState(
                loaded = true,
                todoId = todo.id,
                content = todo.content,
                note = todo.note,
                dateKey = todo.date,
                durationMinutes = todo.durationMinutes,
                durationStart = todo.durationStart,
                durationEnd = todo.durationEnd,
                rangeDays = rangeDays,
                reminderTime = todo.reminderTime,
                priority = todo.priority,
                groupId = todo.groupId,
            ).withRangeProgress()
            // 周期任务进度 n：区间内 completion 条数（契约 §16.4-B；区间外历史记录不计，避免虚高）
            launch {
                todoRepository.observeCompletions(todo.id).collect { completions ->
                    completionsCache = completions
                    _uiState.update { state -> state.withRangeProgress() }
                }
            }
            // 所属清单名 + 分类色索引（按清单列表顺序取模，契约 §11.1 分类色）
            launch {
                groupRepository.observeSummaries(Dates.key()).collect { summaries ->
                    val index = summaries.indexOfFirst { it.groupId == todo.groupId }
                    val name = summaries.getOrNull(index)?.name ?: ""
                    _uiState.update { state ->
                        state.copy(
                            groupName = name,
                            groupColorIndex = if (index >= 0) index else 0,
                        )
                    }
                }
            }
        }
    }

    // ---- 标题 / 备注编辑 ----

    fun openTextEdit(target: TaskTextTarget) {
        val state = _uiState.value
        val draft = if (target == TaskTextTarget.TITLE) state.content else state.note
        _textEdit.value = TaskTextEditState(target = target, draft = draft)
    }

    fun dismissTextEdit() {
        _textEdit.value = TaskTextEditState()
    }

    fun onDraftChange(value: String) {
        val max = if (_textEdit.value.target == TaskTextTarget.TITLE) {
            TASK_CONTENT_MAX_LENGTH
        } else {
            TASK_NOTE_MAX_LENGTH
        }
        _textEdit.update { state -> state.copy(draft = value.take(max), error = false) }
    }

    fun confirmTextEdit() {
        val edit = _textEdit.value
        val target = edit.target ?: return
        val text = edit.draft.trim()
        if (target == TaskTextTarget.TITLE && text.isEmpty()) {
            _textEdit.update { state -> state.copy(error = true) }
            return
        }
        _uiState.update { state ->
            if (target == TaskTextTarget.TITLE) state.copy(content = text) else state.copy(note = text)
        }
        _textEdit.value = TaskTextEditState()
        persist()
    }

    // ---- 字段修改（任一修改立即落库 + 重排提醒；日期不可改）----

    /** 分钟模式：设置分钟数并清空日期区间（0 = 未设置）。 */
    fun setDurationMinutes(minutes: Int) {
        _uiState.update { state ->
            state.copy(
                durationMinutes = minutes.coerceIn(0, TASK_DURATION_MAX_MINUTES),
                durationStart = "",
                durationEnd = "",
            ).withRangeProgress()
        }
        persist()
    }

    /** 日期区间模式：设置起止日并清空分钟（YYYY-MM-DD，"" = 未设置）。 */
    fun setDurationRange(startKey: String, endKey: String) {
        _uiState.update { state ->
            state.copy(
                durationStart = startKey,
                durationEnd = endKey,
                durationMinutes = 0,
            ).withRangeProgress()
        }
        persist()
    }

    /** 清除持续时间（分钟与日期区间都清空）。 */
    fun clearDuration() {
        _uiState.update { state ->
            state.copy(durationMinutes = 0, durationStart = "", durationEnd = "").withRangeProgress()
        }
        persist()
    }

    /** HH:mm；传空字符串 = 清除提醒。 */
    fun setReminder(timeOfDay: String) {
        _uiState.update { state -> state.copy(reminderTime = timeOfDay) }
        persist()
    }

    /** 0 默认 / 1 低 / 2 中 / 3 高。 */
    fun setPriority(priority: Int) {
        _uiState.update { state -> state.copy(priority = priority.coerceIn(0, 3)) }
        persist()
    }

    // ---- 保存 / 删除 ----

    /** 「保存修改」：落库 + 重排，完成后通知 UI 返回。 */
    fun saveAndFinish() {
        viewModelScope.launch {
            persistNow()
            _finished.value = true
        }
    }

    /** 「删除任务」：删除 + 重排，完成后通知 UI 返回。 */
    fun deleteAndFinish() {
        val state = _uiState.value
        if (!state.loaded) return
        viewModelScope.launch {
            todoRepository.delete(state.todoId)
            reschedule()
            _uiState.update { it.copy(deleted = true) }
            _finished.value = true
        }
    }

    private fun persist() {
        val state = _uiState.value
        if (!state.loaded || state.deleted) return
        viewModelScope.launch { persistNow() }
    }

    private suspend fun persistNow() {
        val state = _uiState.value
        if (!state.loaded) return
        todoRepository.updateTask(
            id = state.todoId,
            content = state.content,
            note = state.note,
            date = state.dateKey,
            durationMinutes = state.durationMinutes,
            durationStart = state.durationStart,
            durationEnd = state.durationEnd,
            reminderTime = state.reminderTime,
            priority = state.priority,
        )
        reschedule()
    }

    /** 用当前区间重算 n/N：n = 区间内 completion 数，N = 区间天数（非周期为 0）。 */
    private fun TaskDetailUiState.withRangeProgress(): TaskDetailUiState {
        val days = periodicRangeDays(durationStart, durationEnd)
        val count = if (days > 0) {
            completionsCache.count { it.date >= durationStart && it.date <= durationEnd }
        } else {
            0
        }
        return copy(rangeDays = days, completionCount = count)
    }

    /** 周期任务区间天数：起止日均非空时 = end - start + 1，否则 0（契约 §16.4-B）。 */
    private fun periodicRangeDays(startKey: String, endKey: String): Int {
        if (startKey.isEmpty() || endKey.isEmpty()) return 0
        return runCatching {
            ChronoUnit.DAYS.between(Dates.parse(startKey), Dates.parse(endKey)).toInt() + 1
        }.getOrDefault(0)
    }

    private suspend fun reschedule() {
        withContext(Dispatchers.IO) {
            runCatching { ReminderScheduler.scheduleAll(appContext) }
        }
    }

    private companion object {
        const val NAV_ARG_TODO_ID = "todoId"
    }
}
