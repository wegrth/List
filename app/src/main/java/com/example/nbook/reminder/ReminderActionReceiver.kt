package com.example.nbook.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.nbook.NBookApplication
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 通知动作（契约 §24.3，PendingIntent 广播，不要求打开 App）：
 * - 完成：关闭通知；todo 顺手标记完成（周期任务记当天完成记录）；随后重排。
 * - 稍后 10 分钟：关闭通知，排一个 +10 分钟的补充闹钟再次提醒。
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(ReminderKeys.EXTRA_KIND) ?: return
        val itemId = intent.getLongExtra(ReminderKeys.EXTRA_ITEM_ID, 0L)
        val title = intent.getStringExtra(ReminderKeys.EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(ReminderKeys.EXTRA_TEXT).orEmpty()
        val occurrenceKey = intent.getStringExtra(ReminderKeys.EXTRA_OCCURRENCE_KEY).orEmpty()

        when (intent.action) {
            ReminderKeys.ACTION_DONE -> {
                ReminderNotifier.cancel(context, kind, itemId)
                if (kind == ReminderIntents.KIND_TODO) {
                    markTodoDone(context, itemId)
                }
                ReminderScheduler.scheduleAllNow(context)
            }
            ReminderKeys.ACTION_SNOOZE -> {
                ReminderNotifier.cancel(context, kind, itemId)
                ReminderScheduler.snooze(context, kind, itemId, title, text, occurrenceKey)
            }
        }
    }

    /** todo 的「完成」：普通任务置 isDone，周期任务记当天完成记录（与 UI 勾选语义一致） */
    private fun markTodoDone(context: Context, itemId: Long) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val application = context.applicationContext as? NBookApplication
                val repository = application?.container?.todoRepository
                val todo = repository?.load(itemId)
                if (todo != null && repository != null) {
                    val periodic = todo.durationStart.isNotEmpty() && todo.durationEnd.isNotEmpty()
                    if (periodic) {
                        repository.markDayDone(itemId, LocalDate.now().toString())
                    } else {
                        repository.setDone(itemId, true)
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "标记待办完成失败 itemId=" + itemId, t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReminderAction"
    }
}
