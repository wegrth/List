package com.example.nbook.data.rollover

import androidx.room.withTransaction
import com.example.nbook.data.NBookDatabase
import com.example.nbook.data.dao.TodoDao
import com.example.nbook.data.entity.SettingEntity
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.repository.SettingsRepository
import com.example.nbook.data.util.Dates
import java.time.LocalDate

/** 跨天处理结果类型 */
enum class RolloverOutcome { SKIPPED, MOVED, KEPT, DELETED }

data class RolloverResult(val outcome: RolloverOutcome, val affectedCount: Int, val todayKey: String)

/**
 * 跨天引擎：三处触发（启动 / 进入详情页 / 日期变更）共用。
 * 幂等：同一 todayKey 只执行一次；读取 + 修改 + 写 lastRolloverDate 全在同一事务内。
 */
class CarryOverEngine(
    private val database: NBookDatabase,
    private val todoDao: TodoDao,
    private val settingsRepository: SettingsRepository,
) {
    suspend fun applyIfNeeded(today: LocalDate = LocalDate.now()): RolloverResult {
        val todayKey = Dates.key(today)
        return database.withTransaction {
            val current = settingsRepository.current()
            if (!CarryOverPlanner.shouldApply(todayKey, current.lastRolloverDate)) {
                // 今天已处理过：不做任何修改
                RolloverResult(RolloverOutcome.SKIPPED, 0, todayKey)
            } else {
                val settingDao = database.settingDao()
                val plan = CarryOverPlanner.plan(
                    policy = current.carryOverPolicy,
                    overdueOpen = todoDao.overdueOpen(todayKey),
                    todayKey = todayKey,
                    effectiveDate = current.carryOverEffectiveDate,
                )
                if (plan.moveIds.isNotEmpty()) {
                    todoDao.moveToDate(plan.moveIds, todayKey)
                }
                if (plan.deleteIds.isNotEmpty()) {
                    todoDao.deleteByIds(plan.deleteIds)
                }
                val outcome = when (current.carryOverPolicy) {
                    CarryOverPolicy.CARRY_OVER -> RolloverOutcome.MOVED
                    CarryOverPolicy.KEEP_ORIGINAL -> RolloverOutcome.KEPT
                    CarryOverPolicy.AUTO_DELETE -> RolloverOutcome.DELETED
                }
                val affected = when (current.carryOverPolicy) {
                    CarryOverPolicy.CARRY_OVER -> plan.moveIds.size
                    CarryOverPolicy.KEEP_ORIGINAL -> 0
                    CarryOverPolicy.AUTO_DELETE -> plan.deleteIds.size
                }
                // 事务内直接写 DAO，避免经仓储再开嵌套事务
                settingDao.upsert(
                    (settingDao.get() ?: SettingEntity()).copy(
                        carryOverPolicy = current.carryOverPolicy.name,
                        darkMode = current.darkMode.name,
                        lastRolloverDate = todayKey,
                        carryOverEffectiveDate = current.carryOverEffectiveDate,
                    )
                )
                RolloverResult(outcome, affected, todayKey)
            }
        }
    }
}
