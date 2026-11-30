package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.dao.CalendarDayStat
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.util.Dates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** 日历分段筛选：今天（选中日全部）/ 已完成（isDone = true）。 */
enum class CalendarFilter { TODAY, COMPLETED }

/** 月网格单元格：42 格（6 行 × 7 列）。 */
data class CalendarCell(
    val date: LocalDate,
    val inMonth: Boolean,
    val total: Int,
    val done: Int,
) {
    val hasTasks: Boolean get() = total > 0
    val allDone: Boolean get() = total > 0 && done >= total
}

/** 日历任务卡数据：分组名 + 分类色索引 + 副标题。 */
data class CalendarTaskItem(
    val id: Long,
    val content: String,
    val isDone: Boolean,
    val groupId: Long,
    val groupName: String,
    val groupColorIndex: Int,
    val subtitle: String,
)

/** 日历页 UI 状态（契约 §11.4）。 */
data class CalendarUiState(
    val year: Int = LocalDate.now().year,
    val month: Int = LocalDate.now().monthValue,
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val filter: CalendarFilter = CalendarFilter.TODAY,
    val cells: List<CalendarCell> = emptyList(),
    val tasks: List<CalendarTaskItem> = emptyList(),
    val loading: Boolean = true,
)

/** 分组展示信息（名称 + 分类色索引）。 */
private data class CalendarGroup(val name: String, val colorIndex: Int)

/**
 * 日历页 ViewModel（契约 §11.4）：
 * 月网格点数据 = observeDayStatsInRange（范围=当月网格首尾）；
 * 选中日任务 = observeByDateAllGroups；分组名取 groupRepository.observeSummaries 的顺序。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val todoRepository = container.todoRepository
    private val groupRepository = container.groupRepository
    private val app = application

    private val monthFlow = MutableStateFlow(YearMonth.now())
    private val selectedFlow = MutableStateFlow(LocalDate.now())
    private val filterFlow = MutableStateFlow(CalendarFilter.TODAY)

    /** 用户是否手动选过日期：没选过时跨天自动跟随今天。 */
    private var userPickedDate = false

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    private val statsFlow = monthFlow.flatMapLatest { month ->
        val start = gridStart(month)
        todoRepository.observeDayStatsInRange(Dates.key(start), Dates.key(start.plusDays(41)))
    }

    private val groupsFlow = groupRepository.observeSummaries(Dates.key()).map { summaries ->
        summaries.mapIndexed { index, summary ->
            summary.groupId to CalendarGroup(summary.name, index)
        }.toMap()
    }

    private val tasksFlow = selectedFlow.flatMapLatest { date ->
        todoRepository.observeByDateAllGroups(Dates.key(date))
    }

    init {
        // 月网格 + 有任务圆点
        viewModelScope.launch {
            combine(monthFlow, statsFlow) { month, stats -> month to stats }
                .collect { (month, stats) ->
                    val statByDate = stats.associateBy { it.date }
                    _uiState.update { state ->
                        state.copy(
                            year = month.year,
                            month = month.monthValue,
                            cells = buildCells(month, statByDate),
                        )
                    }
                }
        }
        // 选中日任务列表 + 分段筛选
        viewModelScope.launch {
            combine(selectedFlow, filterFlow, tasksFlow, groupsFlow) { date, filter, tasks, groups ->
                Quad(date, filter, tasks, groups)
            }.collect { (date, filter, tasks, groups) ->
                val visible = if (filter == CalendarFilter.COMPLETED) {
                    tasks.filter { todo -> todo.isDone }
                } else {
                    tasks
                }
                _uiState.update { state ->
                    state.copy(
                        selectedDate = date,
                        filter = filter,
                        tasks = visible.map { todo -> toTaskItem(todo, groups) },
                        loading = false,
                    )
                }
            }
        }
    }

    fun previousMonth() {
        monthFlow.update { month -> month.minusMonths(1) }
    }

    fun nextMonth() {
        monthFlow.update { month -> month.plusMonths(1) }
    }

    fun selectDate(date: LocalDate) {
        userPickedDate = true
        selectedFlow.value = date
    }

    fun setFilter(filter: CalendarFilter) {
        filterFlow.value = filter
    }

    /**
     * 跨天刷新（refreshTick 调用）：重新取今天。
     * 只有用户没手动选过日期时，才把 selectedDate（及月份）跟到今天。
     */
    fun refresh() {
        val today = LocalDate.now()
        val todayMonth = YearMonth.from(today)
        _uiState.update { state -> state.copy(today = today) }
        if (!userPickedDate) {
            if (monthFlow.value != todayMonth) monthFlow.value = todayMonth
            if (selectedFlow.value != today) selectedFlow.value = today
        }
    }

    private suspend fun toTaskItem(todo: TodoEntity, groups: Map<Long, CalendarGroup>): CalendarTaskItem {
        val group = groups[todo.groupId]
        val rangeDays = periodicRangeDays(todo.durationStart, todo.durationEnd)
        // 周期任务副标题显示「n/N」（契约 §16.4-B：n = 已完成天数，N = 区间天数）
        val subtitle = if (rangeDays > 0) {
            // n = 区间内完成天数（data-core v7：dayDoneCountInRange，区间外历史 completion 不计）
            val doneCount = runCatching {
                todoRepository.dayDoneCountInRange(todo.id, todo.durationStart, todo.durationEnd)
            }.getOrDefault(0)
            app.getString(R.string.task_detail_progress_value, doneCount, rangeDays)
        } else {
            subtitleFor(todo)
        }
        return CalendarTaskItem(
            id = todo.id,
            content = todo.content,
            isDone = todo.isDone,
            groupId = todo.groupId,
            groupName = group?.name ?: "",
            groupColorIndex = group?.colorIndex ?: 0,
            subtitle = subtitle,
        )
    }

    /** 周期任务区间天数：起止日均非空时 = end - start + 1，否则 0（契约 §16.4-B）。 */
    private fun periodicRangeDays(startKey: String, endKey: String): Int {
        if (startKey.isEmpty() || endKey.isEmpty()) return 0
        return runCatching {
            ChronoUnit.DAYS.between(Dates.parse(startKey), Dates.parse(endKey)).toInt() + 1
        }.getOrDefault(0)
    }

    /** 副标题优先级：提醒 HH:mm > N 分钟 > 今天 / M 月 d 日（契约 §11.4 任务卡）。 */
    private fun subtitleFor(todo: TodoEntity): String = when {
        todo.reminderTime.isNotEmpty() ->
            app.getString(R.string.calendar_task_reminder, todo.reminderTime)

        todo.durationMinutes > 0 ->
            app.getString(R.string.task_detail_minutes, todo.durationMinutes)

        todo.date == Dates.key() -> app.getString(R.string.calendar_task_today)

        else -> {
            val date = runCatching { Dates.parse(todo.date) }.getOrNull()
            if (date == null) todo.date else app.getString(R.string.calendar_task_date, date.monthValue, date.dayOfMonth)
        }
    }

    /** 网格首日：当月 1 号所在周（周日为首列）。 */
    private fun gridStart(month: YearMonth): LocalDate {
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value % 7 // 周一=1…周六=6，周日=0
        return first.minusDays(offset.toLong())
    }

    private fun buildCells(month: YearMonth, stats: Map<String, CalendarDayStat>): List<CalendarCell> {
        val start = gridStart(month)
        return (0 until 42).map { index ->
            val date = start.plusDays(index.toLong())
            val stat = stats[Dates.key(date)]
            CalendarCell(
                date = date,
                inMonth = date.year == month.year && date.monthValue == month.monthValue,
                total = stat?.total ?: 0,
                done = stat?.done ?: 0,
            )
        }
    }

    private data class Quad(
        val date: LocalDate,
        val filter: CalendarFilter,
        val tasks: List<TodoEntity>,
        val groups: Map<Long, CalendarGroup>,
    )
}
