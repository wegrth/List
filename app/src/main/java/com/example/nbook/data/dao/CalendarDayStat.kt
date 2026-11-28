package com.example.nbook.data.dao

/** 日历页按日统计投影：date 为 YYYY-MM-DD */
data class CalendarDayStat(
    val date: String,
    val total: Int,
    val done: Int,
)
