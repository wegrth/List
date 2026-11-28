package com.example.nbook.data.repository

import com.example.nbook.data.dao.ReminderDao
import com.example.nbook.data.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow

/** 提醒仓储：直通 DAO；label 1..20、timeOfDay "HH:mm" 由调用方校验 */
class ReminderRepository(private val dao: ReminderDao) {
    fun observeAll(): Flow<List<ReminderEntity>> = dao.observeAll()

    fun observeEnabled(): Flow<List<ReminderEntity>> = dao.observeEnabled()

    suspend fun insert(reminder: ReminderEntity): Long = dao.insert(reminder)

    /** 便捷新增（label 默认「提醒」） */
    suspend fun add(label: String, timeOfDay: String): Long =
        dao.insert(ReminderEntity(label = label, timeOfDay = timeOfDay))

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    /** 供调度器一次性读取（含已关闭项，调用方按 enabled 过滤） */
    suspend fun getAllOnce(): List<ReminderEntity> = dao.getAllOnce()
}
