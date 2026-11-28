package com.example.nbook.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 待办项：date 为归属日期，格式 YYYY-MM-DD（本地时区） */
@Entity(
    tableName = "todos",
    foreignKeys = [ForeignKey(
        entity = GroupEntity::class,
        parentColumns = ["id"],
        childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("groupId"), Index("date")],
)
data class TodoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val groupId: Long,
    val content: String,
    val date: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** 备注 */
    @ColumnInfo(defaultValue = "''") val note: String = "",
    /** 持续分钟，0 = 未设置 */
    @ColumnInfo(defaultValue = "0") val durationMinutes: Int = 0,
    /** 持续天数，0 = 未设置 */
    @ColumnInfo(defaultValue = "0") val durationDays: Int = 0,
    /** 持续开始时刻（空 = 未设置） */
    @ColumnInfo(defaultValue = "''") val durationStart: String = "",
    /** 持续结束时刻（空 = 未设置） */
    @ColumnInfo(defaultValue = "''") val durationEnd: String = "",
    /** HH:mm，空 = 不提醒 */
    @ColumnInfo(defaultValue = "''") val reminderTime: String = "",
    /** 0 默认 / 1 低 / 2 中 / 3 高 */
    @ColumnInfo(defaultValue = "0") val priority: Int = 0,
)
