package com.example.nbook.data.repository

import com.example.nbook.data.dao.ModuleDao
import com.example.nbook.data.entity.ModuleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 功能板块 key 常量；新增板块 = 加 key + 记录 + 设置页开关 + 底栏 tab */
object ModuleKeys {
    const val REMINDER = "reminder"
    const val MUST_DO = "must_do"
}

/** 模块仓储：无记录视为关闭 */
class ModuleRepository(private val dao: ModuleDao) {
    fun observeEnabled(key: String): Flow<Boolean> = dao.observeEnabled(key).map { it ?: false }

    /** 只含已存在的记录 */
    fun observeAll(): Flow<Map<String, Boolean>> =
        dao.observeAll().map { list -> list.associate { it.key to it.enabled } }

    suspend fun setEnabled(key: String, enabled: Boolean) =
        dao.upsert(ModuleEntity(key = key, enabled = enabled))

    suspend fun isEnabled(key: String): Boolean = dao.isEnabledOnce(key) ?: false
}
