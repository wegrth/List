package com.example.nbook.reminder

import android.content.Context
import android.util.Log

/** 尽力清后台：无障碍服务未启用或失败时直接回调完成，绝不影响后续锁屏 */
object BackgroundClearer {
    private const val TAG = "BackgroundClearer"

    fun clear(context: Context, onDone: () -> Unit) {
        val service = AutoClearAccessibilityService.instance
        if (service == null) {
            Log.d(TAG, "无障碍服务未启用，跳过清后台")
            onDone()
            return
        }
        try {
            // AutoClearAccessibilityService 的回调是 (cleared: Boolean) -> Unit，此处适配成 () -> Unit
            service.clearRecentsThenKillBackground { onDone() }
        } catch (t: Throwable) {
            Log.w(TAG, "清后台失败（忽略）", t)
            onDone()
        }
    }
}
