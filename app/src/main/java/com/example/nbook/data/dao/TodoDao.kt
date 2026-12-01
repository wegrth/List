package com.example.nbook.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.nbook.data.entity.TodoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    /**
     * 某清单某日待办：普通任务(date = :date) ∪ 周期任务(:date 落在 durationStart..durationEnd)。
     * UNION 去重（普通+周期同一天只出现一次），整体按 createdAt 排序。
     */
    @Query("SELECT * FROM todos WHERE groupId = :groupId AND date = :date UNION SELECT * FROM todos WHERE groupId = :groupId AND durationStart != '' AND durationEnd != '' AND :date BETWEEN durationStart AND durationEnd ORDER BY createdAt ASC, id ASC")
    fun observeByDate(groupId: Long, date: String): Flow<List<TodoEntity>>

    /** 该组全部日期的待办（导出「全部」用），按日期倒序、同日按创建顺序 */
    @Query("SELECT * FROM todos WHERE groupId = :groupId ORDER BY date DESC, createdAt ASC, id ASC")
    suspend fun getAllForGroup(groupId: Long): List<TodoEntity>

    /** 逾期未完成（普通任务）：周期任务不属于跨天处理对象，必须排除，否则会被改 date 甚至删除 */
    @Query("SELECT * FROM todos WHERE date < :todayKey AND isDone = 0 AND (durationStart = '' OR durationEnd = '')")
    suspend fun overdueOpen(todayKey: String): List<TodoEntity>

    @Insert
    suspend fun insert(todo: TodoEntity): Long

    /** 撤销删除用：按原 id 写回（REPLACE，已存在则覆盖） */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(todo: TodoEntity): Long

    /** 仅修改待办内容，不改归属日期与清单；内容校验由调用方保证 */
    @Query("UPDATE todos SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)

    @Query("UPDATE todos SET isDone = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE todos SET date = :date WHERE id IN (:ids)")
    suspend fun moveToDate(ids: List<Long>, date: String)

    @Query("DELETE FROM todos WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** 某日全部清单的待办（日历页用），按创建顺序 */
    @Query("SELECT * FROM todos WHERE date = :date UNION SELECT * FROM todos WHERE durationStart != '' AND durationEnd != '' AND :date BETWEEN durationStart AND durationEnd ORDER BY createdAt ASC, id ASC")
    fun observeByDateAllGroups(date: String): Flow<List<TodoEntity>>

    /** 日期区间内按天统计（普通任务；周期任务由仓储按天展开后合并）；含 date 列，故用 CalendarDayStat */
    @Query("SELECT date, COUNT(*) AS total, SUM(isDone) AS done FROM todos WHERE date BETWEEN :start AND :end AND (durationStart = '' OR durationEnd = '') GROUP BY date")
    fun observeDayStatsInRange(start: String, end: String): Flow<List<CalendarDayStat>>

    /** 与日期区间相交的周期任务（跨天任务），仓储负责按天展开计入统计 */
    @Query("SELECT * FROM todos WHERE durationStart != '' AND durationEnd != '' AND durationStart <= :end AND durationEnd >= :start")
    fun observePeriodicTodosInRange(start: String, end: String): Flow<List<TodoEntity>>

    /**
     * 日期区间内全部待办：普通任务(date 在区间内) ∪ 周期任务(与区间相交)，UNION 去重。
     * 日历页/区间视图一次性取数用；按 date、createdAt、id 升序。
     */
    @Query("SELECT * FROM todos WHERE date BETWEEN :start AND :end UNION SELECT * FROM todos WHERE durationStart != '' AND durationEnd != '' AND durationStart <= :end AND durationEnd >= :start ORDER BY date ASC, createdAt ASC, id ASC")
    fun observeTodosInRange(start: String, end: String): Flow<List<TodoEntity>>

    @Query("SELECT * FROM todos WHERE id = :id")
    suspend fun getById(id: Long): TodoEntity?

    /** 待办提醒候选：有提醒时间、日期不早于 fromKey、未完成 */
    @Query("SELECT * FROM todos WHERE reminderTime != '' AND date >= :fromKey AND isDone = 0 ORDER BY date ASC, reminderTime ASC, id ASC")
    suspend fun todosWithReminder(fromKey: String): List<TodoEntity>

    /** 任务详情页整单更新（契约 §14.3 顺序：id, content, note, date, durationMinutes, durationStart, durationEnd, reminderTime, priority） */
    @Query("UPDATE todos SET content = :content, note = :note, date = :date, durationMinutes = :durationMinutes, durationStart = :durationStart, durationEnd = :durationEnd, reminderTime = :reminderTime, priority = :priority WHERE id = :id")
    suspend fun updateTask(
        id: Long,
        content: String,
        note: String,
        date: String,
        durationMinutes: Int,
        durationStart: String,
        durationEnd: String,
        reminderTime: String,
        priority: Int,
    )
}
