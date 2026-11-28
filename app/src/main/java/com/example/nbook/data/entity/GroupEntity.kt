package com.example.nbook.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 清单分组 */
@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)
