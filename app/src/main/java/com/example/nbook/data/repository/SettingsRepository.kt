package com.example.nbook.data.repository

import com.example.nbook.data.dao.SettingDao
import com.example.nbook.data.entity.SettingEntity
import com.example.nbook.data.model.AppSettings
import com.example.nbook.data.model.DEFAULT_AI_BASE_URL
import com.example.nbook.data.model.DEFAULT_AI_MODEL
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.model.DarkModeOption
import com.example.nbook.data.model.carryOverPolicyOf
import com.example.nbook.data.model.darkModeOf
import com.example.nbook.data.util.Dates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 设置仓储：枚举以 name 存库，读取时安全回退默认值 */
class SettingsRepository(private val settingDao: SettingDao) {
    fun observe(): Flow<AppSettings> = settingDao.observe().map { it.toAppSettings() }

    suspend fun current(): AppSettings = settingDao.get().toAppSettings()

    /**
     * 切换跨天策略：保留 lastRolloverDate（不清空），写入生效日 = 今天。
     * 生效日之前的历史未完成项不再被追溯顺延/删除，避免"改个设置数据自己变了"。
     */
    suspend fun setCarryOverPolicy(policy: CarryOverPolicy) {
        settingDao.upsert(
            currentEntity().copy(
                carryOverPolicy = policy.name,
                carryOverEffectiveDate = Dates.key(),
            )
        )
    }

    suspend fun setDarkMode(mode: DarkModeOption) {
        settingDao.upsert(currentEntity().copy(darkMode = mode.name))
    }

    // ===== 契约 §22.3：「自动」页面 + DeepSeek 配置 =====

    fun observeAutoEnabled(): Flow<Boolean> = observe().map { it.autoEnabled }

    suspend fun setAutoEnabled(enabled: Boolean) {
        settingDao.upsert(currentEntity().copy(autoEnabled = enabled))
    }

    fun observeAiBaseUrl(): Flow<String> = observe().map { it.aiBaseUrl }

    suspend fun setAiBaseUrl(baseUrl: String) {
        settingDao.upsert(currentEntity().copy(aiBaseUrl = baseUrl.trim().ifEmpty { DEFAULT_AI_BASE_URL }))
    }

    fun observeAiModel(): Flow<String> = observe().map { it.aiModel }

    suspend fun setAiModel(model: String) {
        settingDao.upsert(currentEntity().copy(aiModel = model.trim().ifEmpty { DEFAULT_AI_MODEL }))
    }

    /** 读当前设置行；无记录时按实体默认值构造（不写库），copy 改字段可保留其余设置 */
    private suspend fun currentEntity(): SettingEntity = settingDao.get() ?: SettingEntity()

    private fun SettingEntity?.toAppSettings(): AppSettings = AppSettings(
        carryOverPolicy = carryOverPolicyOf(this?.carryOverPolicy),
        darkMode = darkModeOf(this?.darkMode),
        lastRolloverDate = this?.lastRolloverDate,
        carryOverEffectiveDate = this?.carryOverEffectiveDate,
        autoEnabled = this?.autoEnabled ?: false,
        aiBaseUrl = this?.aiBaseUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_AI_BASE_URL,
        aiModel = this?.aiModel?.takeIf { it.isNotBlank() } ?: DEFAULT_AI_MODEL,
    )
}
