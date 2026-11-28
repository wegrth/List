package com.example.nbook.reminder

import android.app.Notification
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 提醒前台服务（specialUse）：
 *  - 提醒 / 必做星：发高优先级通知 → 先尽力清后台 → 再锁屏；
 *  - 待办提醒：仅发高优先级通知，不锁屏、不清后台。
 * 两者最后都重排闹钟；流程失败（无障碍未开、清后台失败、锁屏失败）都不阻断后续步骤。
 */
class ReminderForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        runCatching { ReminderNotifier.ensureChannel(this) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val kind = intent?.getStringExtra(ReminderKeys.EXTRA_KIND) ?: ReminderKeys.KIND_REMINDER
        val itemId = intent?.getLongExtra(ReminderKeys.EXTRA_ITEM_ID, 0L) ?: 0L
        val title = intent?.getStringExtra(ReminderKeys.EXTRA_TITLE).orEmpty().ifBlank { DEFAULT_TITLE }
        val text = intent?.getStringExtra(ReminderKeys.EXTRA_TEXT).orEmpty()
        val notification = runCatching {
            ReminderNotifier.build(this, kind, itemId, title, text)
        }.getOrNull()
        val notificationId = ReminderNotifier.notificationId(kind, itemId)

        val foregroundStarted = if (notification != null) startForegroundSafely(notification, notificationId) else false
        if (!foregroundStarted && notification != null) {
            ReminderNotifier.show(this, notification, notificationId)
        }

        scope.launch { handleAlarm(startId, kind) }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: Notification, notificationId: Int): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(notificationId, notification)
            }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground 失败，降级为普通通知", t)
            false
        }

    private suspend fun handleAlarm(startId: Int, kind: String) {
        try {
            // 待办提醒到点只发通知：不锁屏、不清后台（锁屏/清后台只属于提醒/必做星板块）
            if (kind != ReminderKeys.KIND_TODO) {
                // 先尽力清后台（无障碍未开启时立即返回，不阻塞）
                withTimeoutOrNull(CLEAR_TIMEOUT_MS) {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        BackgroundClearer.clear(this@ReminderForegroundService) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                }
                lockScreenIfAdminActive()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "提醒处理异常（忽略，不影响锁屏）", t)
        } finally {
            // 触发后立即为该项（及全部项）排下一次
            ReminderScheduler.scheduleAll(this@ReminderForegroundService)
            runCatching {
                // DETACH：保留通知供用户解锁后查看，同时结束前台状态
                ServiceCompat.stopForeground(this@ReminderForegroundService, ServiceCompat.STOP_FOREGROUND_DETACH)
            }
            stopSelf(startId)
        }
    }

    /** 设备管理员已激活 → lockNow() 锁屏；未激活不锁屏（通知已带 fullScreenIntent 全屏提醒） */
    private fun lockScreenIfAdminActive() {
        if (!ReminderPermissions.isDeviceAdminActive(this)) return
        val policyManager = getSystemService(DevicePolicyManager::class.java) ?: return
        runCatching { policyManager.lockNow() }
            .onFailure { Log.w(TAG, "锁屏失败", it) }
    }

    private companion object {
        const val TAG = "ReminderForeground"
        const val DEFAULT_TITLE = "提醒"

        /** 清后台总超时（无障碍内部自身 1.2s 超时，外面再兜一层） */
        const val CLEAR_TIMEOUT_MS = 2_500L
    }
}
