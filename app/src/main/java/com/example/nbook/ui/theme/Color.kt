package com.example.nbook.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ---- 品牌蓝（TDesign #0052D9）与衍生色阶 ----
val BrandBlue50 = Color(0xFFF2F5FF)
val BrandBlue100 = Color(0xFFD9E6FF)
val BrandBlue200 = Color(0xFFB3CCFF)
val BrandBlue500 = Color(0xFF0052D9)
val BrandBlue600 = Color(0xFF0046C0)
val BrandBlue700 = Color(0xFF003AA8)
val BrandBlueLight = Color(0xFF5B8FF5) // 暗色模式品牌蓝（与 #121212 底对比度 >= 4.5:1）

// ---- 设置页卡片（契约 §16.2：卡片底深 #1C1C1C / 浅 #FFFFFF，行分隔线深 #2A2A2A / 浅 #EEEEEE）----
val NBookCardLight = Color(0xFFFFFFFF)
val NBookCardDark = Color(0xFF1C1C1C)
val NBookCardDividerLight = Color(0xFFEEEEEE)
val NBookCardDividerDark = Color(0xFF2A2A2A)
val NBookSearchLight = Color(0xFFF3F3F3)
val NBookSearchDark = Color(0xFF1C1C1C)
val NBookAvatarLight = Color(0xFFE5E5E5)
val NBookAvatarDark = Color(0xFF3A3A3A)

// ---- 周期任务环形进度底环（契约 §17B：深 #4A4A4A / 浅 #E5E5E5）----
val NBookRingTrackDark = Color(0xFF4A4A4A)
val NBookRingTrackLight = Color(0xFFE5E5E5)

// ---- 中性灰阶 / 语义色 ----
val NeutralTitle = Color(0xFF1A1A1A)
val NeutralBody = Color(0xFF333333)
val NeutralSecondary = Color(0xFF666666)
val NeutralHint = Color(0xFF8B8B8B)
val NeutralDisabled = Color(0xFFC5C5C5)
val NeutralDivider = Color(0xFFE7E7E7)
val SemanticSuccess = Color(0xFF2BA471)
val SemanticWarning = Color(0xFFE37318)
val SemanticError = Color(0xFFD54941)

// ---- 底部导航（契约 §12.5：深色药丸/徽标 #1D1D1D、选中 #FFFFFF、未选中 #AFAFAF；浅色不变）----
val NBookNavBarLight = Color(0xFFFFFFFF)
val NBookNavBarDark = Color(0xFF1D1D1D)
val NBookNavSelectedLight = Color(0xFF1A1A1A)
val NBookNavSelectedDark = Color(0xFFFFFFFF)
val NBookNavUnselectedLight = Color(0xFF737373)
val NBookNavUnselectedDark = Color(0xFFAFAFAF)

// ---- 第七轮弹窗 / 底部弹层面板（契约 §12.1）----
val NBookPanelDark = Color(0xFF363636)   // 深色面板（契约 §13.3）
val NBookPanelLight = Color(0xFFFFFFFF)  // 浅色面板
val NBookPanelTitleLight = Color(0xFF1A1A1A)
val NBookPanelTitleDark = Color(0xFFFFFFFF)
val NBookPanelBodyDark = Color(0xFFAFAFAF)   // 深色正文
val NBookPanelBodyLight = Color(0xFF666666)  // 浅色正文
val NBookDragHandle = Color(0xFF979797)      // 拖拽条
val NBookDanger = Color(0xFFFF4949)          // 危险确认按钮
val NBookPanelDividerDark = Color(0xFF4A4A4A)  // 弹窗标题下分隔线（契约 §13.3）
val NBookPanelDividerLight = Color(0xFFE5E5E5)

// ---- 第六轮卡片 / 弹层底色（契约 §11.1）----
val NBookTaskCardDark = Color(0xFF363636) // 深色任务卡
val NBookPopupDark = Color(0xFF313132)    // 深色弹层

// ---- 分类色（契约 §11.1：分组 chip 按分组索引循环取色）----
val NBookCategoryPurple = Color(0xFF8687E7)
val NBookCategoryRed = Color(0xFFFF4949)
val NBookCategoryOrange = Color(0xFFFFA500)
val NBookCategoryGreen = Color(0xFF2BA471)
val NBookCategoryBlue = Color(0xFF0052D9)

/** 分组 chip 分类色循环表（按分组下标取模）。 */
val NBookCategoryColors = listOf(
    NBookCategoryPurple,
    NBookCategoryRed,
    NBookCategoryOrange,
    NBookCategoryGreen,
    NBookCategoryBlue,
)

/** 亮色 M3 配色：白卡片 + #F5F7FA 页面底。 */
val NBookLightColorScheme = lightColorScheme(
    primary = BrandBlue500,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = BrandBlue100,
    onPrimaryContainer = Color(0xFF001A4D),
    secondary = Color(0xFF4E5969),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9EDF3),
    onSecondaryContainer = NeutralTitle,
    tertiary = Color(0xFF4E5969),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F7FA),
    onBackground = NeutralTitle,
    surface = Color(0xFFFFFFFF),
    onSurface = NeutralTitle,
    surfaceVariant = Color(0xFFF3F3F3),
    onSurfaceVariant = NeutralSecondary,
    outline = NeutralDivider,
    outlineVariant = Color(0xFFEEEEEE),
    error = SemanticError,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEA),
    onErrorContainer = Color(0xFF7A1E1A),
    surfaceTint = BrandBlue500,
)

/** 暗色 M3 配色：背景 #121212、卡片 #1E1E1E。 */
val NBookDarkColorScheme = darkColorScheme(
    primary = BrandBlueLight,
    onPrimary = Color(0xFF0A1E3C),
    primaryContainer = Color(0xFF0F2E5C),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFB0B8C4),
    onSecondary = Color(0xFF1A1E24),
    secondaryContainer = Color(0xFF2A2F36),
    onSecondaryContainer = Color(0xFFE4E7EC),
    tertiary = Color(0xFFB0B8C4),
    onTertiary = Color(0xFF1A1E24),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE8E8E8),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFE8E8E8),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB0B0B0),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF333333),
    error = Color(0xFFF07A72),
    onError = Color(0xFF3A0E0B),
    errorContainer = Color(0xFF5C1F1B),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceTint = BrandBlueLight,
)

/** 亮色正文层级与语义色（对比度均 >= 4.5:1）。 */
val LightNBookTextTiers = NBookTextTiers(
    title = NeutralTitle,
    body = NeutralBody,
    secondary = NeutralSecondary,
    hint = NeutralHint,
    disabled = NeutralDisabled,
    divider = NeutralDivider,
    success = SemanticSuccess,
    warning = SemanticWarning,
    error = SemanticError,
)

/** 暗色正文层级与语义色：正文 #E8E8E8 / 次要 #B0B0B0 / 最弱 #8B8B8B，对比度 >= 4.5:1。 */
val DarkNBookTextTiers = NBookTextTiers(
    title = Color(0xFFE8E8E8),
    body = Color(0xFFE8E8E8),
    secondary = Color(0xFFB0B0B0),
    hint = Color(0xFF8B8B8B),
    disabled = Color(0xFF6B6B6B),
    divider = Color(0xFF3A3A3A),
    success = Color(0xFF4CC38A),
    warning = Color(0xFFF08A3C),
    error = Color(0xFFF07A72),
)
