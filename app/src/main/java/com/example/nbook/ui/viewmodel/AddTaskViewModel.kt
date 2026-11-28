package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.nbook.NBookApplication
import com.example.nbook.data.model.GroupSummary
import com.example.nbook.data.util.Dates
import com.example.nbook.reminder.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 添加任务页状态（契约 §11.4）。 */
data class AddTaskUiState(
    val title: String = "",
    val note: String = "",
    val dateKey: String = Dates.key(),
    val durationMinutes: Int = 0,
    /** 日期区间模式：起始日 YYYY-MM-DD（"" = 未设置），契约 §14.3。 */
    val durationStart: String = "",
    val durationEnd: String = "",
    val reminderTime: String = "",
    val priority: Int = 0,
    val groupId: Long = -1L,
    val groups: List<GroupSummary> = emptyList(),
    val saving: Boolean = false,
    val saved: Boolean = false,
)

/**
 * 添加任务页 ViewModel：字段见契约 §11.4；
 * 保存 → TodoRepository.add(...7 参) + ReminderScheduler.scheduleAll（契约 §11.2/§11.3）。
 */
class AddTaskViewModel(
    application: Application,
    initialGroupId: Long = -1L,
    initialDateKey: String = "",
) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val todoRepository = container.todoRepository
    private val groupRepository = container.groupRepository

    private val _uiState = MutableStateFlow(
        AddTaskUiState(
            dateKey = initialDateKey.ifBlank { Dates.key() },
            groupId = initialGroupId,
        ),
    )
    val uiState: StateFlow<AddTaskUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            groupRepository.observeSummaries(Dates.key()).collect { groups ->
                _uiState.update { state ->
                    // 未指定分组时默认第一个分组（契约：FAB 进入时默认第一个）
                    val groupId = when {
                        groups.isEmpty() -> -1L
                        groups.any { it.groupId == state.groupId } -> state.groupId
                        else -> groups.first().groupId
                    }
                    state.copy(groups = groups, groupId = groupId)
                }
            }
        }
    }

    fun setTitle(value: String) = _uiState.update { it.copy(title = value) }

    fun setNote(value: String) = _uiState.update { it.copy(note = value) }

    fun setDate(dateKey: String) = _uiState.update { it.copy(dateKey = dateKey) }

    /** 分钟模式：设置分钟并清空日期区间（两模式互斥，契约 §14.3）。 */
    fun setDuration(minutes: Int) = _uiState.update {
        it.copy(
            durationMinutes = minutes.coerceAtLeast(0),
            durationStart = if (minutes > 0) "" else it.durationStart,
            durationEnd = if (minutes > 0) "" else it.durationEnd,
        )
    }

    /** 日期区间模式：设置起止日并清空分钟（两模式互斥，契约 §14.3）。 */
    fun setDurationRange(start: String, end: String) = _uiState.update {
        it.copy(
            durationMinutes = 0,
            durationStart = start,
            durationEnd = end,
        )
    }

    fun clearDuration() = _uiState.update {
        it.copy(durationMinutes = 0, durationStart = "", durationEnd = "")
    }

    /** 传空串表示清除提醒。 */
    fun setReminder(time: String) = _uiState.update { it.copy(reminderTime = time) }

    fun setPriority(priority: Int) =
        _uiState.update { it.copy(priority = priority.coerceIn(0, 3)) }

    fun setGroup(groupId: Long) = _uiState.update { it.copy(groupId = groupId) }

    fun save() {
        val state = _uiState.value
        val title = state.title.trim()
        if (title.isEmpty() || state.groupId <= 0L || state.saving) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching {
                todoRepository.add(
                    groupId = state.groupId,
                    content = title,
                    dateKey = state.dateKey,
                    note = state.note.trim(),
                    durationMinutes = state.durationMinutes,
                    durationStart = state.durationStart,
                    durationEnd = state.durationEnd,
                    reminderTime = state.reminderTime,
                    priority = state.priority,
                )
            }
            // 新增后重排提醒（契约 §11.3）
            runCatching { ReminderScheduler.scheduleAll(getApplication()) }
            _uiState.update { it.copy(saving = false, saved = true) }
        }
    }

    companion object {
        fun factory(application: Application, groupId: Long, dateKey: String) = viewModelFactory {
            initializer { AddTaskViewModel(application, groupId, dateKey) }
        }
    }
}
