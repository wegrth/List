package com.example.nbook.reminder

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.nbook.MainActivity

/** 提醒通知：通知渠道 reminder（IMPORTANCE_HIGH，锁屏可见） */
object ReminderNotifier {
    private const val DEFAULT_TITLE = "提醒"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(ReminderKeys.CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            ReminderKeys.CHANNEL_ID,
            "提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "到点提醒，可锁定屏幕并尽力清理后台"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun notificationId(kind: String, itemId: Long): Int = ReminderKeys.requestCode(kind, itemId)

    /**
     * 构建提醒通知：设备管理员未激活时附带 fullScreenIntent 全屏通知，
     * 已激活则由服务调用 DevicePolicyManager.lockNow() 锁屏。
     */
    fun build(context: Context, kind: String, itemId: Long, title: String, text: String): Notification {
        ensureChannel(context)
        val contentIntent = contentIntent(context, itemId)
        val builder = NotificationCompat.Builder(context, ReminderKeys.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title.ifBlank { DEFAULT_TITLE })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.ifBlank { title.ifBlank { DEFAULT_TITLE } }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
        // 全屏通知仅用于「提醒/必做星」未激活设备管理员时的锁屏兜底；
        // 待办提醒到点只发高优先级通知（不锁屏）
        if (kind != ReminderKeys.KIND_TODO && !ReminderPermissions.isDeviceAdminActive(context)) {
            builder.setFullScreenIntent(fullScreenIntent(context, itemId), true)
        }
        return builder.build()
    }

    /** 通知权限在 API 33+ 可能被拒：此时 notify 静默失败，不抛出（流程继续走锁屏） */
    @SuppressLint("MissingPermission")
    fun show(context: Context, notification: Notification, id: Int) {
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    private fun contentIntent(context: Context, itemId: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            ReminderKeys.requestCode(ReminderKeys.KIND_REMINDER, itemId),
            openAppIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun fullScreenIntent(context: Context, itemId: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            ReminderKeys.requestCode(ReminderKeys.KIND_REMINDER, itemId) + FULL_SCREEN_REQUEST_OFFSET,
            openAppIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun openAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(ReminderKeys.EXTRA_OPEN_REMINDER, true)

    private const val FULL_SCREEN_REQUEST_OFFSET = 1
}
