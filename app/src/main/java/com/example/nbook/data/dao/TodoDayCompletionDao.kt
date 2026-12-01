package com.example.nbook.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.nbook.data.entity.TodoDayCompletionEntity
import kotlinx.coroutines.flow.Flow

/** 周期任务每日完成记录 DAO；mark 幂等（唯一索引 + IGNORE） */
@Dao
interface TodoDayCompletionDao {
    @Query("SELECT * FROM todo_day_completions WHERE todoId = :todoId ORDER BY date ASC, id ASC")
    fun observeForTodo(todoId: Long): Flow<List<TodoDayCompletionEntity>>

    @Query("SELECT date FROM todo_day_completions WHERE todoId = :todoId ORDER BY date ASC")
    fun observeDoneDates(todoId: Long): Flow<List<String>>

    @Query("SELECT * FROM todo_day_completions WHERE date BETWEEN :start AND :end")
    fun observeInRange(start: String, end: String): Flow<List<TodoDayCompletionEntity>>

    @Query("SELECT COUNT(*) FROM todo_day_completions WHERE todoId = :todoId")
    suspend fun countForTodo(todoId: Long): Int

    @Query("SELECT * FROM todo_day_completions WHERE todoId = :todoId AND date = :date LIMIT 1")
    suspend fun get(todoId: Long, date: String): TodoDayCompletionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(completion: TodoDayCompletionEntity): Long

    @Query("DELETE FROM todo_day_completions WHERE todoId = :todoId AND date = :date")
    suspend fun deleteBy(todoId: Long, date: String)

    /** 某天全部待办的完成记录（日历页一次批量取，避免按 todo 逐个查） */
    @Query("SELECT * FROM todo_day_completions WHERE date = :date")
    fun observeForDate(date: String): Flow<List<TodoDayCompletionEntity>>

    /** 区间内完成天数（周期任务进度 n/N 的 n） */
    @Query("SELECT COUNT(*) FROM todo_day_completions WHERE todoId = :todoId AND date BETWEEN :start AND :end")
    suspend fun countForTodoInRange(todoId: Long, start: String, end: String): Int

    /** 删除该待办落在周期区间外的完成记录（区间收缩时用） */
    @Query("DELETE FROM todo_day_completions WHERE todoId = :todoId AND (date < :start OR date > :end)")
    suspend fun deleteOutsideRange(todoId: Long, start: String, end: String)

    /** 删除该待办的全部完成记录（改回普通任务时用） */
    @Query("DELETE FROM todo_day_completions WHERE todoId = :todoId")
    suspend fun deleteAllForTodo(todoId: Long)

    /** 该待办的全部完成日期（删除前取快照 / 恢复用） */
    @Query("SELECT date FROM todo_day_completions WHERE todoId = :todoId ORDER BY date ASC")
    suspend fun dateKeysForTodo(todoId: Long): List<String>
}
