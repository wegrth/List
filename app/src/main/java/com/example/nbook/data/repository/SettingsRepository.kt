package com.example.nbook.data.repository

import com.example.nbook.data.dao.SettingDao
import com.example.nbook.data.entity.SettingEntity
import com.example.nbook.data.model.AppSettings
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.model.DarkModeOption
import com.example.nbook.data.model.carryOverPolicyOf
import com.example.nbook.data.model.darkModeOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 设置仓储：枚举以 name 存库，读取时安全回退默认值 */
class SettingsRepository(private val settingDao: SettingDao) {
    fun observe(): Flow<AppSettings> = settingDao.observe().map { it.toAppSettings() }

    suspend fun current(): AppSettings = settingDao.get().toAppSettings()

    /** 清空 lastRolloverDate，允许新策略当日重新评估 */
    suspend fun setCarryOverPolicy(policy: CarryOverPolicy) {
        val current = settingDao.get()
        settingDao.upsert(
            SettingEntity(
                carryOverPolicy = policy.name,
                darkMode = current?.darkMode ?: DarkModeOption.FOLLOW_SYSTEM.name,
                lastRolloverDate = null,
            )
        )
    }

    suspend fun setDarkMode(mode: DarkModeOption) {
        val current = settingDao.get()
        settingDao.upsert(
            SettingEntity(
                carryOverPolicy = current?.carryOverPolicy ?: CarryOverPolicy.CARRY_OVER.name,
                darkMode = mode.name,
                lastRolloverDate = current?.lastRolloverDate,
            )
        )
    }

    private fun SettingEntity?.toAppSettings(): AppSettings = AppSettings(
        carryOverPolicy = carryOverPolicyOf(this?.carryOverPolicy),
        darkMode = darkModeOf(this?.darkMode),
        lastRolloverDate = this?.lastRolloverDate,
    )
}
