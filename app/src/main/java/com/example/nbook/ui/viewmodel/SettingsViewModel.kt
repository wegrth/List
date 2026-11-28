package com.example.nbook.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbook.NBookApplication
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.model.DarkModeOption
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页 UI 状态。 */
data class SettingsUiState(
    val carryOverPolicy: CarryOverPolicy = CarryOverPolicy.CARRY_OVER,
    val darkMode: DarkModeOption = DarkModeOption.FOLLOW_SYSTEM,
)

/** 设置页 ViewModel：三选一改动即存。 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = (application as NBookApplication).container.settingsRepository

    val uiState: StateFlow<SettingsUiState> = settingsRepository
        .observe()
        .map { settings ->
            SettingsUiState(
                carryOverPolicy = settings.carryOverPolicy,
                darkMode = settings.darkMode,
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
}
