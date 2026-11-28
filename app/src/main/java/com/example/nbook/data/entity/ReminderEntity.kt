package com.example.nbook.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 每日提醒时间；timeOfDay 格式 "HH:mm"（调用方校验） */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String = "提醒",
    val timeOfDay: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)
