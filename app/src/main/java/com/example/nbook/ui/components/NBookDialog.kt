package com.example.nbook.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.NBookDragHandle
import com.example.nbook.ui.theme.NBookPanelBodyDark
import com.example.nbook.ui.theme.NBookPanelBodyLight
import com.example.nbook.ui.theme.NBookPanelDark
import com.example.nbook.ui.theme.NBookPanelDividerDark
import com.example.nbook.ui.theme.NBookPanelDividerLight
import com.example.nbook.ui.theme.NBookPanelLight
import com.example.nbook.ui.theme.NBookPanelTitleDark
import com.example.nbook.ui.theme.NBookPanelTitleLight
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing

/**
 * 统一弹窗 / 弹层（契约 §13.3 / 设计帧 2:13576）：
 * 面板 深色 #363636（浅色 #FFFFFF）、圆角 8dp、内边距 24dp；
 * 居中标题 20sp 粗体 + 1dp 分隔线（深 #4A4A4A / 浅 #E5E5E5）；
 * 底部：左「取消」纯文字主色 20sp，右「确认」主色填充 48dp 圆角 8dp 白字 16sp，间距 16dp；危险确认 #FF4949；
 * 列表型弹窗：居中标题 + 分隔线 + 56dp 选项行（选中主色），无底部按钮；
 * 底部弹层：面板 #363636、顶部圆角 8dp、24dp 内边距、无拖拽条。
 */
@Composable
fun nbookPanelColor(): Color =
    if (LocalNBookDarkTheme.current) NBookPanelDark else NBookPanelLight

@Composable
fun nbookPanelTitleColor(): Color =
    if (LocalNBookDarkTheme.current) NBookPanelTitleDark else NBookPanelTitleLight

@Composable
fun nbookPanelBodyColor(): Color =
    if (LocalNBookDarkTheme.current) NBookPanelBodyDark else NBookPanelBodyLight

@Composable
fun nbookPanelDividerColor(): Color =
    if (LocalNBookDarkTheme.current) NBookPanelDividerDark else NBookPanelDividerLight

/** 输入框描边：#979797 33%。 */
@Composable
fun nbookFieldBorderColor(): Color = Color(0x55979797)

/** 弹窗圆角：8dp（契约 §13.3）。 */
val NBookDialogRadius = 8.dp
private val NBookDialogPadding = 24.dp
private val NBookDialogConfirmHeight = 48.dp

/** 弹窗容器：居中、88% 宽、圆角 8、面板色、24dp 内边距。 */
@Composable
private fun NBookDialogContainer(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(NBookDialogRadius))
                .background(nbookPanelColor())
                .padding(NBookDialogPadding),
            content = content,
        )
    }
}

/** 弹窗标题：居中 20sp 粗体 + 1dp 分隔线。 */
@Composable
private fun NBookDialogHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = nbookPanelTitleColor(),
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NBookSpacing.md)
            .height(1.dp)
            .background(nbookPanelDividerColor()),
    )
    Spacer(modifier = Modifier.height(NBookSpacing.md))
}

/**
 * 统一确认弹窗：居中标题 + 分隔线 + 正文 + 底部取消/确认。
 * dismissText 传 null 时不显示「取消」，确认按钮占满整行。
 */
@Composable
fun NBookAlertDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    danger: Boolean = false,
    message: String? = null,
    body: (@Composable ColumnScope.() -> Unit)? = null,
) {
    NBookDialogContainer(onDismissRequest = onDismissRequest) {
        NBookDialogHeader(title)
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = nbookPanelBodyColor(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        body?.invoke(this)
        Spacer(modifier = Modifier.height(NBookDialogPadding))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dismissText != null) {
                TextButton(onClick = onDismissRequest) {
                    Text(
                        text = dismissText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.width(NBookSpacing.lg))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(NBookDialogConfirmHeight)
                    .clip(RoundedCornerShape(NBookDialogRadius))
                    .background(if (danger) NBookDanger else MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = confirmText,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = Color.White,
                )
            }
        }
    }
}

/** 列表型弹窗：居中标题 + 分隔线 + 选项行，无底部按钮（选项行用 [NBookListRow]）。 */
@Composable
fun NBookListDialog(
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    NBookDialogContainer(onDismissRequest = onDismissRequest) {
        NBookDialogHeader(title)
        content()
    }
}

/** 列表型弹窗选项行：56dp，选中主色，右侧勾选。 */
@Composable
fun NBookListRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NBookSize.settingsRow)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                danger -> NBookDanger
                selected -> MaterialTheme.colorScheme.primary
                else -> nbookPanelTitleColor()
            },
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = NBookIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(NBookSize.iconSmall),
            )
        }
    }
}

/** 列表型弹窗内的分组小标题（12sp 次色，供「分钟 / 跨天」等分组）。 */
@Composable
fun NBookListSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = nbookPanelBodyColor(),
        modifier = Modifier.padding(top = NBookSpacing.md, bottom = NBookSpacing.xs),
    )
}

/** 统一底部弹层：面板 #363636、顶部圆角 8dp、24dp 内边距、无拖拽条。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NBookSheet(
    onDismissRequest: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = nbookPanelColor(),
        contentColor = nbookPanelTitleColor(),
        tonalElevation = 0.dp,
        dragHandle = {},
        shape = RoundedCornerShape(
            topStart = NBookDialogRadius,
            topEnd = NBookDialogRadius,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = NBookDialogPadding)
                .padding(bottom = NBookSpacing.xxl),
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = nbookPanelTitleColor(),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = NBookSpacing.md)
                        .height(1.dp)
                        .background(nbookPanelDividerColor()),
                )
                Spacer(modifier = Modifier.height(NBookSpacing.md))
            }
            content()
        }
    }
}

/** 兼容保留：新设计已去掉拖拽条，NBookSheet 不再调用本函数。 */
@Composable
fun NBookSheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(vertical = NBookSpacing.md)
            .size(width = 32.dp, height = 4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(NBookDragHandle),
    )
}

/** 底部弹层选项行：56dp，选中主色 + 勾选。 */
@Composable
fun NBookSheetRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NBookSize.settingsRow)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                danger -> NBookDanger
                selected -> MaterialTheme.colorScheme.primary
                else -> nbookPanelTitleColor()
            },
        )
        if (selected) {
            Icon(
                imageVector = NBookIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(NBookSize.iconSmall),
            )
        }
    }
}

/** 底部弹层动作行（如「清除」/「重命名」）：56dp。 */
@Composable
fun NBookSheetActionRow(
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NBookSize.settingsRow)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) NBookDanger else nbookPanelTitleColor(),
        )
    }
}

/** 弹层内 1dp 分隔线。 */
@Composable
fun NBookPanelDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(nbookPanelDividerColor()),
    )
}
