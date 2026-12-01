package com.example.nbook.reminder

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.nbook.MainActivity
import com.example.nbook.R

/**
 * 提醒通知（契约 §24.3）：
 * - 三类渠道 reminder_daily / reminder_mustdo / reminder_todo（HIGH，可分别关闭）；
 * - 全屏 Intent（CATEGORY_ALARM）拉起 MainActivity，带 kind + itemId；
 * - 锁屏默认 PRIVATE（不显示正文）；
 * - 动作「完成」「稍后 10 分钟」用广播 PendingIntent，不要求打开 App。
 */
object ReminderNotifier {
    private const val TAG = "ReminderNotifier"
    private const val GROUP_KEY = "nbook_reminders"
    private const val TIMEOUT_AFTER_MS = 30 * 60 * 1000L

    /** 渠道已存在也继续 create：保证名称/描述/锁屏可见性等配置随版本更新（契约 §24.3 不再早退） */
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            ReminderKeys.KIND_REMINDER to R.string.reminder_channel_daily,
            ReminderKeys.KIND_MUST_DO to R.string.reminder_channel_mustdo,
            ReminderKeys.KIND_TODO to R.string.reminder_channel_todo,
        )
        channels.forEach { (kind, nameRes) ->
            val channel = NotificationChannel(
                ReminderKeys.channelId(kind),
                context.getString(nameRes),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.reminder_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notificationId(kind: String, itemId: Long): Int = ReminderKeys.requestCode(kind, itemId)

    /** 发通知；无通知权限时不静默继续（返回 false，由调度器/UI 上报状态） */
    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
        fullScreen: Boolean = true,
    ): Boolean {
        if (!ReminderPermissions.hasNotificationPermission(context)) {
            Log.w(TAG, "无通知权限，提醒未展示 kind=" + kind + " itemId=" + itemId)
            return false
        }
        return runCatching {
            ensureChannels(context)
            val notification = build(context, kind, itemId, title, text, occurrenceKey, fullScreen)
            NotificationManagerCompat.from(context).notify(notificationId(kind, itemId), notification)
            true
        }.onFailure { Log.w(TAG, "通知发送失败 kind=" + kind + " itemId=" + itemId, it) }
            .getOrDefault(false)
    }

    fun cancel(context: Context, kind: String, itemId: Long) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId(kind, itemId)) }
    }

    fun build(
        context: Context,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
        fullScreen: Boolean,
    ): Notification {
        val resolvedTitle = title.ifBlank { defaultTitle(context, kind) }
        val resolvedText = text.ifBlank { resolvedTitle }
        val builder = NotificationCompat.Builder(context, ReminderKeys.channelId(kind))
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(resolvedTitle)
            .setContentText(resolvedText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(resolvedText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_AFTER_MS)
            .setContentIntent(activityPendingIntent(context, kind, itemId, ReminderKeys.OFFSET_CONTENT))
            .addAction(
                0,
                context.getString(R.string.reminder_action_done),
                actionPendingIntent(
                    context,
                    ReminderKeys.ACTION_DONE,
                    ReminderKeys.OFFSET_DONE,
                    kind,
                    itemId,
                    title,
                    text,
                    occurrenceKey,
                ),
            )
            .addAction(
                0,
                context.getString(R.string.reminder_action_snooze),
                actionPendingIntent(
                    context,
                    ReminderKeys.ACTION_SNOOZE,
                    ReminderKeys.OFFSET_SNOOZE,
                    kind,
                    itemId,
                    title,
                    text,
                    occurrenceKey,
                ),
            )
        if (fullScreen) {
            builder.setFullScreenIntent(
                activityPendingIntent(context, kind, itemId, ReminderKeys.OFFSET_FULL_SCREEN),
                true,
            )
        }
        return builder.build()
    }

    private fun defaultTitle(context: Context, kind: String): String = when (kind) {
        ReminderKeys.KIND_MUST_DO -> context.getString(R.string.reminder_notif_mustdo_title)
        ReminderKeys.KIND_TODO -> context.getString(R.string.reminder_notif_todo_title)
        else -> context.getString(R.string.reminder_notif_default_title)
    }

    private fun openAppIntent(context: Context, kind: String, itemId: Long): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
            .putExtra(ReminderIntents.EXTRA_OPEN_REMINDER, true)
            .putExtra(ReminderIntents.EXTRA_REMINDER_KIND, kind)
            .putExtra(ReminderIntents.EXTRA_REMINDER_ITEM_ID, itemId)

    private fun activityPendingIntent(
        context: Context,
        kind: String,
        itemId: Long,
        offset: Int,
    ): PendingIntent = PendingIntent.getActivity(
        context,
        ReminderKeys.requestCode(kind, itemId) + offset,
        openAppIntent(context, kind, itemId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionPendingIntent(
        context: Context,
        action: String,
        offset: Int,
        kind: String,
        itemId: Long,
        title: String,
        text: String,
        occurrenceKey: String,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        ReminderKeys.requestCode(kind, itemId) + offset,
        Intent(context, ReminderActionReceiver::class.java)
            .setAction(action)
            .putExtra(ReminderKeys.EXTRA_KIND, kind)
            .putExtra(ReminderKeys.EXTRA_ITEM_ID, itemId)
            .putExtra(ReminderKeys.EXTRA_TITLE, title)
            .putExtra(ReminderKeys.EXTRA_TEXT, text)
            .putExtra(ReminderKeys.EXTRA_OCCURRENCE_KEY, occurrenceKey),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
