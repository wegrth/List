package com.example.nbook.reminder

import android.app.AlarmManager
import android.content.Context
import android.util.Log
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.repository.ModuleKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 提醒调度器（契约 §24.2）：
 * 1) 「先算完整计划 → 再改闹钟」：查询失败直接抛出，不取消任何既有闹钟；
 * 2) 勾选/编辑触发的重排去抖 300ms 合并；receiver/开机走立即重排；
 * 3) requestCode = kind 段 + itemId，同分钟多条互不影响（Intent data 再兜一层唯一）；
 * 4) 每次重排补齐「已过期未提醒」条目的通知（同一 kind+item+日期只补一次）。
 */
object ReminderScheduler {
    private const val TAG = "ReminderScheduler"
    private const val PREFS_NAME = "nbook_reminder_schedule"
    private const val KEY_SCHEDULED_KEYS = "scheduled_alarm_keys"
    private const val KEY_LEGACY_CODES = "scheduled_alarm_codes"
    private const val KEY_LAST_NOTIFIED_PREFIX = "last_notified_"
    private const val DEBOUNCE_MS = 300L
    private const val SNOOZE_DELAY_MS = 10 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val schedulerMutex = Mutex()
    private val dispatchLock = Any()
    private var pendingJob: Job? = null

    /** UI 变更后调用：300ms 去抖合并，避免连续勾选/编辑触发多次全量重排 */
    fun scheduleAll(context: Context) {
        dispatch(context.applicationContext, debounce = true)
    }

    /** 闹钟触发 / 开机 / 改时间后调用：立即重排（不经过去抖） */
    fun scheduleAllNow(context: Context) {
        dispatch(context.applicationContext, debounce = false)
    }

    /**
     * 广播 receiver 专用：配合 goAsync() 在后台线程完成一次立即重排，完成后回调（用于 finish()）。
     * 保证 onReceive 返回后重排仍能跑完（开机/改时区/闹钟触发等场景）。
     */
    fun rescheduleAsync(context: Context, onFinished: () -> Unit) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                schedulerMutex.withLock {
                    runCatching { reschedule(appContext) }
                        .onFailure { Log.w(TAG, "重排提醒失败，保留既有闹钟", it) }
                }
            } finally {
                runCatching { onFinished() }
            }
        }
    }

    /** 取消全部已排闹钟（不读库，可在主线程调用） */
    fun cancelAll(context: Context) {
        cancelScheduled(context.applicationContext)
    }

    /** 供 UI 在编辑/勾选/删除待办后调用，等价 scheduleAll（幂等，去抖） */
    fun scheduleTodoReminders(context: Context) = scheduleAll(context)

    /** 「稍后 10 分钟」：补一个一次性闹钟，触发后仍走 ReminderReceiver 发通知 */
    fun snooze(
        context: Context,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return@launch
                val intent = ReminderKeys.snoozeIntent(appContext, kind, itemId, title, text, occurrenceKey)
                scheduleAlarm(
                    context = appContext,
                    alarmManager = alarmManager,
                    requestCode = ReminderKeys.requestCode(kind, itemId),
                    triggerAtMillis = System.currentTimeMillis() + SNOOZE_DELAY_MS,
                    intent = intent,
                )
            }.onFailure { Log.w(TAG, "稍后提醒排程失败 kind=" + kind, it) }
        }
    }

    /** 记录某次触发的通知已展示（补发去重依据）；广播 receiver 与调度器同进程 */
    internal fun markNotified(context: Context, kind: String, itemId: Long, occurrenceKey: String) {
        if (occurrenceKey.isEmpty()) return
        prefs(context)
            .edit()
            .putString(KEY_LAST_NOTIFIED_PREFIX + kind + ":" + itemId, occurrenceKey)
            .commit()
    }

    private fun dispatch(appContext: Context, debounce: Boolean) {
        synchronized(dispatchLock) {
            pendingJob?.cancel()
            pendingJob = scope.launch {
                if (debounce) delay(DEBOUNCE_MS)
                schedulerMutex.withLock {
                    runCatching { reschedule(appContext) }
                        .onFailure { Log.w(TAG, "重排提醒失败，保留既有闹钟", it) }
                }
            }
        }
    }

    private suspend fun reschedule(context: Context) {
        val application = context.applicationContext as? NBookApplication ?: return
        val container = runCatching { application.container }.getOrNull() ?: return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        // 1) 先算完整计划：查询异常会抛出 → 不触碰任何既有闹钟
        val plans = computePlans(context, container)

        // 2) 补发已过期未提醒的条目（同一 kind+item+日期只发一次）
        notifyMissed(context, plans.missed)

        // 3) 应用：取消不在新计划中的旧闹钟，再排新闹钟（单项失败不影响其它项）
        cancelLegacyScheduled(context, alarmManager)
        applyPlans(context, alarmManager, plans.alarms)
    }

    private data class AlarmPlan(
        val kind: String,
        val itemId: Long,
        val requestCode: Int,
        val triggerAtMillis: Long,
        val title: String,
        val text: String,
        val occurrenceKey: String,
    ) {
        val itemKey: String get() = kind + ":" + itemId
    }

    private data class MissedReminder(
        val kind: String,
        val itemId: Long,
        val title: String,
        val text: String,
        val occurrenceKey: String,
        val occurredAtMillis: Long,
    )

    private data class Plans(
        val alarms: List<AlarmPlan>,
        val missed: List<MissedReminder>,
    )

    /** 完整读取数据库并算出「要排的闹钟」与「要补发的过期提醒」；任一步失败即抛出 */
    private suspend fun computePlans(context: Context, container: com.example.nbook.data.AppContainer): Plans {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val todayKey = today.toString()
        val alarms = mutableListOf<AlarmPlan>()
        val missed = mutableListOf<MissedReminder>()
        val defaultTitle = context.getString(R.string.reminder_notif_default_title)

        // 每日提醒（始终生效，无模块开关）
        container.reminderRepository.getAllOnce()
            .filter { it.enabled }
            .forEach { item ->
                val time = ReminderKeys.parseTimeOfDay(item.timeOfDay) ?: return@forEach
                val label = item.label.ifBlank { defaultTitle }
                val text = context.getString(R.string.reminder_notif_daily_text)
                val todayAtTime = today.atTime(time)
                val todayOccurrence = ReminderKeys.occurrenceKey(ReminderIntents.KIND_REMINDER, item.id, today)
                if (!todayAtTime.isAfter(now) && !wasNotified(context, ReminderIntents.KIND_REMINDER, item.id, todayOccurrence)) {
                    missed += MissedReminder(
                        kind = ReminderIntents.KIND_REMINDER,
                        itemId = item.id,
                        title = label,
                        text = text,
                        occurrenceKey = todayOccurrence,
                        occurredAtMillis = ReminderKeys.toMillis(todayAtTime),
                    )
                }
                val next = if (todayAtTime.isAfter(now)) todayAtTime else todayAtTime.plusDays(1)
                alarms += AlarmPlan(
                    kind = ReminderIntents.KIND_REMINDER,
                    itemId = item.id,
                    requestCode = ReminderKeys.requestCode(ReminderIntents.KIND_REMINDER, item.id),
                    triggerAtMillis = ReminderKeys.toMillis(next),
                    title = label,
                    text = text,
                    occurrenceKey = ReminderKeys.occurrenceKey(
                        ReminderIntents.KIND_REMINDER,
                        item.id,
                        next.toLocalDate(),
                    ),
                )
            }

        // 必做星：保留模块开关（无记录 = 关闭）
        if (container.moduleRepository.isEnabled(ModuleKeys.MUST_DO)) {
            val title = context.getString(R.string.reminder_notif_mustdo_title)
            container.mustDoRepository.getAllOnce()
                .filter { it.enabled && it.weekday in 1..5 }
                .forEach { item ->
                    val time = ReminderKeys.parseTimeOfDay(item.timeOfDay) ?: return@forEach
                    val content = item.content.ifBlank { title }
                    val todayAtTime = today.atTime(time)
                    val todayOccurrence = ReminderKeys.occurrenceKey(ReminderIntents.KIND_MUST_DO, item.id, today)
                    val isTodayWeekday = todayAtTime.dayOfWeek.value == item.weekday
                    if (isTodayWeekday && !todayAtTime.isAfter(now) && !wasNotified(context, ReminderIntents.KIND_MUST_DO, item.id, todayOccurrence)) {
                        missed += MissedReminder(
                            kind = ReminderIntents.KIND_MUST_DO,
                            itemId = item.id,
                            title = title,
                            text = content,
                            occurrenceKey = todayOccurrence,
                            occurredAtMillis = ReminderKeys.toMillis(todayAtTime),
                        )
                    }
                    val next = nextWeekdayTrigger(item.weekday, time, now)
                    alarms += AlarmPlan(
                        kind = ReminderIntents.KIND_MUST_DO,
                        itemId = item.id,
                        requestCode = ReminderKeys.requestCode(ReminderIntents.KIND_MUST_DO, item.id),
                        triggerAtMillis = ReminderKeys.toMillis(next),
                        title = title,
                        text = content,
                        occurrenceKey = ReminderKeys.occurrenceKey(
                            ReminderIntents.KIND_MUST_DO,
                            item.id,
                            next.toLocalDate(),
                        ),
                    )
                }
        }

        // 待办提醒：date >= 今天、未完成、reminderTime 非空
        val todoTitle = context.getString(R.string.reminder_notif_todo_title)
        container.todoRepository.todosWithReminder(todayKey)
            .filter { !it.isDone && it.reminderTime.isNotBlank() }
            .forEach { item ->
                val date = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: return@forEach
                val time = ReminderKeys.parseTimeOfDay(item.reminderTime) ?: return@forEach
                val trigger = date.atTime(time)
                val occurrence = ReminderKeys.occurrenceKey(ReminderIntents.KIND_TODO, item.id, date)
                if (trigger.isAfter(now)) {
                    alarms += AlarmPlan(
                        kind = ReminderIntents.KIND_TODO,
                        itemId = item.id,
                        requestCode = ReminderKeys.requestCode(ReminderIntents.KIND_TODO, item.id),
                        triggerAtMillis = ReminderKeys.toMillis(trigger),
                        title = todoTitle,
                        text = item.content,
                        occurrenceKey = occurrence,
                    )
                } else if (!wasNotified(context, ReminderIntents.KIND_TODO, item.id, occurrence)) {
                    missed += MissedReminder(
                        kind = ReminderIntents.KIND_TODO,
                        itemId = item.id,
                        title = todoTitle,
                        text = item.content,
                        occurrenceKey = occurrence,
                        occurredAtMillis = ReminderKeys.toMillis(trigger),
                    )
                }
            }

        return Plans(alarms = alarms, missed = missed)
    }

    private fun applyPlans(context: Context, alarmManager: AlarmManager, alarms: List<AlarmPlan>) {
        val oldKeys = readScheduledKeys(context)
        val newKeys = alarms.mapTo(linkedSetOf<String>()) { it.itemKey }

        // 取消不在新计划中的旧闹钟（查询成功才走到这里，不会因失败清空）
        (oldKeys - newKeys).forEach { key ->
            runCatching { cancelKey(context, alarmManager, key) }
                .onFailure { Log.w(TAG, "取消旧闹钟失败 key=" + key, it) }
        }

        val applied = LinkedHashSet<String>()
        alarms.forEach { plan ->
            val intent = ReminderKeys.fireIntent(
                context = context,
                kind = plan.kind,
                itemId = plan.itemId,
                title = plan.title,
                text = plan.text,
                occurrenceKey = plan.occurrenceKey,
            )
            val scheduled = scheduleAlarm(
                context = context,
                alarmManager = alarmManager,
                requestCode = plan.requestCode,
                triggerAtMillis = plan.triggerAtMillis,
                intent = intent,
            )
            if (scheduled) {
                applied += plan.itemKey
            } else if (oldKeys.contains(plan.itemKey)) {
                // 单项排程失败：保留原闹钟与记录，不清空
                applied += plan.itemKey
            }
        }
        saveScheduledKeys(context, applied)
        Log.i(TAG, "提醒重排完成，闹钟 " + applied.size + " 个")
    }

    private fun notifyMissed(context: Context, missed: List<MissedReminder>) {
        if (missed.isEmpty()) return
        if (!ReminderPermissions.hasNotificationPermission(context)) {
            Log.w(TAG, "无通知权限，跳过补发 " + missed.size + " 条过期提醒")
            return
        }
        // 最近的一条用全屏提醒，其余作为普通高优先级通知，避免连续全屏刷屏
        missed.sortedByDescending { it.occurredAtMillis }.forEachIndexed { index, item ->
            val shown = ReminderNotifier.show(
                context = context,
                kind = item.kind,
                itemId = item.itemId,
                title = item.title,
                text = item.text,
                occurrenceKey = item.occurrenceKey,
                fullScreen = index == 0,
            )
            if (shown) {
                markNotified(context, item.kind, item.itemId, item.occurrenceKey)
            }
        }
    }

    /**
     * 排一个闹钟：有精确闹钟权限用 setExactAndAllowWhileIdle，
     * 无权限（API 31+ 默认不授予）降级 setAndAllowWhileIdle —— 状态由 ReminderPermissions 如实上报 UI。
     */
    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        intent: android.content.Intent,
    ): Boolean {
        val pendingIntent = ReminderKeys.alarmPendingIntent(context, requestCode, intent)
        return try {
            if (ReminderPermissions.canScheduleExactAlarms(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            true
        } catch (security: SecurityException) {
            Log.w(TAG, "精确闹钟被拒，降级为非精确闹钟", security)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }.isSuccess
        } catch (t: Throwable) {
            Log.w(TAG, "排闹钟失败 requestCode=" + requestCode, t)
            false
        }
    }

    private fun cancelScheduled(context: Context) {
        runCatching {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return@runCatching
            readScheduledKeys(context).forEach { key ->
                runCatching { cancelKey(context, alarmManager, key) }
            }
            clearScheduledKeys(context)
            cancelLegacyScheduled(context, alarmManager)
        }.onFailure { Log.w(TAG, "取消提醒失败", it) }
    }

    private fun cancelKey(context: Context, alarmManager: AlarmManager, key: String) {
        val parsed = ReminderKeys.parseItemKey(key) ?: return
        val pendingIntent = ReminderKeys.cancelTarget(context, parsed.first, parsed.second)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /** 旧版本（requestCode 数字集合）遗留闹钟清理：一次性兼容，避免升级后重复响 */
    private fun cancelLegacyScheduled(context: Context, alarmManager: AlarmManager) {
        val legacy = prefs(context).getStringSet(KEY_LEGACY_CODES, emptySet()).orEmpty()
        if (legacy.isEmpty()) return
        legacy.forEach { raw ->
            val requestCode = raw.toIntOrNull() ?: return@forEach
            runCatching {
                val intent = android.content.Intent(context, ReminderReceiver::class.java)
                    .setAction(ReminderKeys.ACTION_FIRE)
                val pendingIntent = ReminderKeys.alarmPendingIntent(context, requestCode, intent)
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        prefs(context).edit().remove(KEY_LEGACY_CODES).apply()
    }

    /** 必做星的下一次触发：下一个 weekday 的 HH:mm（今天该星期已过则下周） */
    private fun nextWeekdayTrigger(weekday: Int, time: LocalTime, now: LocalDateTime): LocalDateTime {
        val todayAtTime = now.toLocalDate().atTime(time)
        val delta = Math.floorMod(weekday - todayAtTime.dayOfWeek.value, 7)
        var next = todayAtTime.plusDays(delta.toLong())
        if (!next.isAfter(now)) next = next.plusDays(7)
        return next
    }

    private fun wasNotified(context: Context, kind: String, itemId: Long, occurrenceKey: String): Boolean =
        prefs(context).getString(KEY_LAST_NOTIFIED_PREFIX + kind + ":" + itemId, null) == occurrenceKey

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readScheduledKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_SCHEDULED_KEYS, emptySet())?.toSet().orEmpty()

    private fun saveScheduledKeys(context: Context, keys: Set<String>) {
        prefs(context).edit().putStringSet(KEY_SCHEDULED_KEYS, keys.toSet()).apply()
    }

    private fun clearScheduledKeys(context: Context) {
        prefs(context).edit().remove(KEY_SCHEDULED_KEYS).apply()
    }
}
