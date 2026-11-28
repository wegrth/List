package com.example.nbook.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.example.nbook.R
import com.example.nbook.export.ExportResult
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.nbookPanelBodyColor
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSpacing

/** 导出结果预览 Dialog：等比缩放展示位图 + 「已保存到相册」提示。 */
@Composable
fun ExportPreviewDialog(
    result: ExportResult.Success,
    onDismiss: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    NBookAlertDialog(
        title = stringResource(R.string.export_preview),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.close),
        onConfirm = onDismiss,
        body = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(NBookSpacing.md),
            ) {
                Image(
                    bitmap = result.bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.export_preview),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(NBookRadius.md))
                        .background(Color.White)
                        .padding(NBookSpacing.xs),
                )
                Text(
                    text = stringResource(R.string.export_saved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = nbookPanelBodyColor(),
                )
            }
        },
    )
}
