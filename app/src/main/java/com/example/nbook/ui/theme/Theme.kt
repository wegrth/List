package com.example.nbook.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 间距令牌：8pt 网格，仅 4/8/12/16/24/32。 */
object NBookSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** 圆角令牌：勾选框 6 / 卡片·输入框·按钮 12 / FAB·对话框 16。 */
object NBookRadius {
    val checkbox = 6.dp
    val md = 12.dp
    val lg = 16.dp
}

/** 尺寸令牌：触摸目标 >= 44dp，全站统一。 */
object NBookSize {
    val touch = 44.dp            // 图标按钮热区
    val touchLarge = 48.dp       // 输入框 / 发送按钮 / 大热区
    val listItem = 56.dp         // 列表项最小高度
    val topBar = 48.dp         // Teams 风格顶栏高度（不含状态栏安全区）
    val fab = 56.dp
    val icon = 24.dp             // 全站图标
    val iconSmall = 20.dp        // 列表内图标
    val iconLarge = 48.dp        // 空状态线性图标
    val checkbox = 22.dp         // 勾选框
    val checkIcon = 16.dp        // 勾选对勾
    val listBottomInset = 96.dp  // 列表底部留白（32 × 3），防 FAB / 输入栏遮挡
    // FAB 让位留白：FAB 下边距 120dp + FAB 56dp = 176dp，再留 8dp 间隙（契约 bug：最后一张卡被 FAB 遮住）
    val listFabClearance = 184.dp

    // ---- 底部导航（契约 §9.3.2，figwright 复刻参数）----
    val navBarHeight = 68.dp        // 药丸高
    val navBarRadius = 16.dp        // 药丸圆角
    val navItemPadding = 20.dp      // 药丸水平内边距
    val navItemWidth = 50.dp        // 单项宽（兼点击热区宽）
    val navItemGap = 26.dp          // 项间距
    val navPillWidth = 166.dp       // 两项总宽 = 20 + 50 + 26 + 50 + 20
    val navBadge = 50.dp            // 选中圆徽标直径
    val navGap = 5.dp               // 徽标与药丸之间的透明间隙
    val navIcon = 24.dp             // 选中图标
    val navIconSmall = 20.dp        // 未选中图标
    val navIconTopUnselected = 15.dp  // 未选中图标距药丸上边缘
    val navLabelTopSelected = 36.dp   // 选中标签顶端距药丸上边缘
    val navLabelTopUnselected = 39.dp // 未选中标签顶端距药丸上边缘
    val navBottomOffset = 6.dp      // 药丸底部距安全区（贴到底，仍在系统手势区之上）
    val navCanvasHeight = navBadge / 2 + navGap + navBarHeight // 98dp：含徽标上探与 5dp 间隙
    val navBadgeStretch = 14.dp     // 徽标滑动时拉伸成胶囊的峰值宽度（50 → 64）
    val tabBottomInset = 112.dp     // 顶层页内容底部留白（>= 112dp，防导航栏遮挡）
    val swipeActionWidth = 80.dp    // 待办左滑露出的删除操作区宽
    val checkCircle = 24.dp         // 任务卡圆形勾选（契约 §11.4）
    val chipHeight = 22.dp          // 分类 / 优先级 chip 高
    val sendCircle = 44.dp          // 添加任务页发送圆按钮
    val settingsRow = 56.dp         // 设置页信息行高
}

/** 描边令牌：常规 1dp，聚焦态 1.5dp。 */
object NBookBorder {
    val thin = 1.dp
    val strong = 1.5.dp
}

/** 阴影令牌：卡片不重阴影，仅 FAB 3dp。 */
object NBookElevation {
    val card = 0.dp
    val fab = 3.dp
}

/** 动效令牌（克制）：常规过渡 200ms，状态切换 150ms。 */
object NBookMotion {
    const val duration = 200
    const val quick = 150
    const val pressScale = 0.99f
    const val swipeThreshold = 0.4f
    const val sweepRevealSnap = 0.5f   // 左滑超过操作区一半即停到位
}

/** M3 ColorScheme 之外的正文层级与语义色令牌。 */
data class NBookTextTiers(
    val title: Color,
    val body: Color,
    val secondary: Color,
    val hint: Color,
    val disabled: Color,
    val divider: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
)

val LocalNBookTextTiers = staticCompositionLocalOf { LightNBookTextTiers }

/** 当前是否深色主题（底部导航等需要整块反色的组件使用）。 */
val LocalNBookDarkTheme = staticCompositionLocalOf { false }

/** 圆角只映射到 6/12/16 三档，避免同屏出现多套圆角。 */
private val NBookShapes = Shapes(
    extraSmall = RoundedCornerShape(NBookRadius.checkbox),
    small = RoundedCornerShape(NBookRadius.md),
    medium = RoundedCornerShape(NBookRadius.md),
    large = RoundedCornerShape(NBookRadius.lg),
    extraLarge = RoundedCornerShape(NBookRadius.lg),
)

/** 应用主题：深浅色由设置页深色模式三选一决定，默认跟随系统。 */
@Composable
fun NBookTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val textTiers = if (darkTheme) DarkNBookTextTiers else LightNBookTextTiers
    CompositionLocalProvider(
        LocalNBookTextTiers provides textTiers,
        LocalNBookDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) NBookDarkColorScheme else NBookLightColorScheme,
            typography = NBookTypography,
            shapes = NBookShapes,
            content = content,
        )
    }
}
