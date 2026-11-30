package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.model.DarkModeOption
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页 UI 状态。 */
data class SettingsUiState(
    val carryOverPolicy: CarryOverPolicy = CarryOverPolicy.CARRY_OVER,
    val darkMode: DarkModeOption = DarkModeOption.FOLLOW_SYSTEM,
    /** 自动页面开关（契约 §22.3，默认关）。 */
    val autoEnabled: Boolean = false,
    val aiBaseUrl: String = "https://api.deepseek.com",
    val aiModel: String = "deepseek-chat",
)

/** 设置页 ViewModel：三选一改动即存。 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = (application as NBookApplication).container.settingsRepository

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observe(),
        settingsRepository.observeAutoEnabled(),
        settingsRepository.observeAiBaseUrl(),
        settingsRepository.observeAiModel(),
    ) { settings, autoEnabled, baseUrl, model ->
        SettingsUiState(
            carryOverPolicy = settings.carryOverPolicy,
            darkMode = settings.darkMode,
            autoEnabled = autoEnabled,
            aiBaseUrl = baseUrl,
            aiModel = model,
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    fun setCarryOverPolicy(policy: CarryOverPolicy) {
        viewModelScope.launch { settingsRepository.setCarryOverPolicy(policy) }
    }

    fun setDarkMode(mode: DarkModeOption) {
        viewModelScope.launch { settingsRepository.setDarkMode(mode) }
    }

    /** 自动页面开关（契约 §22.3）：关闭时由根级/自动页停止录音。 */
    fun setAutoEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoEnabled(enabled) }
    }

    fun setAiBaseUrl(url: String) {
        viewModelScope.launch { settingsRepository.setAiBaseUrl(url.ifBlank { "https://api.deepseek.com" }) }
    }

    fun setAiModel(model: String) {
        viewModelScope.launch { settingsRepository.setAiModel(model.ifBlank { "deepseek-chat" }) }
    }
}
