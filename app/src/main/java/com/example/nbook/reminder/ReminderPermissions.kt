package com.example.nbook.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 提醒三项系统授权状态查询 + 系统设置跳转（契约 §24.1 / §24.4）：
 * 1) 通知权限（API 33+ 运行时）；2) 精确闹钟；3) 全屏通知（API 34+）。
 * UI 只读这里的状态，不再静默降级。
 */
object ReminderPermissions {
    /** 通知/全屏通知打开应用时携带的 extra（值 true），UI 消费 ReminderIntents.EXTRA_* */
    const val EXTRA_OPEN_REMINDER = ReminderIntents.EXTRA_OPEN_REMINDER

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!runtimeGranted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    /** 全屏通知是否被系统允许（API 34+ 需用户授权；低版本恒 true） */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    /** 「去开启」通知 */
    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** 「去开启」精确闹钟；API 30 及以下无此权限，返回 null */
    fun exactAlarmSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:" + context.packageName))
        } else {
            null
        }

    /** 「去开启」全屏通知；API 33 及以下无独立授权页，返回 null */
    fun fullScreenIntentSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                .setData(Uri.parse("package:" + context.packageName))
        } else {
            null
        }

    // ===== 兼容层（契约 §24.1 已删除设备管理员锁屏 / 无障碍清后台能力）=====
    // 以下 4 个方法仅为 R1 阶段 SettingsScreen 仍引用而保留，均返回“无能力”，
    // R2（ui-compose 设置页删除两行）完成后由 reminder-engine 一并删除。

    @Deprecated("设备管理员锁屏已删除（契约 §24.1）")
    fun isDeviceAdminActive(context: Context): Boolean = false

    @Deprecated("无障碍清后台已删除（契约 §24.1）")
    fun isAccessibilityEnabled(context: Context): Boolean = false

    @Deprecated("设备管理员锁屏已删除（契约 §24.1）")
    fun deviceAdminActivationIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:" + context.packageName))

    @Deprecated("无障碍清后台已删除（契约 §24.1）")
    fun accessibilitySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
