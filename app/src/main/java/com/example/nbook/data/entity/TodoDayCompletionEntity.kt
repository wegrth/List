package com.example.nbook.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 周期任务（跨天任务）某一天的完成记录：同一 (todoId, date) 唯一 */
@Entity(
    tableName = "todo_day_completions",
    foreignKeys = [ForeignKey(
        entity = TodoEntity::class,
        parentColumns = ["id"],
        childColumns = ["todoId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["todoId", "date"], unique = true, name = "index_todo_day_completions_todo_date")],
)
data class TodoDayCompletionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val todoId: Long,
    val date: String,
)
