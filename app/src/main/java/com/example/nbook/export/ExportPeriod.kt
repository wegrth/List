package com.example.nbook.export

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 周期任务（durationStart / durationEnd 均非空）在导出层的统一语义工具。
 *
 * - 日期归属键：周期任务属于一个区间，导出分节归到 durationStart，而不是 todos.date；
 * - 标题后缀：区间小标签「（11.26–01.14）」，由调用方填入 ExportItem.subtitle；
 * - 完成态：周期任务没有单一 done 语义（完成记录不是 isDone），导出恒按未完成渲染。
 *
 * 说明：本文件只提供纯函数，不读取数据库；调用方（UI）负责把 TodoEntity 映射为 ExportItem。
 */
object ExportPeriod {

    /** 区间标签的日期格式：MM.dd */
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM.dd")

    /** 是否周期任务：durationStart 与 durationEnd 都非空。 */
    fun isPeriodic(durationStart: String, durationEnd: String): Boolean =
        durationStart.isNotBlank() && durationEnd.isNotBlank()

    /**
     * 导出分节的聚合日期键：周期任务取 durationStart，普通任务取 date。
     * 调用方用它做 groupBy 的 key，保证周期任务只出现在区间起始日那一节。
     */
    fun aggregationDateKey(date: String, durationStart: String, durationEnd: String): String =
        if (isPeriodic(durationStart, durationEnd)) durationStart else date

    /**
     * 标题后缀区间小标签，形如「（11.26–01.14）」（全角括号 + en dash）。
     * 非周期任务或日期非法时返回空串（调用方直接不设置 subtitle 即可）。
     */
    fun titleSuffix(durationStart: String, durationEnd: String): String {
        if (!isPeriodic(durationStart, durationEnd)) return ""
        val start = parseDateOrNull(durationStart) ?: return ""
        val end = parseDateOrNull(durationEnd) ?: return ""
        return "（" + DATE_FORMATTER.format(start) + "–" + DATE_FORMATTER.format(end) + "）"
    }

    /**
     * 导出渲染用完成态：周期任务恒为 false（无单一完成语义，不得把完成记录当成 isDone）；
     * 普通任务沿用传入的 isDone。
     */
    fun exportDone(durationStart: String, durationEnd: String, isDone: Boolean): Boolean =
        if (isPeriodic(durationStart, durationEnd)) false else isDone

    private fun parseDateOrNull(key: String): LocalDate? {
        val text = key.trim()
        if (text.isEmpty()) return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }
}
