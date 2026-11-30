package com.example.nbook.data.entity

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
)
