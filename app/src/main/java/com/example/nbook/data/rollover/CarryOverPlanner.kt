package com.example.nbook.data.rollover

import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.CarryOverPolicy

/** 跨天决策纯函数：不触库、可 JVM 单测 */
object CarryOverPlanner {
    /** lastRolloverDate 等于今天则已处理过（null 表示从未处理） */
    fun shouldApply(todayKey: String, lastRolloverDate: String?): Boolean =
        lastRolloverDate != todayKey

    /** 返回需要 moveToDate / deleteByIds 的 id；KEEP_ORIGINAL 返回空表 */
    fun plan(policy: CarryOverPolicy, overdueOpen: List<TodoEntity>, todayKey: String): Plan {
        // 已完成的历史项一律不动；只处理 date < todayKey 的未完成项
        val ids = overdueOpen.filter { !it.isDone && it.date < todayKey }.map { it.id }
        return when (policy) {
            CarryOverPolicy.CARRY_OVER -> Plan(moveIds = ids, deleteIds = emptyList())
            CarryOverPolicy.KEEP_ORIGINAL -> Plan(moveIds = emptyList(), deleteIds = emptyList())
            CarryOverPolicy.AUTO_DELETE -> Plan(moveIds = emptyList(), deleteIds = ids)
        }
    }

    data class Plan(val moveIds: List<Long>, val deleteIds: List<Long>)
}
