package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.model.GroupSummary
import com.example.nbook.data.util.Dates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 清单列表页 UI 状态。 */
data class GroupListUiState(
    val groups: List<GroupSummary> = emptyList(),
    val loading: Boolean = true,
)

/** 新建清单弹窗状态：errorRes 非空表示校验失败；duplicateName 非空表示待二次确认。 */
data class CreateGroupDialogState(
    val visible: Boolean = false,
    val name: String = "",
    val errorRes: Int? = null,
    val duplicateName: String? = null,
)

/**
 * 清单列表页 ViewModel：依赖来自 (application as NBookApplication).container。
 * 跨天处理幂等，进入页面时刷新一次即可。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupListViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val groupRepository = container.groupRepository
    private val carryOverEngine = container.carryOverEngine

    /** 当前归属日期，跨天处理后变化会触发摘要重新订阅。 */
    private val todayKey = MutableStateFlow(Dates.key())

    private val _uiState = MutableStateFlow(GroupListUiState())
    val uiState: StateFlow<GroupListUiState> = _uiState.asStateFlow()

    private val _createDialog = MutableStateFlow(CreateGroupDialogState())
    val createDialog: StateFlow<CreateGroupDialogState> = _createDialog.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            todayKey
                .flatMapLatest { key -> groupRepository.observeSummaries(key) }
                .catch { _uiState.update { state -> state.copy(loading = false) } }
                .collect { summaries ->
                    _uiState.update { state ->
                        state.copy(groups = summaries, loading = false)
                    }
                }
        }
    }

    /** 执行跨天处理并刷新今日进度（同一 todayKey 幂等）。 */
    fun refresh() {
        todayKey.value = Dates.key()
        viewModelScope.launch {
            runCatching { carryOverEngine.applyIfNeeded() }
            todayKey.value = Dates.key()
        }
    }

    fun openCreateDialog() {
        _createDialog.value = CreateGroupDialogState(visible = true)
    }

    fun dismissCreateDialog() {
        _createDialog.value = CreateGroupDialogState()
    }

    fun onNameChange(value: String) {
        _createDialog.update { it.copy(name = value, errorRes = null) }
    }

    /** 提交新建：trim 后 1-20 字；重名先走二次确认。 */
    fun submitCreate() {
        val name = _createDialog.value.name.trim()
        if (name.length !in NAME_MIN_LENGTH..NAME_MAX_LENGTH) {
            _createDialog.update { it.copy(errorRes = R.string.group_name_invalid) }
            return
        }
        viewModelScope.launch {
            if (groupRepository.existsByName(name)) {
                _createDialog.update { it.copy(duplicateName = name, errorRes = null) }
            } else {
                doCreate(name)
            }
        }
    }

    /** 二次确认后继续创建（允许重名）。 */
    fun confirmDuplicateCreate() {
        val name = _createDialog.value.duplicateName ?: return
        viewModelScope.launch { doCreate(name) }
    }

    fun cancelDuplicateCreate() {
        _createDialog.update { it.copy(duplicateName = null) }
    }

    private suspend fun doCreate(name: String) {
        groupRepository.create(name)
        _createDialog.value = CreateGroupDialogState()
    }

    private companion object {
        const val NAME_MIN_LENGTH = 1
        const val NAME_MAX_LENGTH = 20
    }
}
