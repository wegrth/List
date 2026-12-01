package com.example.nbook.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 系统事件重排入口（契约 §24.2，Manifest 静态 receiver，不依赖 MainActivity.onStart）：
 * BOOT_COMPLETED / MY_PACKAGE_REPLACED / TIMEZONE_CHANGED / TIME_SET。
 * 重排内部会补发「已过期未提醒」条目各一次；goAsync 保证 onReceive 返回后重排仍能跑完。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val isRescheduleAction = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> true
            else -> false
        }
        if (!isRescheduleAction) return
        val pendingResult = goAsync()
        ReminderScheduler.rescheduleAsync(context) { pendingResult.finish() }
    }
}
