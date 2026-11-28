package com.example.nbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.R
import com.example.nbook.data.util.Dates
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookDialogRadius
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.NBookListDialog
import com.example.nbook.ui.components.NBookListRow
import com.example.nbook.ui.components.NBookListSectionLabel
import com.example.nbook.ui.components.nbookFieldBorderColor
import com.example.nbook.ui.components.nbookPanelBodyColor
import com.example.nbook.ui.components.nbookPanelColor
import com.example.nbook.ui.components.nbookPanelTitleColor
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.AddTaskViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 分钟预设（契约 §14.3）。 */
private val MINUTE_PRESETS = listOf(15, 25, 30, 45, 60)

private val DATE_SHORT_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")

/**
 * 添加任务浮层（契约 §14.1–14.3 / 设计帧 2:13102）：
 * 由根级 host 直接在当前页面上渲染 ModalBottomSheet（不新建页面）；
 * 无日期项（日期取打开时上下文）；「添加任务」标题 20sp 粗体水平居中；
 * 标题输入 20sp → 描述框（1dp #979797 圆角 8、内边距 16、14sp 多行）
 * → 图标行（Bell / Timer / Flag / ListTodo 各 24dp + 12sp 当前值）→ 右侧 44dp 正圆主色 Send；
 * 持续时间支持「分钟」与「日期区间」两种互斥模式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskScreen(
    groupId: Long,
    dateKey: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as android.app.Application
    val viewModel: AddTaskViewModel = viewModel(
        factory = AddTaskViewModel.factory(application, groupId, dateKey),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 浮层高度上限 = 屏幕高度 88%（契约 bug 修复：描述过长不能把底部行挤出屏幕）
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val maxSheetHeight = screenHeightDp * 0.88f
    val contentScrollState = rememberScrollState()

    var showReminderDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showPriorityDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showCustomMinutesDialog by remember { mutableStateOf(false) }
    var showRangeSheet by remember { mutableStateOf(false) }
    var customMinutes by remember { mutableStateOf("") }

    fun dismissSheet() {
        scope.launch {
            runCatching { sheetState.hide() }
            onClose()
        }
    }

    // 保存成功：下滑关闭并返回（列表由 Room Flow 自动刷新）
    LaunchedEffect(uiState.saved) {
        if (uiState.saved) dismissSheet()
    }

    val canSend = uiState.title.trim().isNotEmpty() && !uiState.saving
    val hasRange = uiState.durationStart.isNotEmpty() && uiState.durationEnd.isNotEmpty()
    val durationLabel = when {
        hasRange -> stringResource(
            R.string.duration_range_value,
            shortDate(uiState.durationStart),
            shortDate(uiState.durationEnd),
        )

        uiState.durationMinutes > 0 -> stringResource(
            R.string.task_duration_value,
            uiState.durationMinutes,
        )

        else -> stringResource(R.string.not_set)
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = nbookPanelColor(),
        contentColor = nbookPanelTitleColor(),
        tonalElevation = 0.dp,
        dragHandle = {},
        shape = RoundedCornerShape(topStart = NBookDialogRadius, topEnd = NBookDialogRadius),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // 可滚动内容区：标题 + 标题输入 + 描述框（描述再长也只滚这里）
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(contentScrollState)
                    .padding(horizontal = NBookSpacing.xxl)
                    .padding(top = NBookSpacing.md),
            ) {
            // 「添加任务」：20sp 粗体，水平居中（契约 §14.1）
            Text(
                text = stringResource(R.string.add_task),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = nbookPanelTitleColor(),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(NBookSpacing.lg))

            // 标题输入：20sp 无边框
            BasicTextField(
                value = uiState.title,
                onValueChange = viewModel::setTitle,
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    color = nbookPanelTitleColor(),
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    if (uiState.title.isEmpty()) {
                        Text(
                            text = stringResource(R.string.task_title_hint),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            color = nbookPanelBodyColor(),
                        )
                    }
                    inner()
                },
            )
            Spacer(modifier = Modifier.height(NBookSpacing.md))

            // 描述框：1dp #979797 圆角 8、内边距 16、14sp 多行
            val descShape = RoundedCornerShape(NBookDialogRadius)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = NBookSize.listItem + NBookSpacing.xl)
                    .clip(descShape)
                    .border(1.dp, nbookFieldBorderColor(), descShape)
                    .padding(NBookSpacing.lg),
            ) {
                if (uiState.note.isEmpty()) {
                    Text(
                        text = stringResource(R.string.task_desc_hint),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = nbookPanelBodyColor(),
                    )
                }
                BasicTextField(
                    value = uiState.note,
                    onValueChange = viewModel::setNote,
                    modifier = Modifier.fillMaxWidth(),
                    // 描述最多 6 行，超出在框内滚动，不撑爆浮层（契约 bug 修复）
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        color = nbookPanelTitleColor(),
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
            Spacer(modifier = Modifier.height(NBookSpacing.lg))

            }

            // 底部固定行：图标行（无日期项）+ 右侧 44dp 正圆发送按钮，不随内容滚动
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NBookSpacing.xxl)
                    .padding(top = NBookSpacing.md, bottom = NBookSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NBookSpacing.lg),
                ) {
                    SheetToolItem(
                        icon = NBookIcons.Bell,
                        value = uiState.reminderTime.ifEmpty { stringResource(R.string.not_set) },
                        onClick = { showReminderDialog = true },
                    )
                    SheetToolItem(
                        icon = NBookIcons.Timer,
                        value = durationLabel,
                        onClick = { showTimerDialog = true },
                    )
                    SheetToolItem(
                        icon = NBookIcons.Flag,
                        value = priorityLabel(uiState.priority),
                        onClick = { showPriorityDialog = true },
                    )
                    SheetToolItem(
                        icon = NBookIcons.ListTodo,
                        value = uiState.groups.firstOrNull { it.groupId == uiState.groupId }?.name
                            ?: stringResource(R.string.not_set),
                        onClick = { showGroupDialog = true },
                    )
                }
                // 正圆 44dp：固定尺寸 + CircleShape，禁止被 Row 拉伸
                Box(
                    modifier = Modifier
                        .size(NBookSize.sendCircle)
                        .clip(CircleShape)
                        .background(
                            if (canSend) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            },
                        )
                        .clickable(enabled = canSend) { viewModel.save() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NBookIcons.Send,
                        contentDescription = stringResource(R.string.send),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(NBookSize.icon),
                    )
                }
            }
        }
    }

    // 提醒时间：TimePicker + 清除
    if (showReminderDialog) {
        val parts = uiState.reminderTime.split(":")
        val timeState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true,
        )
        NBookAlertDialog(
            title = stringResource(R.string.field_reminder_time),
            onDismissRequest = { showReminderDialog = false },
            confirmText = stringResource(R.string.save),
            onConfirm = {
                viewModel.setReminder(
                    String.format("%02d:%02d", timeState.hour, timeState.minute),
                )
                showReminderDialog = false
            },
            dismissText = stringResource(R.string.cancel),
            body = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }
                TextButton(onClick = {
                    viewModel.setReminder("")
                    showReminderDialog = false
                }) {
                    Text(
                        text = stringResource(R.string.field_clear),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
    }

    // 持续时间：分钟 / 日期区间 两组（互斥，契约 §14.3）
    if (showTimerDialog) {
        NBookListDialog(
            title = stringResource(R.string.field_duration_label),
            onDismissRequest = { showTimerDialog = false },
        ) {
            NBookListSectionLabel(text = stringResource(R.string.duration_minutes_section))
            MINUTE_PRESETS.forEach { minutes ->
                NBookListRow(
                    label = stringResource(R.string.task_duration_value, minutes),
                    selected = uiState.durationMinutes == minutes && !hasRange,
                    onClick = {
                        viewModel.setDuration(minutes)
                        showTimerDialog = false
                    },
                )
            }
            NBookListRow(
                label = stringResource(R.string.duration_custom),
                selected = false,
                onClick = {
                    customMinutes = uiState.durationMinutes.takeIf { it > 0 }?.toString().orEmpty()
                    showTimerDialog = false
                    showCustomMinutesDialog = true
                },
            )
            NBookListSectionLabel(text = stringResource(R.string.duration_range_section))
            NBookListRow(
                label = if (hasRange) {
                    stringResource(
                        R.string.duration_range_value,
                        shortDate(uiState.durationStart),
                        shortDate(uiState.durationEnd),
                    )
                } else {
                    stringResource(R.string.duration_select_range)
                },
                selected = hasRange,
                onClick = {
                    showTimerDialog = false
                    showRangeSheet = true
                },
            )
            NBookListRow(
                label = stringResource(R.string.field_clear),
                selected = uiState.durationMinutes == 0 && !hasRange,
                onClick = {
                    viewModel.clearDuration()
                    showTimerDialog = false
                },
            )
        }
    }

    // 日期区间：M3 DateRangePicker 选起止两点
    if (showRangeSheet) {
        val initialStart = runCatching {
            Dates.parse(uiState.durationStart).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val initialEnd = runCatching {
            Dates.parse(uiState.durationEnd).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val rangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initialStart,
            initialSelectedEndDateMillis = initialEnd,
        )
        ModalBottomSheet(
            onDismissRequest = { showRangeSheet = false },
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
                    .padding(bottom = NBookSpacing.lg),
            ) {
                Text(
                    text = stringResource(R.string.duration_range_section),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = nbookPanelTitleColor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = NBookSpacing.xxl),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(NBookSpacing.md))
            DateRangePicker(
                state = rangeState,
                title = null,
                headline = null,
                showModeToggle = false,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NBookSpacing.xxl),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { showRangeSheet = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.width(NBookSpacing.lg))
                val startMillis = rangeState.selectedStartDateMillis
                val endMillis = rangeState.selectedEndDateMillis
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(NBookDialogRadius))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(enabled = startMillis != null && endMillis != null) {
                            val start = Instant.ofEpochMilli(startMillis!!)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val end = Instant.ofEpochMilli(endMillis!!)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            viewModel.setDurationRange(Dates.key(start), Dates.key(end))
                            showRangeSheet = false
                        }
                        .padding(horizontal = NBookSpacing.xxl),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.save),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
            }
        }
    }

    // 优先级：列表型弹窗
    if (showPriorityDialog) {
        NBookListDialog(
            title = stringResource(R.string.field_priority),
            onDismissRequest = { showPriorityDialog = false },
        ) {
            listOf(0, 1, 2, 3).forEach { value ->
                NBookListRow(
                    label = priorityLabel(value),
                    selected = uiState.priority == value,
                    onClick = {
                        viewModel.setPriority(value)
                        showPriorityDialog = false
                    },
                )
            }
        }
    }

    // 所属清单：列表型弹窗
    if (showGroupDialog) {
        NBookListDialog(
            title = stringResource(R.string.field_group),
            onDismissRequest = { showGroupDialog = false },
        ) {
            uiState.groups.forEach { group ->
                NBookListRow(
                    label = group.name,
                    selected = uiState.groupId == group.groupId,
                    onClick = {
                        viewModel.setGroup(group.groupId)
                        showGroupDialog = false
                    },
                )
            }
        }
    }

    // 自定义分钟输入（1–1440）
    if (showCustomMinutesDialog) {
        NBookAlertDialog(
            title = stringResource(R.string.duration_custom),
            onDismissRequest = { showCustomMinutesDialog = false },
            confirmText = stringResource(R.string.save),
            onConfirm = {
                val value = customMinutes.toIntOrNull()
                if (value != null && value in 1..1440) {
                    viewModel.setDuration(value)
                    showCustomMinutesDialog = false
                }
            },
            dismissText = stringResource(R.string.cancel),
            body = {
                val fieldShape = RoundedCornerShape(NBookDialogRadius)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(fieldShape)
                        .border(1.dp, nbookFieldBorderColor(), fieldShape)
                        .padding(NBookSpacing.md),
                ) {
                    if (customMinutes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.duration_custom_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = nbookPanelBodyColor(),
                        )
                    }
                    BasicTextField(
                        value = customMinutes,
                        onValueChange = { input ->
                            customMinutes = input.filter { it.isDigit() }.take(4)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = nbookPanelTitleColor(),
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    )
                }
            },
        )
    }
}

/** 图标行条目：24dp 图标 + 下方 12sp 当前值。 */
@Composable
private fun SheetToolItem(
    icon: ImageVector,
    value: String,
    onClick: () -> Unit,
) {
    val bodyColor = nbookPanelBodyColor()
    Column(
        modifier = Modifier
            .widthIn(max = 84.dp)
            .clip(RoundedCornerShape(NBookDialogRadius))
            .clickable(onClick = onClick)
            .padding(vertical = NBookSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = nbookPanelTitleColor(),
            modifier = Modifier.size(NBookSize.icon),
        )
        Spacer(modifier = Modifier.height(NBookSpacing.xs))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = bodyColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 日期短格式：11月19日。 */
private fun shortDate(key: String): String = runCatching {
    DATE_SHORT_FORMATTER.format(LocalDate.parse(key))
}.getOrDefault(key)

/** 优先级文案：0 默认 / 1 低 / 2 中 / 3 高。 */
@Composable
private fun priorityLabel(priority: Int): String = when (priority) {
    1 -> stringResource(R.string.priority_low)
    2 -> stringResource(R.string.priority_medium)
    3 -> stringResource(R.string.priority_high)
    else -> stringResource(R.string.priority_default)
}
