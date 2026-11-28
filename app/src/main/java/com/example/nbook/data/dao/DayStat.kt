package com.example.nbook.data.dao

import androidx.room.ColumnInfo

/** 某日按清单分组的统计投影（供 observeDayStats 使用） */
data class DayStat(
    @ColumnInfo(name = "groupId") val groupId: Long,
    val total: Int,
    val done: Int,
)
