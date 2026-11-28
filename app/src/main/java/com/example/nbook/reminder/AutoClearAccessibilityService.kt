package com.example.nbook.reminder

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 尽力清理后台的辅助服务（用户手动开启，契约 §10.4）：
 * 1. performGlobalAction(GLOBAL_ACTION_RECENTS) 打开最近任务；
 * 2. 在 1.2s 内轮询根节点，找文本匹配「全部清除/清除全部/清理全部/清除所有」的节点并点击；
 * 3. 随后对当前可见的第三方包调用 ActivityManager.killBackgroundProcesses 再试一次；
 * 4. 失败/超时直接回调，不阻塞锁屏。
 */
class AutoClearAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 只在提醒触发时被主动调用，不监听事件
    }

    override fun onInterrupt() = Unit

    /** 主线程执行：打开最近任务 → 轮询点击「全部清除」→ 杀可见第三方包 → onDone(是否点到) */
    fun clearRecentsThenKillBackground(onDone: (Boolean) -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        handler.post {
            val opened = runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)
            if (!opened) {
                killVisibleThirdPartyApps()
                onDone(false)
                return@post
            }
            pollForClearAll(handler, SystemClock.uptimeMillis(), onDone)
        }
    }

    private fun pollForClearAll(handler: Handler, startedAt: Long, onDone: (Boolean) -> Unit) {
        if (SystemClock.uptimeMillis() - startedAt > CLEAR_TIMEOUT_MS) {
            Log.d(TAG, "清后台超时，放弃点击「全部清除」")
            killVisibleThirdPartyApps()
            onDone(false)
            return
        }
        val clicked = runCatching { clickClearAllButton() }.getOrDefault(false)
        if (clicked) {
            killVisibleThirdPartyApps()
            onDone(true)
            return
        }
        handler.postDelayed({ pollForClearAll(handler, startedAt, onDone) }, POLL_INTERVAL_MS)
    }

    /** 遍历当前窗口节点树，点击文本匹配「全部清除」类按钮（或其可点击祖先） */
    private fun clickClearAllButton(): Boolean {
        val root = rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (matchesClearAll(node) && performClick(node)) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (child.isVisibleToUser) queue.addLast(child)
            }
        }
        return false
    }

    private fun matchesClearAll(node: AccessibilityNodeInfo): Boolean {
        val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
        return labels.any { label -> CLEAR_ALL_TEXTS.any { keyword -> label.contains(keyword) } }
    }

    private fun performClick(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        var parent = node.parent
        var depth = 0
        while (parent != null && depth < MAX_PARENT_DEPTH) {
            if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            parent = parent.parent
            depth++
        }
        return false
    }

    /** 对可见第三方包调用 killBackgroundProcesses（尽力而为，失败忽略） */
    private fun killVisibleThirdPartyApps() {
        val activityManager = getSystemService(ActivityManager::class.java) ?: return
        val packages = linkedSetOf<String>()
        runCatching {
            windows.forEach { window ->
                window.root?.packageName?.toString()?.takeIf { it.isNotBlank() }?.let(packages::add)
            }
            rootInActiveWindow?.packageName?.toString()?.takeIf { it.isNotBlank() }?.let(packages::add)
        }
        runCatching {
            // 部分系统版本仍返回进程列表，补充可见/前台进程的包名
            activityManager.runningAppProcesses?.forEach { process ->
                if (process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) {
                    packages.addAll(process.pkgList ?: emptyArray())
                }
            }
        }
        packages.filter { isThirdPartyPackage(it) }.forEach { packageName ->
            runCatching { activityManager.killBackgroundProcesses(packageName) }
                .onFailure { Log.d(TAG, "killBackgroundProcesses 失败: " + packageName, it) }
        }
    }

    private fun isThirdPartyPackage(candidate: String): Boolean =
        candidate.isNotBlank() &&
            candidate != packageName &&
            candidate != "android" &&
            candidate != "com.android.systemui" &&
            !candidate.startsWith("com.android.settings")

    companion object {
        private const val TAG = "AutoClearAccessibility"
        private const val CLEAR_TIMEOUT_MS = 1_200L
        private const val POLL_INTERVAL_MS = 120L
        private const val MAX_NODES = 800
        private const val MAX_PARENT_DEPTH = 5

        private val CLEAR_ALL_TEXTS = listOf("全部清除", "清除全部", "清理全部", "清除所有")

        /** 已连接的无障碍服务实例；未开启为 null（BackgroundClearer 据此跳过） */
        @Volatile
        var instance: AutoClearAccessibilityService? = null
            private set
    }
}
