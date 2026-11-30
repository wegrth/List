package com.example.nbook.data.repository

import com.example.nbook.data.dao.GroupDao
import com.example.nbook.data.entity.GroupEntity
import com.example.nbook.data.model.GroupColors
import com.example.nbook.data.model.GroupSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 清单仓储：清单列表 + 今日进度汇总（含当天覆盖的周期任务） */
class GroupRepository(
    private val groupDao: GroupDao,
    private val todoRepository: TodoRepository,
) {
    /** 按 createdAt 升序；当日无待办的清单 done=0 total=0 */
    fun observeSummaries(dateKey: String): Flow<List<GroupSummary>> =
        groupDao.observeAll().combine(todoRepository.observeDayStatsAll(dateKey)) { groups, stats ->
            val statByGroup = stats.associateBy { it.groupId }
            groups.map { group ->
                val stat = statByGroup[group.id]
                GroupSummary(
                    groupId = group.id,
                    name = group.name,
                    doneCount = stat?.done ?: 0,
                    totalCount = stat?.total ?: 0,
                    color = group.color,
                )
            }
        }

    fun observeGroup(id: Long): Flow<GroupEntity?> = groupDao.observeById(id)

    suspend fun create(name: String): Long = groupDao.insert(GroupEntity(name = name))

    suspend fun rename(id: Long, name: String) = groupDao.rename(id, name)

    /**
     * 更新分组标签颜色：空串 = 清除，其余必须是 #RRGGBB 形式；
     * 非法值直接拒绝（不写库，UI 只传调色板值）。
     */
    suspend fun updateColor(groupId: Long, color: String) {
        require(GroupColors.isValidColor(color)) { "非法颜色值: " + color }
        groupDao.updateColor(groupId, color)
    }

    suspend fun delete(id: Long) = groupDao.delete(id)

    suspend fun existsByName(name: String): Boolean = groupDao.countByName(name) > 0
}
