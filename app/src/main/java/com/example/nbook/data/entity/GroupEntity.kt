package com.example.nbook.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 清单分组 */
@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    /** 分组标签颜色（#RRGGBB），空串 = 未设置，展示时用 GroupColors.resolve 兜底 */
    @ColumnInfo(defaultValue = "''") val color: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
