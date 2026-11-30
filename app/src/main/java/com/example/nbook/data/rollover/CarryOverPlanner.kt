package com.example.nbook.data.rollover

import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.CarryOverPolicy

/** 跨天决策纯函数：不触库、可 JVM 单测 */
object CarryOverPlanner {
    /** lastRolloverDate 等于今天则已处理过（null 表示从未处理） */
    fun shouldApply(todayKey: String, lastRolloverDate: String?): Boolean =
        lastRolloverDate != todayKey

    /**
     * 跨天候选过滤（纯函数防御层）：周期任务（durationStart/durationEnd 都非空）的归属日由区间决定，
     * 绝不允许被跨天引擎改 date 或删除 —— DB 查询已排除，这里做第二道防线，可单测。
     */
    fun overdueCandidates(overdueOpen: List<TodoEntity>): List<TodoEntity> =
        overdueOpen.filterNot { it.durationStart.isNotEmpty() && it.durationEnd.isNotEmpty() }

    /**
     * 返回需要 moveToDate / deleteByIds 的 id；KEEP_ORIGINAL 返回空表。
     * effectiveDate = 跨天策略生效日：早于该日的历史逾期项不再追溯处理（null = 无下限）。
     */
    fun plan(
        policy: CarryOverPolicy,
        overdueOpen: List<TodoEntity>,
        todayKey: String,
        effectiveDate: String? = null,
    ): Plan {
        // 已完成的历史项一律不动；只处理 date < todayKey 的未完成项；周期任务先被过滤掉
        val ids = overdueCandidates(overdueOpen)
            .filter { !it.isDone && it.date < todayKey }
            .filter { effectiveDate == null || it.date >= effectiveDate }
            .map { it.id }
        return when (policy) {
            CarryOverPolicy.CARRY_OVER -> Plan(moveIds = ids, deleteIds = emptyList())
            CarryOverPolicy.KEEP_ORIGINAL -> Plan(moveIds = emptyList(), deleteIds = emptyList())
            CarryOverPolicy.AUTO_DELETE -> Plan(moveIds = emptyList(), deleteIds = ids)
        }
    }

    data class Plan(val moveIds: List<Long>, val deleteIds: List<Long>)
}
