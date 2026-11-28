package com.example.nbook.reminder

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 提醒相关系统权限/授权状态查询 + 跳转入口（契约 §10.4）。
 * 设备管理员、无障碍、精确闹钟、通知都需要用户手动授权，UI 只读取这里的状态。
 */
object ReminderPermissions {
    /** 设备管理员组件类名（与 AndroidManifest 中声明的 receiver 一致） */
    const val DEVICE_ADMIN_RECEIVER_CLASS = "com.example.nbook.reminder.NBookDeviceAdminReceiver"

    /** 清后台无障碍服务类名（与 AndroidManifest 中声明的 service 一致） */
    const val ACCESSIBILITY_SERVICE_CLASS = "com.example.nbook.reminder.AutoClearAccessibilityService"

    /** 通知点击 / 全屏通知打开应用的 extra（值 true）；MainActivity 可据此导航到提醒页（可选） */
    const val EXTRA_OPEN_REMINDER = "com.example.nbook.reminder.extra.OPEN_REMINDER"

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

    fun isDeviceAdminActive(context: Context): Boolean {
        val policyManager = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        return runCatching { policyManager.isAdminActive(deviceAdminComponent(context)) }.getOrDefault(false)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val accessibilityManager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        if (!accessibilityManager.isEnabled) return false
        val expected = accessibilityComponent(context)
        return accessibilityManager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                ComponentName(serviceInfo.packageName, serviceInfo.name) == expected
            }
    }

    /** 设备管理员 ComponentName（跳转激活页 / DevicePolicyManager 共用） */
    fun deviceAdminComponent(context: Context): ComponentName =
        ComponentName(context.packageName, DEVICE_ADMIN_RECEIVER_CLASS)

    /** 无障碍服务 ComponentName */
    fun accessibilityComponent(context: Context): ComponentName =
        ComponentName(context.packageName, ACCESSIBILITY_SERVICE_CLASS)

    /** 「去开启」设备管理员 */
    fun deviceAdminActivationIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "开启后，提醒到点可自动锁定屏幕（仅使用强制锁屏权限）",
            )

    /** 「去开启」精确闹钟；API 30 及以下无此权限，返回 null */
    fun exactAlarmSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:" + context.packageName))
        } else {
            null
        }

    /** 「去开启」无障碍（清后台能力）：打开系统无障碍设置页，用户在其中找到本应用服务 */
    fun accessibilitySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 「去开启」通知 */
    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
}
