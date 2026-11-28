package com.example.nbook.data

import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.rollover.CarryOverPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CarryOverPlanner 纯函数单测：不依赖 Android / Room 运行时 */
class CarryOverPlannerTest {

    private val today = "2026-11-22"
    private val yesterday = "2026-11-21"

    private fun todo(id: Long, date: String, done: Boolean = false): TodoEntity =
        TodoEntity(id = id, groupId = 1L, content = "事项" + id, date = date, isDone = done, createdAt = id)

    @Test
    fun shouldApply_lastRolloverDateNull_returnsTrue() {
        assertTrue(CarryOverPlanner.shouldApply(today, null))
    }

    @Test
    fun shouldApply_lastRolloverDateEqualsToday_returnsFalse() {
        assertFalse(CarryOverPlanner.shouldApply(today, today))
    }

    @Test
    fun shouldApply_lastRolloverDateIsOtherDay_returnsTrue() {
        assertTrue(CarryOverPlanner.shouldApply(today, yesterday))
    }

    @Test
    fun plan_carryOver_movesOpenOverdueItems() {
        val plan = CarryOverPlanner.plan(
            CarryOverPolicy.CARRY_OVER,
            listOf(todo(1L, yesterday), todo(2L, yesterday)),
            today,
        )
        assertEquals(listOf(1L, 2L), plan.moveIds)
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun plan_carryOver_keepsDoneItemsUntouched() {
        val plan = CarryOverPlanner.plan(
            CarryOverPolicy.CARRY_OVER,
            listOf(todo(1L, yesterday, done = true), todo(2L, yesterday)),
            today,
        )
        assertEquals(listOf(2L), plan.moveIds)
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun plan_keepOriginal_returnsNoChanges() {
        val plan = CarryOverPlanner.plan(
            CarryOverPolicy.KEEP_ORIGINAL,
            listOf(todo(1L, yesterday), todo(2L, yesterday, done = true)),
            today,
        )
        assertTrue(plan.moveIds.isEmpty())
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun plan_autoDelete_deletesOnlyOpenOverdueItems() {
        val plan = CarryOverPlanner.plan(
            CarryOverPolicy.AUTO_DELETE,
            listOf(todo(1L, yesterday), todo(2L, yesterday, done = true)),
            today,
        )
        assertTrue(plan.moveIds.isEmpty())
        assertEquals(listOf(1L), plan.deleteIds)
    }

    @Test
    fun plan_sameDayItems_areNotTouched() {
        val plan = CarryOverPlanner.plan(
            CarryOverPolicy.CARRY_OVER,
            listOf(todo(1L, today), todo(2L, "2026-11-23")),
            today,
        )
        assertTrue(plan.moveIds.isEmpty())
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun plan_emptyOverdue_returnsNoChanges() {
        val plan = CarryOverPlanner.plan(CarryOverPolicy.AUTO_DELETE, emptyList(), today)
        assertTrue(plan.moveIds.isEmpty())
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun plan_afterMigration_secondCallMovesNothing() {
        val first = CarryOverPlanner.plan(CarryOverPolicy.CARRY_OVER, listOf(todo(1L, yesterday)), today)
        assertEquals(listOf(1L), first.moveIds)
        // 模拟迁移已完成：日期改为今天，再次规划不再命中
        val second = CarryOverPlanner.plan(CarryOverPolicy.CARRY_OVER, listOf(todo(1L, today)), today)
        assertTrue(second.moveIds.isEmpty())
    }

    @Test
    fun shouldApply_afterRollover_skipsSameDay() {
        assertFalse(CarryOverPlanner.shouldApply(today, today))
        assertTrue(CarryOverPlanner.shouldApply("2026-11-23", today))
    }
}
