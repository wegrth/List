package com.example.nbook.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.nbook.NBookApplication
import com.example.nbook.data.model.DarkModeOption
import com.example.nbook.data.util.Dates
import com.example.nbook.data.repository.ModuleKeys
import com.example.nbook.ui.components.NBookBottomBar
import com.example.nbook.ui.components.NBookTab
import com.example.nbook.ui.screens.AddTaskScreen
import com.example.nbook.ui.screens.AutoScreen
import com.example.nbook.ui.screens.CalendarScreen
import com.example.nbook.ui.screens.GroupDetailScreen
import com.example.nbook.ui.screens.GroupListScreen
import com.example.nbook.ui.screens.MustDoScreen
import com.example.nbook.ui.screens.SettingsScreen
import com.example.nbook.ui.screens.TaskDetailScreen
import com.example.nbook.ui.theme.NBookTheme
import com.example.nbook.ui.viewmodel.SettingsViewModel

/** 导航路由（契约 §5.2 / §10.5）。 */
object Routes {
    const val GROUPS = "groups"
    const val MUST_DO = "mustdo"
    const val AUTO = "auto"
    const val SETTINGS = "settings"
    const val GROUP_DETAIL = "group/{groupId}?date={dateKey}"
    const val CALENDAR = "calendar"
    const val TASK_DETAIL = "task/{todoId}"

    /** 清单详情：dateKey 缺省 = 今天（契约 §15.4）。 */
    fun groupDetail(groupId: Long, dateKey: String = ""): String =
        if (dateKey.isEmpty()) "group/$groupId" else "group/$groupId?date=$dateKey"

    fun taskDetail(todoId: Long): String = "task/$todoId"
}

/**
 * 转场：以 fade 为主，位移幅度调小，避免新页面首帧组合与底栏徽标 spring 抢同一帧。
 * tab 切换位移降到 1/48 屏宽、时长 160ms；详情页只保留 1/20 屏宽轻位移。
 */
private const val DETAIL_TRANSITION_MS = 160
private const val TAB_FADE_IN_MS = 160
private const val TAB_FADE_OUT_MS = 140
private const val TAB_SLIDE_DIVISOR = 48       // 进入位移 ≈ 屏宽 1/48
private const val TAB_EXIT_SLIDE_DIVISOR = 64  // 退出为反向轻微位移
private const val DETAIL_SLIDE_DIVISOR = 20    // 详情页轻位移 ≈ 屏宽 1/20

/** 顶层 tab 路由顺序（决定左右切换方向）。 */
private val TAB_ROUTE_ORDER = listOf(
    Routes.GROUPS,
    Routes.MUST_DO,
    Routes.AUTO,
    Routes.SETTINGS,
)

private fun tabIndexOf(route: String?): Int = TAB_ROUTE_ORDER.indexOf(route)

/** 路由 → tab（根级底栏据此决定选中项与是否显示）。 */
private val TAB_BY_ROUTE: Map<String, NBookTab> = mapOf(
    Routes.GROUPS to NBookTab.GROUPS,
    Routes.MUST_DO to NBookTab.MUST_DO,
    Routes.AUTO to NBookTab.AUTO,
    Routes.SETTINGS to NBookTab.SETTINGS,
)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    tabIndexOf(initialState.destination.route) >= 0 && tabIndexOf(targetState.destination.route) >= 0

/** +1 = 向右（索引增大），-1 = 向左。 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDirection(): Int {
    val from = tabIndexOf(initialState.destination.route)
    val to = tabIndexOf(targetState.destination.route)
    return if (to >= from) 1 else -1
}

private val NBookTab.route: String
    get() = when (this) {
        NBookTab.GROUPS -> Routes.GROUPS
        NBookTab.MUST_DO -> Routes.MUST_DO
        NBookTab.AUTO -> Routes.AUTO
        NBookTab.SETTINGS -> Routes.SETTINGS
    }

/**
 * 应用根 Composable：先按设置决定深浅色，再挂 NavHost。
 * 底栏 tab 由 ModuleRepository 的模块开关实时裁剪（清单/设置常在，必做星按开关；提醒页已移除，契约 §12.3）。
 * 动效（契约 §10.5）：全部路由 tween 240ms；顶层 tab 间 fade + 1/12 屏宽水平位移（按索引方向，
 * FastOutSlowInEasing）；详情页整屏右滑入、返回反向。
 */
@Composable
fun NBookApp(
    refreshTick: Int = 0,
    startTab: String? = null,
    /** 通知点击 / 全屏提醒带来的定位目标（契约 §24.4）：由 MainActivity 解析后传入。 */
    reminderTarget: ReminderNavTarget? = null,
    onReminderHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as NBookApplication).container
    }
    val settingsViewModel: SettingsViewModel = viewModel()
    val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val modules by container.moduleRepository.observeAll().collectAsState(initial = emptyMap())

    // 自动页面开关（契约 §22）：直接订阅仓储 flow 的真实值。
    // 不用 SettingsUiState.autoEnabled 是因为它首帧是默认 false，会让直达 auto 的调试入口误判为「已关闭」。
    var autoEnabled by remember { mutableStateOf(false) }
    var autoSettingLoaded by remember { mutableStateOf(false) }

    // 底栏 tab：清单 / 必做星（模块开） / 自动（设置开） / 设置
    val tabs = remember(modules, autoEnabled) {
        buildList {
            add(NBookTab.GROUPS)
            if (modules[ModuleKeys.MUST_DO] == true) add(NBookTab.MUST_DO)
            if (autoEnabled) add(NBookTab.AUTO)
            add(NBookTab.SETTINGS)
        }
    }

    val darkTheme = when (settings.darkMode) {
        DarkModeOption.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        DarkModeOption.LIGHT -> false
        DarkModeOption.DARK -> true
    }

    // 调试入口（仅 debug 构建由 MainActivity 传入，release 恒为 null）：
    // adb shell am start -n com.example.nbook/.MainActivity --es startTab mustdo|settings|groups
    val startRoute = remember(startTab) {
        when (startTab?.lowercase()) {
            "mustdo" -> Routes.MUST_DO
            "auto" -> Routes.AUTO
            "settings" -> Routes.SETTINGS
            else -> Routes.GROUPS
        }
    }

    // 通知权限（契约 §24.4）：API 33+ 冷启动主动请求一次，未授权时不得静默失败
    var notificationAsked by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* 授权结果由设置页 ON_RESUME 重新读取并显示，无需在此处理 */ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        if (notificationAsked) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationAsked = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    NBookTheme(darkTheme = darkTheme) {
        val navController = rememberNavController()
        val onTabSelected: (NBookTab) -> Unit = { tab -> navController.switchTab(tab) }
        // 底栏在根级唯一渲染：跨 tab 切换时同一个徽标 Animatable 连续滑动（页面内不再各自渲染）；
        // 列表页多选态通过回调临时隐藏底栏。
        var bottomBarHidden by remember { mutableStateOf(false) }
        // 添加任务浮层 host 状态：直接覆盖在当前页面上渲染，不新建路由（契约 §14.2）
        var addTaskState by remember { mutableStateOf<AddTaskSheetState?>(null) }
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startRoute,
            enterTransition = {
                if (isTabSwitch()) {
                    // 顶层 tab：淡入为主 + 1/48 屏宽轻位移（避免与新页面首帧组合抢帧）
                    fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) +
                        slideInHorizontally(
                            animationSpec = tween(
                                durationMillis = TAB_FADE_IN_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        ) { width -> tabDirection() * width / TAB_SLIDE_DIVISOR }
                } else {
                    // 详情页：淡入 + 1/20 屏宽轻位移
                    fadeIn(animationSpec = tween(DETAIL_TRANSITION_MS)) +
                        slideInHorizontally(
                            animationSpec = tween(
                                durationMillis = DETAIL_TRANSITION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        ) { width -> width / DETAIL_SLIDE_DIVISOR }
                }
            },
            exitTransition = {
                if (isTabSwitch()) {
                    // 退出：淡出 + 反向轻位移
                    fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)) +
                        slideOutHorizontally(
                            animationSpec = tween(
                                durationMillis = TAB_FADE_OUT_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        ) { width -> -tabDirection() * width / TAB_EXIT_SLIDE_DIVISOR }
                } else {
                    fadeOut(animationSpec = tween(DETAIL_TRANSITION_MS)) +
                        slideOutHorizontally(
                            animationSpec = tween(
                                durationMillis = DETAIL_TRANSITION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        ) { width -> -width / DETAIL_SLIDE_DIVISOR }
                }
            },
            popEnterTransition = {
                // 返回：上一页淡入 + 左侧轻位移
                fadeIn(animationSpec = tween(DETAIL_TRANSITION_MS)) +
                    slideInHorizontally(
                        animationSpec = tween(
                            durationMillis = DETAIL_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    ) { width -> -width / DETAIL_SLIDE_DIVISOR }
            },
            popExitTransition = {
                // 返回：当前页淡出 + 右侧轻位移
                fadeOut(animationSpec = tween(DETAIL_TRANSITION_MS)) +
                    slideOutHorizontally(
                        animationSpec = tween(
                            durationMillis = DETAIL_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    ) { width -> width / DETAIL_SLIDE_DIVISOR }
            },
        ) {
            composable(route = Routes.GROUPS) {
                GroupListScreen(
                    refreshTick = refreshTick,
                    onSelectionModeChange = { hidden -> bottomBarHidden = hidden },
                    onOpenGroup = { groupId, dateKey ->
                        navController.navigate(Routes.groupDetail(groupId, dateKey))
                    },
                    onOpenCalendar = { navController.navigate(Routes.CALENDAR) },
                    onOpenTask = { todoId -> navController.navigate(Routes.taskDetail(todoId)) },
                    onAddTask = { groupId, dateKey ->
                        addTaskState = AddTaskSheetState(groupId, dateKey)
                    },
                )
            }
            composable(route = Routes.MUST_DO) {
                MustDoScreen(
                    tabs = tabs,
                    onTabSelected = onTabSelected,
                    // 跨天 / 回到前台后重取今天
                    refreshTick = refreshTick,
                    // 月历格子 → 当天任务列表 → 任务详情（契约 §18 配合）
                    onOpenTask = { todoId ->
                        navController.navigate(Routes.taskDetail(todoId))
                    },
                )
            }
            composable(
                route = Routes.GROUP_DETAIL,
                arguments = listOf(
                    navArgument("groupId") { type = NavType.LongType },
                    navArgument("dateKey") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                // 详情页不显示底部导航；日期取路由 query，缺省今天（契约 §15.4）
                val groupId = entry.arguments?.getLong("groupId") ?: -1L
                val detailDateKey = entry.arguments?.getString("dateKey").orEmpty()
                    .ifBlank { Dates.key() }
                GroupDetailScreen(
                    refreshTick = refreshTick,
                    onBack = { navController.popBackStack() },
                    onOpenTask = { todoId -> navController.navigate(Routes.taskDetail(todoId)) },
                    onExpandAddTask = {
                        // 预选当前清单 + 当前所选日期（契约 §15.3）
                        addTaskState = AddTaskSheetState(groupId, detailDateKey)
                    },
                )
            }
            composable(route = Routes.CALENDAR) {
                CalendarScreen(
                    refreshTick = refreshTick,
                    onBack = { navController.popBackStack() },
                    onOpenTask = { todoId -> navController.navigate(Routes.taskDetail(todoId)) },
                    onAddTask = { dateKey ->
                        addTaskState = AddTaskSheetState(-1L, dateKey.ifBlank { Dates.key() })
                    },
                )
            }
            composable(
                route = Routes.TASK_DETAIL,
                arguments = listOf(navArgument("todoId") { type = NavType.LongType }),
            ) { entry ->
                val todoId = entry.arguments?.getLong("todoId") ?: 0L
                TaskDetailScreen(
                    todoId = todoId,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(route = Routes.AUTO) {
                // 「自动」页（契约 §22）：录音 → 实时字幕 → AI 草稿 → 手动导入
                AutoScreen(
                    onOpenSettings = { navController.switchTab(NBookTab.SETTINGS) },
                )
            }
            composable(route = Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                )
            }
        }

        // 提醒点击 / 全屏提醒定位（契约 §24.4）：冷启动与 onNewIntent 都经 MainActivity 解析后落在这里。
        // 等 NavHost 完成首帧 attach 再导航，避免冷启动时图尚未挂上。
        LaunchedEffect(reminderTarget?.stamp) {
            val target = reminderTarget ?: return@LaunchedEffect
            withFrameNanos { }
            when {
                target.isMustDo -> navController.switchTab(NBookTab.MUST_DO)
                target.isTodo -> {
                    // 先回到「清单」今天，再进该待办详情（契约 §24.4：打开当天清单并进入待办详情）
                    if (navController.currentDestination?.route != Routes.GROUPS) {
                        navController.switchTab(NBookTab.GROUPS)
                    }
                    navController.navigate(Routes.taskDetail(target.itemId))
                }
                // 日提醒（kind=reminder）没有对应待办详情：定位到当天清单即可
                else -> navController.switchTab(NBookTab.GROUPS)
            }
            onReminderHandled()
        }

        // 添加任务浮层：盖在当前页面上（背景仍是当前清单/日历），关闭只清状态（契约 §14.2）
        val addTask = addTaskState
        if (addTask != null) {
            AddTaskScreen(
                groupId = addTask.groupId,
                dateKey = addTask.dateKey,
                onClose = { addTaskState = null },
            )
        }

        // 自动页面开关：订阅真实值；只有「用户在自动页把开关从开→关」才退回设置页。
        // 首帧未加载（autoSettingLoaded=false）不跳转；开机即关闭时直达 auto 页停留在 AutoScreen 引导。
        LaunchedEffect(Unit) {
            container.settingsRepository.observeAutoEnabled().collect { enabled ->
                val previous = if (autoSettingLoaded) autoEnabled else enabled
                autoEnabled = enabled
                autoSettingLoaded = true
                if (previous && !enabled && navController.currentDestination?.route == Routes.AUTO) {
                    // 录音由 AutoScreen 退场 onDispose / VM 开关监听兜底停止
                    navController.switchTab(NBookTab.SETTINGS)
                }
            }
        }

        val currentTab = TAB_BY_ROUTE[currentRoute]
        // 底栏显隐走 AnimatedVisibility（slide + fade），避免多选态出现/消失时高度硬切
        val showBottomBar = currentTab != null && !bottomBarHidden
        AnimatedVisibility(
            visible = showBottomBar,
            enter = slideInVertically(initialOffsetY = { height -> height }) +
                fadeIn(animationSpec = tween(TAB_FADE_IN_MS)),
            exit = slideOutVertically(targetOffsetY = { height -> height }) +
                fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) {
            val tab = currentTab
            if (tab != null) {
                NBookBottomBar(
                    selected = tab,
                    tabs = tabs,
                    onSelect = onTabSelected,
                )
            }
        }
        }
    }
}

/** 添加任务浮层状态：groupId = -1 表示默认第一个分组；dateKey 为打开时上下文日期（契约 §14.1）。 */
private data class AddTaskSheetState(
    val groupId: Long,
    val dateKey: String,
)

/** 顶层 tab 切换：标准底部导航写法，保留/恢复各 tab 状态，避免重建页面与重复查库。 */
private fun NavHostController.switchTab(tab: NBookTab) {
    val route = tab.route
    // 点击当前 tab 不重播动画（路由不变 → selected 不变）
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(Routes.GROUPS) {
            saveState = true
            inclusive = false
        }
        launchSingleTop = true
        restoreState = true
    }
}
