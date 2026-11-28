package com.example.nbook.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 提醒 / 必做星共用的闹钟常量、Intent 构造与 HH:mm 解析 */
internal object ReminderKeys {
    const val ACTION_FIRE = "com.example.nbook.reminder.action.FIRE"

    const val EXTRA_KIND = "com.example.nbook.reminder.extra.KIND"
    const val EXTRA_ITEM_ID = "com.example.nbook.reminder.extra.ITEM_ID"
    const val EXTRA_TITLE = "com.example.nbook.reminder.extra.TITLE"
    const val EXTRA_TEXT = "com.example.nbook.reminder.extra.TEXT"

    /** 全屏通知 / 点击通知回到 App 时附带，表示来源是提醒 */
    const val EXTRA_OPEN_REMINDER = ReminderPermissions.EXTRA_OPEN_REMINDER

    const val KIND_REMINDER = "reminder"
    const val KIND_MUST_DO = "must_do"

    /** 待办提醒（todo.date + todo.reminderTime）：到点只发通知，不锁屏/不清后台 */
    const val KIND_TODO = "todo"

    const val CHANNEL_ID = "reminder"

    /** PendingIntent requestCode 分段：提醒 10xxxx，必做星 20xxxx，待办提醒 30xxxx，同段内按 itemId 取模 */
    private const val REQUEST_BASE_REMINDER = 100_000
    private const val REQUEST_BASE_MUST_DO = 200_000
    private const val REQUEST_BASE_TODO = 300_000
    private const val REQUEST_ID_MOD = 50_000

    private val TIME_OF_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun requestCode(kind: String, itemId: Long): Int {
        val base = when (kind) {
            KIND_MUST_DO -> REQUEST_BASE_MUST_DO
            KIND_TODO -> REQUEST_BASE_TODO
            else -> REQUEST_BASE_REMINDER
        }
        return base + (itemId % REQUEST_ID_MOD).toInt()
    }

    /** 契约要求 timeOfDay 只接受 "HH:mm"；脏值返回 null（该条跳过，不排闹钟） */
    fun parseTimeOfDay(raw: String?): LocalTime? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalTime.parse(raw.trim(), TIME_OF_DAY_FORMAT) }.getOrNull()
    }

    /** 不带 extras 的骨架 Intent：PendingIntent 匹配只看 action/component/data，extras 不参与 */
    private fun skeletonIntent(context: Context): Intent =
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE)

    fun fireIntent(context: Context, kind: String, itemId: Long, title: String, text: String): Intent =
        skeletonIntent(context)
            .putExtra(EXTRA_KIND, kind)
            .putExtra(EXTRA_ITEM_ID, itemId)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_TEXT, text)

    fun alarmPendingIntent(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 取消该 requestCode 对应的旧闹钟（同一 requestCode 的闹钟只会存在一个） */
    fun cancelAlarm(context: Context, requestCode: Int) {
        runCatching {
            PendingIntent.getBroadcast(
                context,
                requestCode,
                skeletonIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ).cancel()
        }
    }
}
