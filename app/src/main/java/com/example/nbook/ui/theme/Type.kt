package com.example.nbook.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 字号层级（6 档；行高标题 1.25、正文 1.5；字重仅 Regular + Medium/SemiBold）：
 * 24/30 SemiBold 页面标题 · 18/26 SemiBold 卡片/清单名 · 16/24 Regular 正文/输入
 * 14/22 Regular 辅助 · 13/18 Medium 进度与标签 · 12/16 Regular 最弱信息
 */
val NBookTypography = Typography(
    // 页面标题 24/30 SemiBold
    displaySmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    // 卡片标题、清单名、顶栏标题 18/26 SemiBold
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    // 区块标题 18/26 SemiBold
    titleMedium = TextStyle(
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    // 正文、输入 16/24 Regular
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    // 辅助 14/22 Regular
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
    ),
    // 按钮文案 16/24 Medium
    labelLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
    ),
    // 进度、标签 13/18 Medium
    labelMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    // 最弱信息 12/16 Regular
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    // 底部导航标签 10/16 Medium（选中态由调用方 copy 成 SemiBold）
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)
