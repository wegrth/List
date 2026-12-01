package com.example.nbook.ui.navigation

import android.content.Intent

// 通知点击 / 全屏提醒拉起 App 后的定位目标（契约 §24.3 / §24.4）。
//
// reminder 模块在通知点击 Intent 里带「打开提醒」标记 + kind + itemId，键定义在
// ReminderIntents（EXTRA_OPEN_REMINDER / EXTRA_REMINDER_KIND / EXTRA_REMINDER_ITEM_ID）。
// 这里按 extras 后缀解析，兼容旧键 EXTRA_KIND/EXTRA_ITEM_ID 与契约 §24.3 的新键，
// 避免与 reminder 模块的常量命名变更耦合。
data class ReminderNavTarget(
    val kind: String?,
    val itemId: Long,
    // 每次点击唯一；作为 LaunchedEffect key，保证同一条通知连点两次也能再次定位。
    val stamp: Long,
) {
    val isMustDo: Boolean get() = kind == KIND_MUST_DO

    // 只有待办级提醒（kind=todo）能直接打开待办详情；日提醒/必做星只定位页面。
    val isTodo: Boolean get() = kind == KIND_TODO && itemId > 0L

    companion object {
        const val KIND_REMINDER = "reminder"
        const val KIND_MUST_DO = "must_do"
        const val KIND_TODO = "todo"

        // 只在提醒相关 extras 里找，避免把 startTab 等无关 extra 误读进来。
        private const val REMINDER_MARK = "reminder"

        // 解析通知/全屏 Intent；不是提醒 Intent（无相关 extras）返回 null。
        fun parse(intent: Intent?): ReminderNavTarget? {
            val extras = intent?.extras ?: return null
            if (extras.isEmpty) return null
            val keys = extras.keySet().filter { it.contains(REMINDER_MARK, ignoreCase = true) }
            if (keys.isEmpty()) return null
            val open = keys.any { it.endsWith("OPEN_REMINDER") }
            val kind = keys.firstOrNull { it.endsWith("KIND") }?.let { key ->
                extras.get(key) as? String
            }
            val itemId = keys.firstOrNull { it.endsWith("ITEM_ID") }?.let { key ->
                when (val value = extras.get(key)) {
                    is Long -> value
                    is Int -> value.toLong()
                    is String -> value.toLongOrNull() ?: 0L
                    else -> 0L
                }
            } ?: 0L
            if (!open && kind == null && itemId <= 0L) return null
            return ReminderNavTarget(kind = kind, itemId = itemId, stamp = System.nanoTime())
        }
    }
}
