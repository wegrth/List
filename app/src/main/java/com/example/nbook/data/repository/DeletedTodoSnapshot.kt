package com.example.nbook.data.repository

import com.example.nbook.data.entity.TodoEntity

/**
 * 删除时的完整快照（供列表滑删除后的 Snackbar「撤销」恢复）：
 * todo 行 + 该 todo 的全部周期完成日期（普通任务通常为空）。
 */
data class DeletedTodoSnapshot(
    val todo: TodoEntity,
    val completionDateKeys: List<String>,
)

/**
 * 删除/恢复的核心逻辑（与 Room 解耦，便于 JVM 单测）：
 * 真实调用由 [TodoRepository] 包在 database.withTransaction 里执行。
 */
internal object DeletedTodoOps {
    /**
     * 删除并取快照：先读 todo 行与该 todo 的全部完成日期，再删除 todos 行
     * （todo_day_completions 由外键 ON DELETE CASCADE 连带删除，与现有 delete 语义一致）。
     * @return null 表示该 id 不存在（无需提示撤销）
     */
    suspend fun delete(
        todoId: Long,
        loadTodo: suspend (Long) -> TodoEntity?,
        loadCompletionKeys: suspend (Long) -> List<String>,
        deleteTodo: suspend (Long) -> Unit,
    ): DeletedTodoSnapshot? {
        val todo = loadTodo(todoId) ?: return null
        val keys = loadCompletionKeys(todoId)
        deleteTodo(todoId)
        return DeletedTodoSnapshot(todo = todo, completionDateKeys = keys)
    }

    /**
     * 恢复快照：按原 id 写回 todos 行（REPLACE），再逐条恢复 completion（唯一键冲突忽略）。
     * @return false 表示快照非法（id 非正数），不做任何写入
     */
    suspend fun restore(
        snapshot: DeletedTodoSnapshot,
        upsertTodo: suspend (TodoEntity) -> Unit,
        insertCompletion: suspend (todoId: Long, dateKey: String) -> Unit,
    ): Boolean {
        if (snapshot.todo.id <= 0L) return false
        upsertTodo(snapshot.todo)
        snapshot.completionDateKeys.forEach { dateKey -> insertCompletion(snapshot.todo.id, dateKey) }
        return true
    }
}
