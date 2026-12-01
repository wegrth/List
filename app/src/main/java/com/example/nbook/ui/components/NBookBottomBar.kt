package com.example.nbook.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.example.nbook.R
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.NBookNavBarDark
import com.example.nbook.ui.theme.NBookNavBarLight
import com.example.nbook.ui.theme.NBookNavSelectedDark
import com.example.nbook.ui.theme.NBookNavSelectedLight
import com.example.nbook.ui.theme.NBookNavUnselectedDark
import com.example.nbook.ui.theme.NBookNavUnselectedLight
import com.example.nbook.ui.theme.NBookSize
import kotlinx.coroutines.delay

/**
 * 底部导航 tab（契约 §10.5）：清单（始终）、提醒（模块开）、必做星（模块开）、设置（始终）。
 * 顺序固定 GROUPS → MUST_DO → SETTINGS。
 */
enum class NBookTab(val labelRes: Int, val icon: ImageVector) {
    GROUPS(R.string.nav_tab_groups, NBookIcons.ListTodo),
    MUST_DO(R.string.nav_tab_must_do, NBookIcons.CalendarCheck),
    AUTO(R.string.nav_tab_auto, NBookIcons.Mic),
    SETTINGS(R.string.nav_tab_settings, NBookIcons.Settings),
}

/**
 * 徽标滑动弹性：阻尼 1.0 = 临界阻尼，不过冲。
 * 原 0.78 会过冲，而拉伸量 4p(1-p) 在 p>1 被夹到 1，导致到位后「啪」一下圆回来。
 */
private const val BADGE_SPRING_DAMPING = 1.0f
private const val BADGE_SPRING_STIFFNESS = 420f

/** 徽标动画延后起跑：避开新页面首帧组合与转场，减少抢帧卡顿。 */
private const val BADGE_ANIM_DELAY_MS = 90L

/** 药丸宽度动画（模块开关 / 冷启动首帧模块数据未到时平滑过渡，避免硬切）。 */
private const val PILL_WIDTH_ANIM_MS = 200

/** 标签字重无法动画：粗/中两层 Text 同位置交叉淡入，避免文字跳动。 */
private const val LABEL_FADE_MS = 220
private const val ICON_TINT_MS = 220

/** 选中/未选中图标的视觉缩放（未选中 20dp 图标放进 24dp 层）。 */
private const val ICON_UNSELECTED_SCALE = 20f / 24f

/**
 * 悬浮药丸底部导航（figwright 复刻，契约 §9.3.2 / §10.5 / 第五轮动效 / §16.1 性能）：
 * 药丸高度 68 / 圆角 16 / 项宽 50 / 间距 26 / 水平内边距 20。
 *
 * §16.1：所有逐帧状态（徽标 Animatable、每项选中进度 Animatable）都收敛在本组件内部，
 * 只通过 [graphicsLayer] lambda（draw 阶段）与 Canvas draw 读取，不触发组合阶段重组，
 * 因此切页时不会带着整棵页面树每帧重组。
 */
@Composable
fun NBookBottomBar(
    selected: NBookTab,
    tabs: List<NBookTab>,
    onSelect: (NBookTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val dark = LocalNBookDarkTheme.current
    val barColor = if (dark) NBookNavBarDark else NBookNavBarLight
    val selectedColor = if (dark) NBookNavSelectedDark else NBookNavSelectedLight
    val unselectedColor = if (dark) NBookNavUnselectedDark else NBookNavUnselectedLight
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    // 药丸宽度 = 20*2 + 50*n + 26*(n-1)；用 animateDpAsState 平滑过渡，避免模块数据首帧未到时 166dp→242dp 硬切
    val targetPillWidth = NBookSize.navItemPadding * 2 +
        NBookSize.navItemWidth * tabs.size +
        NBookSize.navItemGap * (tabs.size - 1)
    val pillWidth by animateDpAsState(
        targetValue = targetPillWidth,
        animationSpec = tween(durationMillis = PILL_WIDTH_ANIM_MS),
        label = "navPillWidth",
    )

    val density = LocalDensity.current
    val targetCenterPx = with(density) { itemCenterX(selectedIndex).toPx() }
    // 徽标中心 x（相对药丸左边缘，px）：Animatable 仅被 Canvas draw 读取，属 draw 阶段状态
    val badgeX = remember { Animatable(targetCenterPx) }
    // 本轮滑动的起点/终点，用于把位移进度换算成 0→1→0 的拉伸量
    var fromX by remember { mutableStateOf(targetCenterPx) }
    var toX by remember { mutableStateOf(targetCenterPx) }
    var lastTabs by remember { mutableStateOf(tabs) }

    LaunchedEffect(targetCenterPx, tabs) {
        if (lastTabs != tabs) {
            // tab 数量变化（模块开关）：直接落位，不播放滑动
            lastTabs = tabs
            badgeX.snapTo(targetCenterPx)
            fromX = targetCenterPx
            toX = targetCenterPx
            return@LaunchedEffect
        }
        if (targetCenterPx == toX) return@LaunchedEffect
        // 延后起跑：让转场与新页面首帧组合先完成，避免同帧争抢
        delay(BADGE_ANIM_DELAY_MS)
        fromX = badgeX.value
        toX = targetCenterPx
        // 不指定固定时长：spring 可被下一次切换取消，从当前位置继续
        badgeX.animateTo(
            targetValue = targetCenterPx,
            animationSpec = spring(
                dampingRatio = BADGE_SPRING_DAMPING,
                stiffness = BADGE_SPRING_STIFFNESS,
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = NBookSize.navBottomOffset),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(NBookSize.navCanvasHeight),
        ) {
            val pillLeft = (maxWidth - pillWidth) / 2
            val badgeRadius = NBookSize.navBadge / 2
            val gap = NBookSize.navGap
            // 圆心落在药丸上边缘：药丸上边缘 = 徽标半径 + 间隙（画布顶部起算）
            val barTop = badgeRadius + gap
            // 药丸路径只在宽度/位置/圆角/密度变化时重建（之前每帧新建 Path 并做 PathOperation.Difference）
            val pillPath = remember(pillLeft, pillWidth, barTop, density) {
                Path().apply {
                    with(density) {
                        addRoundRect(
                            RoundRect(
                                left = pillLeft.toPx(),
                                top = barTop.toPx(),
                                right = (pillLeft + pillWidth).toPx(),
                                bottom = (barTop + NBookSize.navBarHeight).toPx(),
                                cornerRadius = CornerRadius(NBookSize.navBarRadius.toPx()),
                            ),
                        )
                    }
                }
            }
            // saveLayer 用的空 Paint（透明挖洞靠 BlendMode.Clear，不再用 PathOperation）
            val layerPaint = remember { Paint() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val left = pillLeft.toPx()
                val top = barTop.toPx()
                val badgeR = NBookSize.navBadge.toPx() / 2f
                val gapPx = gap.toPx()
                val peakStretch = NBookSize.navBadgeStretch.toPx()

                val centerX = left + badgeX.value
                // 拉伸量随位移进度 0 → 峰值 → 0（4p(1-p) 的中点为峰）
                val span = toX - fromX
                val progress = if (span > -0.5f && span < 0.5f) {
                    0f
                } else {
                    ((badgeX.value - fromX) / span).coerceIn(0f, 1f)
                }
                val stretch = peakStretch * 4f * progress * (1f - progress)
                val badgeW = badgeR * 2f + stretch
                val badgeH = badgeR * 2f

                // 挖孔 = 徽标外形 + 5dp 间隙，始终是胶囊（宽 > 高时圆角取高度/2）
                val holeW = badgeW + gapPx * 2f
                val holeH = badgeH + gapPx * 2f

                // 药丸（remember 的 Path）先画，再用 BlendMode.Clear 挖出徽标胶囊：
                // 一次性 saveLayer 内完成，避免每帧 Path op；间隙保持透明
                drawIntoCanvas { canvas ->
                    // Compose Canvas.saveLayer 只有 (bounds: Rect, paint) 版本
                    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), layerPaint)
                    drawPath(path = pillPath, color = barColor)
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = Offset(centerX - holeW / 2f, top - holeH / 2f),
                        size = Size(holeW, holeH),
                        cornerRadius = CornerRadius(holeH / 2f),
                        blendMode = BlendMode.Clear,
                    )
                    canvas.restore()
                }
                // 徽标：与药丸同色，滑动途中随拉伸量变胶囊
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(centerX - badgeW / 2f, top - badgeH / 2f),
                    size = Size(badgeW, badgeH),
                    cornerRadius = CornerRadius(badgeH / 2f),
                )
            }

            // 每个 tab：选中进度 Animatable 只在 graphicsLayer lambda（draw 阶段）读取
            tabs.forEachIndexed { index, tab ->
                val isSelected = tab == selected
                val centerX = pillLeft + itemCenterX(index)
                key(tab) {
                    val progress = remember { Animatable(if (isSelected) 1f else 0f) }
                    LaunchedEffect(isSelected) {
                        progress.animateTo(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = if (isSelected) {
                                spring(
                                    dampingRatio = BADGE_SPRING_DAMPING,
                                    stiffness = BADGE_SPRING_STIFFNESS,
                                )
                            } else {
                                tween(durationMillis = LABEL_FADE_MS)
                            },
                        )
                    }
                    // 未选中图标圆心比选中状态低 25dp（top 15dp + 半个 20dp 图标）
                    val unselectedCenterOffset =
                        NBookSize.navIconTopUnselected + NBookSize.navIconSmall / 2
                    val labelMoveOffset =
                        NBookSize.navLabelTopUnselected - NBookSize.navLabelTopSelected

                    Box(
                        modifier = Modifier
                            .offset(x = centerX - NBookSize.navItemWidth / 2)
                            .width(NBookSize.navItemWidth)
                            .height(NBookSize.navCanvasHeight)
                            .clickable { onSelect(tab) },
                    ) {
                        // 选中图标层（24dp，主色）：透明度与位移由 graphicsLayer 插值
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = selectedColor,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .size(NBookSize.navIcon)
                                .graphicsLayer {
                                    val p = progress.value
                                    alpha = p
                                    translationY = (barTop - NBookSize.navIcon / 2).toPx() +
                                        unselectedCenterOffset.toPx() * (1f - p)
                                },
                        )
                        // 未选中图标层（20dp 视觉）：交叉淡出，避免颜色动画触发重组
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = unselectedColor,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .size(NBookSize.navIcon)
                                .graphicsLayer {
                                    val p = progress.value
                                    alpha = 1f - p
                                    scaleX = ICON_UNSELECTED_SCALE
                                    scaleY = ICON_UNSELECTED_SCALE
                                    translationY = (barTop - NBookSize.navIcon / 2).toPx() +
                                        unselectedCenterOffset.toPx() * (1f - p)
                                },
                        )
                        // 字重不可动画：粗体层（选中）与中黑层（未选中）同位置交叉淡入
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = selectedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .graphicsLayer {
                                    val p = progress.value
                                    alpha = p
                                    translationY = (barTop + NBookSize.navLabelTopSelected)
                                        .toPx() + labelMoveOffset.toPx() * (1f - p)
                                },
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = unselectedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .graphicsLayer {
                                    val p = progress.value
                                    alpha = 1f - p
                                    translationY = (barTop + NBookSize.navLabelTopSelected)
                                        .toPx() + labelMoveOffset.toPx() * (1f - p)
                                },
                        )
                    }
                }
            }
        }
    }
}

/** 单项中心 x（相对药丸左边缘）：20 + 25 + 76 × index。 */
private fun itemCenterX(index: Int): Dp =
    NBookSize.navItemPadding + NBookSize.navItemWidth / 2 +
        (NBookSize.navItemWidth + NBookSize.navItemGap) * index
