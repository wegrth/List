package com.example.nbook.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 提醒引擎内部常量：action / extras / 渠道 / PendingIntent 身份 / 时间解析（契约 §24） */
internal object ReminderKeys {
    const val ACTION_FIRE = "com.example.nbook.reminder.action.FIRE"
    const val ACTION_DONE = "com.example.nbook.reminder.action.DONE"
    const val ACTION_SNOOZE = "com.example.nbook.reminder.action.SNOOZE"

    const val EXTRA_KIND = "com.example.nbook.reminder.extra.KIND"
    const val EXTRA_ITEM_ID = "com.example.nbook.reminder.extra.ITEM_ID"
    const val EXTRA_TITLE = "com.example.nbook.reminder.extra.TITLE"
    const val EXTRA_TEXT = "com.example.nbook.reminder.extra.TEXT"
    const val EXTRA_OCCURRENCE_KEY = "com.example.nbook.reminder.extra.OCCURRENCE_KEY"

    const val KIND_REMINDER = ReminderIntents.KIND_REMINDER
    const val KIND_MUST_DO = ReminderIntents.KIND_MUST_DO
    const val KIND_TODO = ReminderIntents.KIND_TODO

    const val CHANNEL_DAILY = "reminder_daily"
    const val CHANNEL_MUST_DO = "reminder_mustdo"
    const val CHANNEL_TODO = "reminder_todo"

    private const val URI_SCHEME = "nbook-reminder"
    private const val REQUEST_BASE_REMINDER = 10_000_000
    private const val REQUEST_BASE_MUST_DO = 20_000_000
    private const val REQUEST_BASE_TODO = 30_000_000
    private const val REQUEST_ID_MOD = 9_000_000L

    /** 通知相关 PendingIntent 相对闹钟 requestCode 的偏移（activity / broadcast 类型不同也不会互相顶掉） */
    const val OFFSET_CONTENT = 0
    const val OFFSET_FULL_SCREEN = 1_000_000
    const val OFFSET_DONE = 2_000_000
    const val OFFSET_SNOOZE = 3_000_000

    private val TIME_OF_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun kindBase(kind: String): Int = when (kind) {
        KIND_MUST_DO -> REQUEST_BASE_MUST_DO
        KIND_TODO -> REQUEST_BASE_TODO
        else -> REQUEST_BASE_REMINDER
    }

    /**
     * requestCode = kind 段 + itemId：同 kind 段内唯一，不同 kind 自然隔离，同分钟多条不会互相取消。
     * itemId 超过段宽时取模，仍由 Intent data URI 保证 PendingIntent 唯一（extras 不参与匹配）。
     */
    fun requestCode(kind: String, itemId: Long): Int =
        kindBase(kind) + (itemId % REQUEST_ID_MOD).toInt()

    fun channelId(kind: String): String = when (kind) {
        KIND_MUST_DO -> CHANNEL_MUST_DO
        KIND_TODO -> CHANNEL_TODO
        else -> CHANNEL_DAILY
    }

    /** 契约要求 timeOfDay 只接受 "HH:mm"；脏值返回 null（该条跳过） */
    fun parseTimeOfDay(raw: String?): LocalTime? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalTime.parse(raw.trim(), TIME_OF_DAY_FORMAT) }.getOrNull()
    }

    /** 单次触发标识：同一 kind+item 的同一日期只补发一次通知 */
    fun occurrenceKey(kind: String, itemId: Long, date: LocalDate): String =
        kind + ":" + itemId + ":" + date

    fun itemKey(kind: String, itemId: Long): String = kind + ":" + itemId

    fun parseItemKey(key: String): Pair<String, Long>? {
        val parts = key.split(":")
        if (parts.size != 2) return null
        val itemId = parts[1].toLongOrNull() ?: return null
        return parts[0] to itemId
    }

    /** 闹钟 Intent 的 data 参与 PendingIntent 身份：kind+item 全唯一 */
    fun fireData(kind: String, itemId: Long): Uri =
        Uri.parse(URI_SCHEME + "://fire/" + kind + "/" + itemId)

    fun snoozeData(kind: String, itemId: Long): Uri =
        Uri.parse(URI_SCHEME + "://snooze/" + kind + "/" + itemId)

    fun fireIntent(
        context: Context,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
    ): Intent = Intent(context, ReminderReceiver::class.java)
        .setAction(ACTION_FIRE)
        .setData(fireData(kind, itemId))
        .putExtra(EXTRA_KIND, kind)
        .putExtra(EXTRA_ITEM_ID, itemId)
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_TEXT, text)
        .putExtra(EXTRA_OCCURRENCE_KEY, occurrenceKey)

    /** 稍后 10 分钟：走独立 data（与日常闹钟互不顶替），触发后仍由 ReminderReceiver 发通知 */
    fun snoozeIntent(
        context: Context,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
    ): Intent = Intent(context, ReminderReceiver::class.java)
        .setAction(ACTION_FIRE)
        .setData(snoozeData(kind, itemId))
        .putExtra(EXTRA_KIND, kind)
        .putExtra(EXTRA_ITEM_ID, itemId)
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_TEXT, text)
        .putExtra(EXTRA_OCCURRENCE_KEY, occurrenceKey)

    fun alarmPendingIntent(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 取消旧闹钟用：action/data/requestCode 与排程时完全一致 */
    fun cancelTarget(context: Context, kind: String, itemId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(kind, itemId),
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_FIRE)
                .setData(fireData(kind, itemId)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun toMillis(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
