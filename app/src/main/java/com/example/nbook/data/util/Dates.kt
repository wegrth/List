package com.example.nbook.data.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 日期工具：日期键统一为本地时区 YYYY-MM-DD */
object Dates {
    private val KEY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun today(): LocalDate = LocalDate.now()

    /** 例：2026-11-22 */
    fun key(date: LocalDate = today()): String = date.format(KEY_FORMATTER)

    fun parse(key: String): LocalDate = LocalDate.parse(key)

    /** 导出用中文日期，例：2026 年 11 月 22 日 周六 */
    fun chineseDate(date: LocalDate = today()): String {
        val parts = listOf(
            date.year.toString(),
            "年",
            date.monthValue.toString(),
            "月",
            date.dayOfMonth.toString(),
            "日",
            weekdayCn(date.dayOfWeek),
        )
        return parts.joinToString(" ")
    }

    private fun weekdayCn(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
}
