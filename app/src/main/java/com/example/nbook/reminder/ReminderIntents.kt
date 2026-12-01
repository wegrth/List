package com.example.nbook.reminder

/**
 * 提醒通知 → UI 的公开契约常量（契约 §24.3 / §24.4）。
 * UI（MainActivity 冷启动与 onNewIntent）只依赖本对象，不依赖提醒引擎内部实现。
 */
object ReminderIntents {
    /** 值为 true：该 Intent 由提醒通知/全屏提醒发起 */
    const val EXTRA_OPEN_REMINDER = "com.example.nbook.reminder.extra.OPEN_REMINDER"

    /** 提醒类别：reminder / must_do / todo */
    const val EXTRA_REMINDER_KIND = "com.example.nbook.reminder.extra.REMINDER_KIND"

    /** 对应条目 id：reminder 表 / must_do 表 / todos 表的主键 */
    const val EXTRA_REMINDER_ITEM_ID = "com.example.nbook.reminder.extra.REMINDER_ITEM_ID"

    const val KIND_REMINDER = "reminder"
    const val KIND_MUST_DO = "must_do"
    const val KIND_TODO = "todo"
}
