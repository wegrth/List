package com.example.nbook.data.repository

import com.example.nbook.data.dao.GroupDao
import com.example.nbook.data.dao.TodoDao
import com.example.nbook.data.entity.GroupEntity
import com.example.nbook.data.model.GroupSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 清单仓储：清单列表 + 今日进度汇总 */
class GroupRepository(
    private val groupDao: GroupDao,
    private val todoDao: TodoDao,
) {
    /** 按 createdAt 升序；当日无待办的清单 done=0 total=0 */
    fun observeSummaries(dateKey: String): Flow<List<GroupSummary>> =
        groupDao.observeAll().combine(todoDao.observeDayStats(dateKey)) { groups, stats ->
            val statByGroup = stats.associateBy { it.groupId }
            groups.map { group ->
                val stat = statByGroup[group.id]
                GroupSummary(
                    groupId = group.id,
                    name = group.name,
                    doneCount = stat?.done ?: 0,
                    totalCount = stat?.total ?: 0,
                )
            }
        }

    fun observeGroup(id: Long): Flow<GroupEntity?> = groupDao.observeById(id)

    suspend fun create(name: String): Long = groupDao.insert(GroupEntity(name = name))

    suspend fun rename(id: Long, name: String) = groupDao.rename(id, name)

    suspend fun delete(id: Long) = groupDao.delete(id)

    suspend fun existsByName(name: String): Boolean = groupDao.countByName(name) > 0
}
