package com.example.nbook.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

/** 闹钟触发入口：转交前台服务完成「发通知 → 尽力清后台 → 锁屏」 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderKeys.ACTION_FIRE) return
        val kind = intent.getStringExtra(ReminderKeys.EXTRA_KIND) ?: ReminderKeys.KIND_REMINDER
        val itemId = intent.getLongExtra(ReminderKeys.EXTRA_ITEM_ID, 0L)
        val title = intent.getStringExtra(ReminderKeys.EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(ReminderKeys.EXTRA_TEXT).orEmpty()

        val serviceIntent = Intent(context, ReminderForegroundService::class.java)
            .setAction(ReminderKeys.ACTION_FIRE)
            .putExtra(ReminderKeys.EXTRA_KIND, kind)
            .putExtra(ReminderKeys.EXTRA_ITEM_ID, itemId)
            .putExtra(ReminderKeys.EXTRA_TITLE, title)
            .putExtra(ReminderKeys.EXTRA_TEXT, text)

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (t: Throwable) {
            // Android 12+ 后台启动前台服务被拒时的兜底：直接发通知，避免提醒彻底丢失
            Log.w(TAG, "启动提醒前台服务失败，降级为普通通知", t)
            runCatching {
                ReminderNotifier.ensureChannel(context)
                ReminderNotifier.show(
                    context,
                    ReminderNotifier.build(context, kind, itemId, title, text),
                    ReminderNotifier.notificationId(kind, itemId),
                )
            }
        }
    }

    private companion object {
        const val TAG = "ReminderReceiver"
    }
}
