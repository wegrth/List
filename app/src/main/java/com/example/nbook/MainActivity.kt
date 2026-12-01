package com.example.nbook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.nbook.data.rollover.RolloverOutcome
import com.example.nbook.reminder.ReminderScheduler
import com.example.nbook.ui.navigation.NBookApp
import com.example.nbook.ui.navigation.ReminderNavTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 应用入口 Activity：edge-to-edge + NBookApp。
 * 跨天处理触发（契约 5.3）：App 启动 + 设备日期变更广播；每次触发后刷新页面数据。
 */
class MainActivity : ComponentActivity() {

    private val container get() = (application as NBookApplication).container

    /** 每次跨天处理完成后自增，驱动页面重新订阅今日数据。 */
    private val refreshTick = MutableStateFlow(0)

    /** 通知点击 / 全屏提醒带来的定位目标（契约 §24.3 / §24.4）：冷启动与 onNewIntent 都会更新。 */
    private val reminderTarget = MutableStateFlow<ReminderNavTarget?>(null)

    private val dateChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_DATE_CHANGED) return
            applyCarryOverAndRefresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 启动即执行一次跨天处理（幂等）
        applyCarryOverAndRefresh()

        // 调试直达 tab（仅 debug 构建生效；release 忽略该 extra）
        val startTab = debugStartTab(intent)

        // 通知/全屏提醒冷启动：先解析定位目标，首帧即完成导航；消费后清空 extras，避免旋转重建重复导航
        reminderTarget.value = ReminderNavTarget.parse(intent)
        if (reminderTarget.value != null) intent.replaceExtras(Bundle())
        setContent {
            val tick by refreshTick.collectAsStateWithLifecycle()
            val target by reminderTarget.collectAsStateWithLifecycle()
            NBookApp(
                refreshTick = tick,
                startTab = startTab,
                reminderTarget = target,
                onReminderHandled = { reminderTarget.value = null },
            )
        }
    }

    /**
     * App 已在栈上时点通知 / 全屏提醒：解析新 Intent 并交给 NBookApp 定位（契约 §24.4，不可只在 onCreate 读）。
     * 同一待办连点两次也能重新定位（ReminderNavTarget.stamp 保证 LaunchedEffect key 变化）。
     * 另外保留调试直达 tab：换 startTab extra 后重建即可。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ReminderNavTarget.parse(intent)?.let { target ->
            reminderTarget.value = target
            // 消费后清空 extras，避免之后重建再次触发导航
            intent.replaceExtras(Bundle())
            setIntent(intent)
        }
        if (debugStartTab(intent) != null) recreate()
    }

    /**
     * 读取 adb 调试参数 startTab（groups / mustdo / settings）。
     * 仅当应用为 debuggable 时生效，release 恒返回 null。
     */
    private fun debugStartTab(intent: Intent?): String? {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return if (debuggable) intent?.getStringExtra(EXTRA_START_TAB) else null
    }

    override fun onStart() {
        super.onStart()
        // 设备日期变更时重新评估跨天策略
        ContextCompat.registerReceiver(
            this,
            dateChangedReceiver,
            IntentFilter(Intent.ACTION_DATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStop() {
        unregisterReceiver(dateChangedReceiver)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // 兜底：部分 ROM 跨午夜不发 ACTION_DATE_CHANGED，回到前台时再幂等检查一次（已处理会 SKIPPED）
        applyCarryOverAndRefresh()
    }

    private fun applyCarryOverAndRefresh() {
        lifecycleScope.launch {
            val result = runCatching { container.carryOverEngine.applyIfNeeded() }.getOrNull()
            // 跨天改动任务日期后，必须按新日期重排提醒，避免旧闹钟残留/错发
            if (result != null && result.outcome != RolloverOutcome.SKIPPED) {
                runCatching { ReminderScheduler.scheduleAll(this@MainActivity) }
            }
            refreshTick.update { it + 1 }
        }
    }

    private companion object {
        /** intent extra：调试直达 tab（groups / mustdo / settings） */
        const val EXTRA_START_TAB = "startTab"
    }
}
