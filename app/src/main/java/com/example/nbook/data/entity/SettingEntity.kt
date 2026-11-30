package com.example.nbook.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 单行设置表（id 恒为 1）；枚举以 name 字符串存储 */
@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val id: Int = 1,
    val carryOverPolicy: String = "CARRY_OVER",
    val darkMode: String = "FOLLOW_SYSTEM",
    val lastRolloverDate: String? = null,
    /** 跨天策略生效日期（YYYY-MM-DD）：切换策略时写入当天，早于该日的历史项不再被追溯处理 */
    val carryOverEffectiveDate: String? = null,
    /** 「自动」页面开关（契约 §22） */
    @ColumnInfo(defaultValue = "0") val autoEnabled: Boolean = false,
    /** DeepSeek baseURL，默认官方地址 */
    @ColumnInfo(defaultValue = "'https://api.deepseek.com'") val aiBaseUrl: String = "https://api.deepseek.com",
    /** DeepSeek 模型名 */
    @ColumnInfo(defaultValue = "'deepseek-chat'") val aiModel: String = "deepseek-chat",
)
