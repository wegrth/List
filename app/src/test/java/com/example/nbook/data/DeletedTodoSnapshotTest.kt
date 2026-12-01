package com.example.nbook.data

import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.repository.DeletedTodoOps
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 撤销删除：删除→快照→恢复往返（与 Room 解耦的逻辑层单测） */
class DeletedTodoSnapshotTest {

    /** 假存储：模拟 todos 表 + completions 表（删除 todos 行时级联删 completion，同 FK CASCADE） */
    private class FakeStore {
        val todos = mutableMapOf<Long, TodoEntity>()
        val completionKeys = mutableSetOf<Pair<Long, String>>()

        suspend fun loadTodo(id: Long): TodoEntity? = todos[id]

        suspend fun loadKeys(id: Long): List<String> =
            completionKeys.filter { it.first == id }.map { it.second }.sorted()

        suspend fun deleteTodo(id: Long) {
            todos.remove(id)
            completionKeys.removeAll { it.first == id }
        }

        suspend fun upsert(todo: TodoEntity) {
            todos[todo.id] = todo
        }

        suspend fun insertCompletion(todoId: Long, dateKey: String) {
            completionKeys.add(todoId to dateKey)
        }
    }

    private fun normalTodo(id: Long, done: Boolean = false, priority: Int = 0, createdAt: Long = id): TodoEntity =
        TodoEntity(
            id = id,
            groupId = 1L,
            content = "任务" + id,
            date = "2026-12-01",
            isDone = done,
            createdAt = createdAt,
            priority = priority,
        )

    private fun periodicTodo(id: Long): TodoEntity = TodoEntity(
        id = id,
        groupId = 1L,
        content = "周期" + id,
        date = "2026-11-20",
        createdAt = 1L,
        durationStart = "2026-11-20",
        durationEnd = "2026-12-20",
        priority = 2,
    )

    @Test
    fun deleteThenRestore_normalTodo_roundTrip() = runTest {
        val store = FakeStore()
        val original = normalTodo(7L, done = true, priority = 2, createdAt = 11L)
        store.todos[7L] = original

        val snapshot = DeletedTodoOps.delete(7L, store::loadTodo, store::loadKeys, store::deleteTodo)
        assertNotNull(snapshot)
        assertEquals(original, snapshot!!.todo)
        assertTrue(snapshot.completionDateKeys.isEmpty())
        assertNull(store.todos[7L])

        val restored = DeletedTodoOps.restore(snapshot, store::upsert, store::insertCompletion)
        assertTrue(restored)
        assertEquals(original, store.todos[7L])
    }

    @Test
    fun deleteThenRestore_periodicTodo_restoresCompletionDates() = runTest {
        val store = FakeStore()
        val periodic = periodicTodo(9L)
        store.todos[9L] = periodic
        store.completionKeys.addAll(listOf(9L to "2026-11-21", 9L to "2026-11-23"))

        val snapshot = DeletedTodoOps.delete(9L, store::loadTodo, store::loadKeys, store::deleteTodo)!!
        // 快照必须在级联删除前取到全部完成日期
        assertEquals(listOf("2026-11-21", "2026-11-23"), snapshot.completionDateKeys)
        assertTrue(store.completionKeys.isEmpty())

        assertTrue(DeletedTodoOps.restore(snapshot, store::upsert, store::insertCompletion))
        assertEquals(periodic, store.todos[9L])
        assertEquals(setOf(9L to "2026-11-21", 9L to "2026-11-23"), store.completionKeys)
    }

    @Test
    fun deleteMissingTodo_returnsNull_andDoesNotDelete() = runTest {
        val store = FakeStore()
        var deleteCalled = false
        val snapshot = DeletedTodoOps.delete(404L, store::loadTodo, store::loadKeys, { deleteCalled = true })
        assertNull(snapshot)
        assertFalse(deleteCalled)
    }

    @Test
    fun restore_isIdempotent_noDuplicateCompletions() = runTest {
        val store = FakeStore()
        store.todos[9L] = periodicTodo(9L)
        store.completionKeys.add(9L to "2026-11-21")

        val snapshot = DeletedTodoOps.delete(9L, store::loadTodo, store::loadKeys, store::deleteTodo)!!
        assertTrue(DeletedTodoOps.restore(snapshot, store::upsert, store::insertCompletion))
        val afterFirst = store.completionKeys.size
        assertTrue(DeletedTodoOps.restore(snapshot, store::upsert, store::insertCompletion))
        assertEquals(afterFirst, store.completionKeys.size)
        assertEquals(9L, store.todos[9L]?.id)
    }

    @Test
    fun restore_snapshotWithNonPositiveId_returnsFalse_andWritesNothing() = runTest {
        val store = FakeStore()
        val snapshot = com.example.nbook.data.repository.DeletedTodoSnapshot(
            todo = normalTodo(0L),
            completionDateKeys = listOf("2026-11-21"),
        )
        assertFalse(DeletedTodoOps.restore(snapshot, store::upsert, store::insertCompletion))
        assertTrue(store.todos.isEmpty())
        assertTrue(store.completionKeys.isEmpty())
    }
}
