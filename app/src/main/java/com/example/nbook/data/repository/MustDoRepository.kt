package com.example.nbook.data.repository

import com.example.nbook.data.dao.MustDoDao
import com.example.nbook.data.entity.MustDoEntity
import kotlinx.coroutines.flow.Flow

/** 必做星仓储：直通 DAO；weekday 1..5、content 1..200、timeOfDay "HH:mm" 由调用方校验 */
class MustDoRepository(private val dao: MustDoDao) {
    fun observeAll(): Flow<List<MustDoEntity>> = dao.observeAll()

    fun observeByWeekday(weekday: Int): Flow<List<MustDoEntity>> = dao.observeByWeekday(weekday)

    fun observeEnabled(): Flow<List<MustDoEntity>> = dao.observeEnabled()

    suspend fun insert(item: MustDoEntity): Long = dao.insert(item)

    /** 便捷新增 */
    suspend fun add(weekday: Int, content: String, timeOfDay: String): Long =
        dao.insert(MustDoEntity(weekday = weekday, content = content, timeOfDay = timeOfDay))

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    /**
     * 编辑必做项定义（weekday 1..5、content 1..200、timeOfDay "HH:mm"，由调用方校验）。
     * 跨周生效：同一 id 直接更新，不做按周快照。
     */
    suspend fun update(id: Long, weekday: Int, content: String, timeOfDay: String) =
        dao.update(id, weekday, content, timeOfDay)

    /** 供调度器一次性读取（含已关闭项，调用方按 enabled 过滤） */
    suspend fun getAllOnce(): List<MustDoEntity> = dao.getAllOnce()
}
