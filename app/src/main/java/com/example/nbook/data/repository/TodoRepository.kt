package com.example.nbook.data.repository

import androidx.room.withTransaction
import com.example.nbook.data.NBookDatabase
import com.example.nbook.data.dao.CalendarDayStat
import com.example.nbook.data.dao.DayStat
import com.example.nbook.data.dao.TodoDao
import com.example.nbook.data.dao.TodoDayCompletionDao
import com.example.nbook.data.entity.TodoDayCompletionEntity
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.TodoOrdering
import com.example.nbook.data.util.Dates
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** 待办仓储：按清单 + 日期读写，含周期任务（跨天）与每日完成记录 */
class TodoRepository(
    private val database: NBookDatabase,
    private val todoDao: TodoDao,
    private val completionDao: TodoDayCompletionDao,
) {
    /**
     * 某清单某日待办：普通(date=当日) ∪ 周期(当日落在 durationStart..durationEnd)。
     * 展示排序：未完成在前，按优先级高→低，已完成沉底（SQL 不动，仅内存排序）。
     */
    fun observeByDate(groupId: Long, dateKey: String): Flow<List<TodoEntity>> =
        todoDao.observeByDate(groupId, dateKey).map { list -> list.sortedWith(TodoOrdering.listComparator) }

    /** 某日全部清单的待办（清单页「全部」），规则与排序同上 */
    fun observeByDateAllGroups(dateKey: String): Flow<List<TodoEntity>> =
        todoDao.observeByDateAllGroups(dateKey).map { list -> list.sortedWith(TodoOrdering.listComparator) }

    /** 日期区间内全部待办（普通任务 date 在区间内 ∪ 周期任务与区间相交），按 date 升序 */
    fun observeTodosInRange(start: String, end: String): Flow<List<TodoEntity>> =
        todoDao.observeTodosInRange(start, end)

    /** 日期区间内全部每日完成记录，调用方按 todoId 自行关联（不含 join，避免 N 次查询） */
    fun observeCompletionsInRange(start: String, end: String): Flow<List<TodoDayCompletionEntity>> =
        completionDao.observeInRange(start, end)

    /**
     * 日期区间内按天统计（日历页画点）：
     * 普通任务按自身 date 计入；周期任务在其覆盖的每一天各计 1 条，done 取该日完成记录。
     */
    fun observeDayStatsInRange(start: String, end: String): Flow<List<CalendarDayStat>> =
        combine(
            todoDao.observeDayStatsInRange(start, end),
            todoDao.observePeriodicTodosInRange(start, end),
            completionDao.observeInRange(start, end),
        ) { normalStats, periodicTodos, completions ->
            val totalByDate = HashMap<String, Int>()
            val doneByDate = HashMap<String, Int>()
            normalStats.forEach { stat ->
                totalByDate[stat.date] = (totalByDate[stat.date] ?: 0) + stat.total
                doneByDate[stat.date] = (doneByDate[stat.date] ?: 0) + stat.done
            }
            val completedKeys = completions.mapTo(HashSet()) { it.todoId to it.date }
            val rangeStart = parseKeyOrNull(start) ?: return@combine emptyList()
            val rangeEnd = parseKeyOrNull(end) ?: return@combine emptyList()
            periodicTodos.forEach { todo ->
                val from = parseKeyOrNull(todo.durationStart) ?: return@forEach
                val to = parseKeyOrNull(todo.durationEnd) ?: return@forEach
                var day: LocalDate = if (from.isBefore(rangeStart)) rangeStart else from
                val last: LocalDate = if (to.isAfter(rangeEnd)) rangeEnd else to
                while (!day.isAfter(last)) {
                    val key = Dates.key(day)
                    totalByDate[key] = (totalByDate[key] ?: 0) + 1
                    if (completedKeys.contains(todo.id to key)) {
                        doneByDate[key] = (doneByDate[key] ?: 0) + 1
                    }
                    day = day.plusDays(1)
                }
            }
            totalByDate.keys.sorted().map { key ->
                CalendarDayStat(date = key, total = totalByDate[key] ?: 0, done = doneByDate[key] ?: 0)
            }
        }

    /**
     * 某日全部清单的分组进度（清单卡片「今日进度 x/y」）：
     * total = 当天普通任务 + 落在当天的周期任务；done = 普通 isDone + 周期当天有完成记录。
     */
    fun observeDayStatsAll(dateKey: String): Flow<List<DayStat>> =
        combine(
            todoDao.observeByDateAllGroups(dateKey),
            completionDao.observeForDate(dateKey),
        ) { todos, completions ->
            val doneTodoIds = completions.mapTo(HashSet()) { it.todoId }
            todos.groupBy { it.groupId }.map { (groupId, list) ->
                DayStat(
                    groupId = groupId,
                    total = list.size,
                    done = list.count { todo ->
                        val periodic = todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()
                        todo.isDone || (periodic && doneTodoIds.contains(todo.id))
                    },
                )
            }
        }

    /** 新增待办；note/durationMinutes/durationStart/durationEnd/reminderTime/priority 不传即默认值 */
    suspend fun add(
        groupId: Long,
        content: String,
        dateKey: String,
        note: String = "",
        durationMinutes: Int = 0,
        durationStart: String = "",
        durationEnd: String = "",
        durationDays: Int = 0,
        reminderTime: String = "",
        priority: Int = 0,
    ): Long {
        // 周期任务（跨天）的归属日必须等于 durationStart，避免被跨天引擎当成逾期项挪走
        val normalizedDate =
            if (durationStart.isNotEmpty() && durationEnd.isNotEmpty()) durationStart else dateKey
        return todoDao.insert(
            TodoEntity(
                groupId = groupId,
                content = content,
                date = normalizedDate,
                note = note,
                durationMinutes = durationMinutes,
                durationStart = durationStart,
                durationEnd = durationEnd,
                durationDays = durationDays,
                reminderTime = reminderTime,
                priority = priority,
            )
        )
    }

    /** 读取单条待办（任务详情页） */
    suspend fun load(id: Long): TodoEntity? = todoDao.getById(id)

    /** 读取该组全部日期的待办（导出全部用），按日期倒序。 */
    suspend fun loadAllForGroup(groupId: Long): List<TodoEntity> = todoDao.getAllForGroup(groupId)

    /** 待办提醒候选：有提醒时间、日期不早于 fromKey、未完成。 */
    suspend fun todosWithReminder(fromKey: String): List<TodoEntity> = todoDao.todosWithReminder(fromKey)

    /** 修改待办内容；调用方保证已 trim 且 1..TODO_MAX_LENGTH 字。 */
    suspend fun updateContent(id: Long, content: String) = todoDao.updateContent(id, content)

    /**
     * 任务详情页整单更新；参数顺序按契约，trim/长度校验由调用方保证。
     * 周期任务归属日强制 = durationStart；改回普通任务则用传入 date。
     * 同一事务内顺手清理越界完成记录：区间收缩删越界项，改回普通任务删全部。
     */
    suspend fun updateTask(
        id: Long,
        content: String,
        note: String,
        date: String,
        durationMinutes: Int,
        durationStart: String = "",
        durationEnd: String = "",
        reminderTime: String,
        priority: Int,
    ) {
        val periodic = durationStart.isNotEmpty() && durationEnd.isNotEmpty()
        val normalizedDate = if (periodic) durationStart else date
        database.withTransaction {
            todoDao.updateTask(
                id = id,
                content = content,
                note = note,
                date = normalizedDate,
                durationMinutes = durationMinutes,
                durationStart = durationStart,
                durationEnd = durationEnd,
                reminderTime = reminderTime,
                priority = priority,
            )
            if (periodic) {
                completionDao.deleteOutsideRange(id, durationStart, durationEnd)
            } else {
                completionDao.deleteAllForTodo(id)
            }
        }
    }

    suspend fun setDone(id: Long, done: Boolean) = todoDao.setDone(id, done)

    suspend fun delete(id: Long) = todoDao.delete(id)

    /**
     * 删除并返回完整快照（todo 行 + 全部周期完成日期），供 Snackbar 撤销。
     * 事务内先读后删；id 不存在返回 null。
     */
    suspend fun deleteWithSnapshot(todoId: Long): DeletedTodoSnapshot? =
        database.withTransaction {
            DeletedTodoOps.delete(
                todoId = todoId,
                loadTodo = { id -> todoDao.getById(id) },
                loadCompletionKeys = { id -> completionDao.dateKeysForTodo(id) },
                deleteTodo = { id -> todoDao.delete(id) },
            )
        }

    /**
     * 按快照恢复删除：原 id 写回 todos 行（REPLACE），并逐条恢复 completion（唯一键冲突忽略）。
     * @return false 表示快照非法（id 非正数）
     */
    suspend fun restore(snapshot: DeletedTodoSnapshot): Boolean =
        database.withTransaction {
            DeletedTodoOps.restore(
                snapshot = snapshot,
                upsertTodo = { todo -> todoDao.upsert(todo) },
                insertCompletion = { todoId, dateKey ->
                    completionDao.insert(TodoDayCompletionEntity(todoId = todoId, date = dateKey))
                },
            )
        }

    // ===== 周期任务每日完成记录 =====

    /** 该待办的全部完成记录（含日期） */
    fun observeCompletions(todoId: Long): Flow<List<TodoDayCompletionEntity>> =
        completionDao.observeForTodo(todoId)

    /** 该待办已完成的日期列表（周期任务打勾状态用，一次性拿全避免 N 次查询） */
    fun observeCompletionDates(todoId: Long): Flow<List<String>> = completionDao.observeDoneDates(todoId)

    /** 某天全部待办的完成记录（日历页批量：拿当天所有周期任务的完成态） */
    fun observeCompletionsOnDate(dateKey: String): Flow<List<TodoDayCompletionEntity>> =
        completionDao.observeForDate(dateKey)

    /** 单条完成记录；null = 当天未完成 */
    suspend fun getCompletion(todoId: Long, dateKey: String): TodoDayCompletionEntity? =
        completionDao.get(todoId, dateKey)

    /** 标记某天完成（幂等，重复调用不报错） */
    suspend fun markDayDone(todoId: Long, dateKey: String) =
        completionDao.insert(TodoDayCompletionEntity(todoId = todoId, date = dateKey))

    /** 取消某天的完成标记 */
    suspend fun unmarkDayDone(todoId: Long, dateKey: String) = completionDao.deleteBy(todoId, dateKey)

    /** 该待办累计完成天数 */
    suspend fun dayDoneCount(todoId: Long): Int = completionDao.countForTodo(todoId)

    /** 区间内完成天数（周期任务 n/N 的 n；日历/详情页用） */
    suspend fun dayDoneCountInRange(todoId: Long, start: String, end: String): Int =
        completionDao.countForTodoInRange(todoId, start, end)

    /** 某天是否已标记完成 */
    suspend fun isDayDone(todoId: Long, dateKey: String): Boolean =
        completionDao.get(todoId, dateKey) != null

    private fun parseKeyOrNull(key: String): LocalDate? =
        if (key.isBlank()) null else runCatching { Dates.parse(key) }.getOrNull()
}
