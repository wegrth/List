package com.example.nbook.data.model

import com.example.nbook.data.entity.TodoEntity

/**
 * 清单/分组详情列表的展示排序（纯函数，可单测）：
 * 1) isDone 升序 —— 未完成在前，已完成沉底；
 * 2) priority 降序 —— 3 高 / 2 中 / 1 低 / 0 默认；
 * 3) createdAt 升序 —— 同优先级保持原来的添加顺序；
 * 4) id 兜底 —— 保证全序稳定。
 *
 * 注意：只用于列表展示，不改 DAO SQL；导出、日历等其它用途保持原顺序。
 */
object TodoOrdering {
    /** 基础序：isDone 升序 → priority 降序 → createdAt 升序 → id 兜底（普通任务足够） */
    val listComparator: Comparator<TodoEntity> =
        compareBy<TodoEntity> { it.isDone }
            .thenByDescending { it.priority }
            .thenBy { it.createdAt }
            .thenBy { it.id }

    /**
     * 判定"有效完成态"：周期任务（durationStart/durationEnd 都非空）的完成态存在
     * todo_day_completions 里（由 completedIds 传入），其 isDone 恒为 false；
     * 普通任务直接看 isDone。
     */
    fun isCompletedForDisplay(
        todo: TodoEntity,
        completedIds: Set<Long>,
        pendingSinkIds: Set<Long> = emptySet(),
    ): Boolean {
        val rawDone = if (todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()) {
            completedIds.contains(todo.id)
        } else {
            todo.isDone
        }
        // 延迟沉底：刚打勾、还在播放动画的条目先按未完成排序，200~300ms 后再位移
        return rawDone && todo.id !in pendingSinkIds
    }

    /**
     * 列表展示排序：done 沉底（周期任务看 completions，普通任务看 isDone），
     * 未完成按 priority 降序，同优先级 createdAt 升序，id 兜底。
     */
    fun sortedForDisplay(
        todos: List<TodoEntity>,
        completedIds: Set<Long>,
        pendingSinkIds: Set<Long> = emptySet(),
    ): List<TodoEntity> =
        todos.sortedWith(
            compareBy<TodoEntity> { isCompletedForDisplay(it, completedIds, pendingSinkIds) }
                .thenByDescending { it.priority }
                .thenBy { it.createdAt }
                .thenBy { it.id },
        )
}
