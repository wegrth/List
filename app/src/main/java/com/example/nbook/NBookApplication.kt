package com.example.nbook

import android.app.Application
import com.example.nbook.data.AppContainer
import com.example.nbook.reminder.ReminderScheduler

/** 应用入口：仅初始化依赖容器与提醒调度，不做耗时/阻塞操作 */
class NBookApplication : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 启动时统一重排提醒；scheduleAll 内部在 IO 线程读库，不阻塞主线程
        ReminderScheduler.scheduleAll(this)
    }
}
