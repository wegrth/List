package com.example.nbook.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing

/**
 * 统一空状态：线性图标 48dp + 主文案 16 Medium + 引导文案 14，
 * 整体垂直居中偏上（约内容区 40% 高度处）。
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = maxHeight * 0.4f,
                    start = NBookSpacing.xxl,
                    end = NBookSpacing.xxl,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textTiers.disabled,
                modifier = Modifier.size(NBookSize.iconLarge),
            )
            Spacer(modifier = Modifier.height(NBookSpacing.lg))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = textTiers.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(NBookSpacing.sm))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = textTiers.hint,
                textAlign = TextAlign.Center,
            )
        }
    }
}
