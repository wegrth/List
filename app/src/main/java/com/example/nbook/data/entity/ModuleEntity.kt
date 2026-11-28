package com.example.nbook.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 功能板块开关：`key` 为板块标识（见 ModuleKeys）；无记录 = 关闭 */
@Entity(tableName = "modules")
data class ModuleEntity(
    @PrimaryKey val key: String,
    @ColumnInfo(defaultValue = "0") val enabled: Boolean = false,
)
