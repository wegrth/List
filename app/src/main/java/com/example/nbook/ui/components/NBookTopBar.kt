package com.example.nbook.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.example.nbook.R
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookBorder
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing

/**
 * Teams/Fluent 风格顶栏：高 48dp、surface 背景、无阴影、底部 1dp 分隔线。
 * 状态栏安全区作为内容 padding；标题左对齐 18/24 SemiBold；右侧动作按钮间距 4dp。
 */
@Composable
fun NBookTopBar(
    titleContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leadingIcon: ImageVector = NBookIcons.ArrowLeft,
    leadingIconDescription: Int = R.string.back,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val textTiers = LocalNBookTextTiers.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NBookSize.topBar)
                    .padding(
                        start = if (onBack != null) NBookSpacing.xs else NBookSpacing.lg,
                        end = NBookSpacing.sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    TopBarIconButton(onClick = onBack) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = stringResource(leadingIconDescription),
                            tint = textTiers.secondary,
                            modifier = Modifier.size(NBookSize.icon),
                        )
                    }
                    // 有返回时标题距返回 8dp
                    Spacer(modifier = Modifier.width(NBookSpacing.sm))
                }
                Box(modifier = Modifier.weight(1f)) {
                    titleContent()
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(NBookSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
            HorizontalDivider(
                thickness = NBookBorder.thin,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** 顶栏文字按钮：14sp Medium、primary、热区 48dp。 */
@Composable
fun TopBarTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier = modifier
            .height(NBookSize.touchLarge)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = color,
        )
    }
}

/** 顶栏图标按钮：48×48 热区、24dp 图标（图标由调用方传入，统一 Outlined）。 */
@Composable
fun TopBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(NBookSize.touchLarge)
            .clip(RoundedCornerShape(NBookRadius.md))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
