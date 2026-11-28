package com.example.nbook.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 必做星：weekday 1=周一 … 5=周五；timeOfDay 格式 "HH:mm"（调用方校验） */
@Entity(tableName = "must_do", indices = [Index("weekday")])
data class MustDoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val weekday: Int,
    val content: String,
    val timeOfDay: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)
