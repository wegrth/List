package com.example.nbook.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 闹钟到点入口：发高优先级全屏提醒（不锁屏、不清后台），随后重排下一次（契约 §24） */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderKeys.ACTION_FIRE) return
        val kind = intent.getStringExtra(ReminderKeys.EXTRA_KIND) ?: ReminderIntents.KIND_REMINDER
        val itemId = intent.getLongExtra(ReminderKeys.EXTRA_ITEM_ID, 0L)
        val title = intent.getStringExtra(ReminderKeys.EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(ReminderKeys.EXTRA_TEXT).orEmpty()
        val occurrenceKey = intent.getStringExtra(ReminderKeys.EXTRA_OCCURRENCE_KEY).orEmpty()

        val shown = ReminderNotifier.show(
            context = context,
            kind = kind,
            itemId = itemId,
            title = title,
            text = text,
            occurrenceKey = occurrenceKey,
            fullScreen = true,
        )
        if (shown && occurrenceKey.isNotEmpty()) {
            ReminderScheduler.markNotified(context, kind, itemId, occurrenceKey)
        }

        // 触发后立即重排（goAsync 保证 onReceive 返回后仍能完成；不经过 300ms 去抖）
        val pendingResult = goAsync()
        ReminderScheduler.rescheduleAsync(context) { pendingResult.finish() }
    }
}
