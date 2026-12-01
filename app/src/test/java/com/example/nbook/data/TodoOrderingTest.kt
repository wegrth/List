package com.example.nbook.data

import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.TodoOrdering
import org.junit.Assert.assertEquals
import org.junit.Test

/** TodoOrdering 纯排序单测：完成沉底 + 未完成按优先级降序 + createdAt/id 稳定兜底 */
class TodoOrderingTest {

    private fun todo(
        id: Long,
        done: Boolean = false,
        priority: Int = 0,
        createdAt: Long = id,
    ): TodoEntity = TodoEntity(
        id = id,
        groupId = 1L,
        content = "任务" + id,
        date = "2026-11-29",
        isDone = done,
        createdAt = createdAt,
        priority = priority,
    )

    /** 周期任务（跨天）：isDone 恒 false，完成态看 completedIds */
    private fun periodicTodo(
        id: Long,
        priority: Int = 0,
        createdAt: Long = id,
        done: Boolean = false,
        start: String = "2026-11-20",
        end: String = "2026-12-20",
    ): TodoEntity = TodoEntity(
        id = id,
        groupId = 1L,
        content = "周期" + id,
        date = start,
        isDone = done,
        createdAt = createdAt,
        priority = priority,
        durationStart = start,
        durationEnd = end,
    )

    @Test
    fun completedItems_sinkBelowAllIncomplete() {
        // 高优先级已完成，也必须排在低优先级未完成之后
        val completedHigh = todo(1L, done = true, priority = 3)
        val incompleteLow = todo(2L, done = false, priority = 0)
        val sorted = listOf(completedHigh, incompleteLow).sortedWith(TodoOrdering.listComparator)
        assertEquals(listOf(incompleteLow, completedHigh), sorted)
    }

    @Test
    fun incompleteItems_orderedByPriorityDesc() {
        val p0 = todo(1L, priority = 0)
        val p3 = todo(2L, priority = 3)
        val p1 = todo(3L, priority = 1)
        val p2 = todo(4L, priority = 2)
        val sorted = listOf(p1, p0, p3, p2).sortedWith(TodoOrdering.listComparator)
        assertEquals(listOf(p3, p2, p1, p0), sorted)
    }

    @Test
    fun samePriority_keepsCreatedAtAscending() {
        val later = todo(1L, priority = 2, createdAt = 200L)
        val earlier = todo(2L, priority = 2, createdAt = 100L)
        val sorted = listOf(later, earlier).sortedWith(TodoOrdering.listComparator)
        assertEquals(listOf(earlier, later), sorted)
    }

    @Test
    fun samePriorityAndCreatedAt_fallsBackToId() {
        val big = todo(9L, priority = 1, createdAt = 100L)
        val small = todo(3L, priority = 1, createdAt = 100L)
        val sorted = listOf(big, small).sortedWith(TodoOrdering.listComparator)
        assertEquals(listOf(small, big), sorted)
    }

    // ===== sortedForDisplay：周期任务的完成态来自 completedIds =====

    @Test
    fun periodicCompleted_sinksEvenWithPriorityZero() {
        // 周期任务 isDone 恒 false，但已在 completedIds 里 → 必须沉底（即使 priority = 0）
        val periodicDone = periodicTodo(1L, priority = 0, createdAt = 1L)
        val normalIncompleteHigh = todo(2L, priority = 3, createdAt = 2L)
        val sorted = TodoOrdering.sortedForDisplay(
            listOf(periodicDone, normalIncompleteHigh),
            completedIds = setOf(1L),
        )
        assertEquals(listOf(normalIncompleteHigh, periodicDone), sorted)
    }

    @Test
    fun periodicNotCompleted_joinsIncompleteOrderByPriority() {
        // 周期任务不在 completedIds → 按未完成处理，priority = 3 排最前
        val periodicHigh = periodicTodo(1L, priority = 3, createdAt = 9L)
        val normalLow = todo(2L, priority = 0, createdAt = 1L)
        val sorted = TodoOrdering.sortedForDisplay(
            listOf(normalLow, periodicHigh),
            completedIds = emptySet(),
        )
        assertEquals(listOf(periodicHigh, normalLow), sorted)
    }

    @Test
    fun mixedCompleted_normalAndPeriodic_bothSinkKeepingPriorityDesc() {
        val normalDone = todo(1L, done = true, priority = 1, createdAt = 4L)
        val periodicDone = periodicTodo(2L, priority = 3, createdAt = 3L)
        val normalIncomplete = todo(3L, priority = 0, createdAt = 2L)
        val periodicIncomplete = periodicTodo(4L, priority = 3, createdAt = 1L)
        val sorted = TodoOrdering.sortedForDisplay(
            listOf(normalDone, periodicDone, normalIncomplete, periodicIncomplete),
            completedIds = setOf(2L),
        )
        // 未完成段：priority 3 的周期任务 → priority 0 的普通任务；已完成段：priority 3 → 1
        assertEquals(
            listOf(periodicIncomplete, normalIncomplete, periodicDone, normalDone),
            sorted,
        )
    }

    // ===== pendingSinkIds：延迟沉底（刚打勾的条目先不位移） =====

    @Test
    fun pendingSink_keepsCompletedItemInIncompleteSegment() {
        val pendingDone = todo(1L, done = true, priority = 3, createdAt = 2L) // 刚打勾、待沉底
        val sunkDone = todo(2L, done = true, priority = 0, createdAt = 3L)    // 正常沉底
        val incomplete = todo(3L, done = false, priority = 0, createdAt = 1L)
        val sorted = TodoOrdering.sortedForDisplay(
            listOf(sunkDone, pendingDone, incomplete),
            completedIds = emptySet(),
            pendingSinkIds = setOf(1L),
        )
        // pendingDone 仍按未完成参与排序（priority 3 最前），sunkDone 沉底
        assertEquals(listOf(pendingDone, incomplete, sunkDone), sorted)
    }

    @Test
    fun pendingSink_defaultParam_equalsOldBehavior() {
        val done = todo(1L, done = true, priority = 1)
        val incomplete = todo(2L, done = false, priority = 2)
        val todos = listOf(done, incomplete)
        assertEquals(
            TodoOrdering.sortedForDisplay(todos, emptySet()),
            TodoOrdering.sortedForDisplay(todos, emptySet(), emptySet()),
        )
        assertEquals(listOf(incomplete, done), TodoOrdering.sortedForDisplay(todos, emptySet()))
    }

    @Test
    fun pendingSink_onIncompleteItem_doesNotChangeOrder() {
        val a = todo(1L, done = false, priority = 1, createdAt = 1L)
        val b = todo(2L, done = false, priority = 2, createdAt = 2L)
        val withPending = TodoOrdering.sortedForDisplay(
            listOf(a, b),
            completedIds = emptySet(),
            pendingSinkIds = setOf(1L),
        )
        assertEquals(listOf(b, a), withPending)
    }

    @Test
    fun emptyList_doesNotCrash() {
        val sorted = emptyList<TodoEntity>().sortedWith(TodoOrdering.listComparator)
        assertEquals(emptyList<TodoEntity>(), sorted)
    }

    @Test
    fun singleElement_doesNotCrash() {
        val only = todo(7L, priority = 3)
        val sorted = listOf(only).sortedWith(TodoOrdering.listComparator)
        assertEquals(listOf(only), sorted)
    }
}
