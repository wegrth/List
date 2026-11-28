package com.example.nbook.reminder

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.nbook.NBookApplication
import com.example.nbook.data.repository.ModuleKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 提醒调度器（契约 §10.4）。
 *
 * scheduleAll：先取消全部旧 PendingIntent，再按「项开关（必做星另有模块开关）」重排：
 *  - 每日提醒：始终生效（提醒板块无模块开关），下次 = 今天 HH:mm（今天已过则明天该时刻）
 *  - 必做星：  下次 = 下一个该 weekday 的 HH:mm（今天该星期已过则下周）
 *  - 待办提醒：待办自身 date + reminderTime（date >= 今天、未完成、HH:mm 非空），
 *              到点只发通知，不锁屏、不清后台
 *
 * 方法立即返回：Room 查询不可在主线程执行，实际排程在 IO 线程完成。
 */
object ReminderScheduler {
    private const val TAG = "ReminderScheduler"
    private const val PREFS_NAME = "nbook_reminder_schedule"
    private const val KEY_CODES = "scheduled_alarm_codes"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    /** 取消全部旧闹钟并按当前数据库重排；可重复调用（幂等） */
    fun scheduleAll(context: Context) {
        val appContext = context.applicationContext
        cancelScheduled(appContext)
        scope.launch {
            mutex.withLock {
                runCatching { doScheduleAll(appContext) }
                    .onFailure { Log.w(TAG, "重排提醒失败", it) }
            }
        }
    }

    /** 取消全部已排闹钟（不读库，可在主线程调用） */
    fun cancelAll(context: Context) {
        cancelScheduled(context.applicationContext)
    }

    /**
     * 供 UI 在「编辑待办 / 勾选完成 / 删除待办」后直接调用。
     * 实现为统一重排（等价 scheduleAll，幂等）：一次取消并重排全部闹钟，
     * 保证待办提醒与提醒/必做星闹钟始终保持与数据库一致。
     */
    fun scheduleTodoReminders(context: Context) = scheduleAll(context)

    private suspend fun doScheduleAll(context: Context) {
        val application = context.applicationContext as? NBookApplication ?: return
        val container = runCatching { application.container }.getOrNull() ?: return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        val scheduled = mutableSetOf<String>()
        // 提醒板块已无模块开关（契约 §12.3：始终生效）：不看 REMINDER 模块 flag，只按自身 enabled 排程
        val reminders = runCatching { container.reminderRepository.getAllOnce() }.getOrDefault(emptyList())
        reminders.filter { it.enabled }.forEach { item ->
            val time = ReminderKeys.parseTimeOfDay(item.timeOfDay) ?: return@forEach
            val code = ReminderKeys.requestCode(ReminderKeys.KIND_REMINDER, item.id)
            val label = item.label.ifBlank { DEFAULT_REMINDER_LABEL }
            val intent = ReminderKeys.fireIntent(
                context,
                ReminderKeys.KIND_REMINDER,
                item.id,
                label,
                "点击查看今日清单",
            )
            if (scheduleAlarm(context, alarmManager, code, nextDailyTrigger(time), intent)) {
                scheduled += code.toString()
            }
        }
        // 必做星仍保留模块开关（无记录 = 关闭），关闭时不排其闹钟
        if (container.moduleRepository.isEnabled(ModuleKeys.MUST_DO)) {
            val mustDos = runCatching { container.mustDoRepository.getAllOnce() }.getOrDefault(emptyList())
            mustDos.filter { it.enabled && it.weekday in 1..5 }.forEach { item ->
                val time = ReminderKeys.parseTimeOfDay(item.timeOfDay) ?: return@forEach
                val code = ReminderKeys.requestCode(ReminderKeys.KIND_MUST_DO, item.id)
                val content = item.content.ifBlank { DEFAULT_MUST_DO_LABEL }
                val intent = ReminderKeys.fireIntent(
                    context,
                    ReminderKeys.KIND_MUST_DO,
                    item.id,
                    DEFAULT_MUST_DO_LABEL,
                    content,
                )
                val triggerAt = nextWeekdayTrigger(item.weekday, time)
                if (scheduleAlarm(context, alarmManager, code, triggerAt, intent)) {
                    scheduled += code.toString()
                }
            }
        }
        // 待办提醒：data >= 今天、未完成、reminderTime 非空 → 在待办所属日期的 HH:mm 排闹钟。
        // 到点只发高优先级通知，不锁屏、不清后台（由 ReminderForegroundService 按 kind 区分）。
        val todoReminders = runCatching {
            container.todoRepository.todosWithReminder(LocalDate.now().toString())
        }.getOrDefault(emptyList())
        val now = LocalDateTime.now()
        todoReminders
            .filter { !it.isDone && it.reminderTime.isNotBlank() }
            .forEach { item ->
                val date = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: return@forEach
                val time = ReminderKeys.parseTimeOfDay(item.reminderTime) ?: return@forEach
                val trigger = date.atTime(time)
                // 今天该时刻已过：不再排（避免闹钟立即触发）
                if (!trigger.isAfter(now)) return@forEach
                val code = ReminderKeys.requestCode(ReminderKeys.KIND_TODO, item.id)
                val intent = ReminderKeys.fireIntent(
                    context,
                    ReminderKeys.KIND_TODO,
                    item.id,
                    TODO_REMINDER_TITLE,
                    item.content,
                )
                val triggerAt = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                if (scheduleAlarm(context, alarmManager, code, triggerAt, intent)) {
                    scheduled += code.toString()
                }
            }

        saveScheduledCodes(context, scheduled)
        Log.i(TAG, "提醒重排完成，共 " + scheduled.size + " 个闹钟")
    }

    /**
     * 排一个闹钟：有精确闹钟权限用 setExactAndAllowWhileIdle，
     * 无权限（API 31+ 未被授予）降级 setAndAllowWhileIdle。
     */
    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        intent: Intent,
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
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        readScheduledCodes(context).forEach { raw ->
            val code = raw.toIntOrNull() ?: return@forEach
            runCatching {
                val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderKeys.ACTION_FIRE)
                val pendingIntent = ReminderKeys.alarmPendingIntent(context, code, intent)
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        clearScheduledCodes(context)
    }

    /** 每日提醒的下一次触发：今天 HH:mm，已过则明天该时刻 */
    private fun nextDailyTrigger(time: LocalTime, now: LocalDateTime = LocalDateTime.now()): Long {
        val todayAtTime = now.toLocalDate().atTime(time)
        val next = if (todayAtTime.isAfter(now)) todayAtTime else todayAtTime.plusDays(1)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /** 必做星的下一次触发：下一个 weekday（1=周一…5=周五）的 HH:mm，已过则下周 */
    private fun nextWeekdayTrigger(
        weekday: Int,
        time: LocalTime,
        now: LocalDateTime = LocalDateTime.now(),
    ): Long {
        val todayAtTime = now.toLocalDate().atTime(time)
        val delta = Math.floorMod(weekday - todayAtTime.dayOfWeek.value, 7)
        var next = todayAtTime.plusDays(delta.toLong())
        if (!next.isAfter(now)) next = next.plusDays(7)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readScheduledCodes(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_CODES, emptySet())?.toSet().orEmpty()

    private fun saveScheduledCodes(context: Context, codes: Set<String>) {
        prefs(context).edit().putStringSet(KEY_CODES, codes.toSet()).apply()
    }

    private fun clearScheduledCodes(context: Context) {
        prefs(context).edit().remove(KEY_CODES).apply()
    }

    private const val DEFAULT_REMINDER_LABEL = "提醒"
    private const val DEFAULT_MUST_DO_LABEL = "必做星"
    private const val TODO_REMINDER_TITLE = "待办提醒"
}
