@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.nbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.nbook.ui.components.nbookPanelBodyColor
import com.example.nbook.ui.components.nbookPanelTitleColor
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookBorder
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.TASK_CONTENT_MAX_LENGTH
import com.example.nbook.ui.viewmodel.TASK_DURATION_MAX_MINUTES
import com.example.nbook.ui.viewmodel.TASK_NOTE_MAX_LENGTH
import com.example.nbook.ui.viewmodel.TaskDetailViewModel
import com.example.nbook.ui.viewmodel.TaskTextTarget
import java.util.Locale
import java.time.LocalDate

// ---- 参考稿局部色值（契约 §11.1；主题令牌由 ui-compose 维护，页面内按数值注释，不跨目录依赖）----
internal object ModuleColors {
    val CardDark = Color(0xFF363636)       // 任务卡（深色）
    val RowDark = Color(0xFF1D1D1D)        // 信息行值 chip / 次级容器
    val TextPrimaryDark = Color(0xFFFFFFFF) // 主文本
    val TextSecondaryDark = Color(0xFFAFAFAF) // 次文本
    val TextDisabledDark = Color(0xFF979797)  // 禁用
    val Delete = Color(0xFFFF4949)         // 删除
    val Categories = listOf(               // 分类色（按分组索引循环）
        Color(0xFF8687E7),
        Color(0xFFFF4949),
        Color(0xFFFFA500),
        Color(0xFF2BA471),
        Color(0xFF0052D9),
    )
}

@Composable
internal fun moduleCardColor(): Color =
    if (LocalNBookDarkTheme.current) ModuleColors.CardDark else MaterialTheme.colorScheme.surface

@Composable
internal fun moduleRowColor(): Color =
    if (LocalNBookDarkTheme.current) ModuleColors.RowDark else MaterialTheme.colorScheme.surfaceVariant

@Composable
internal fun modulePrimaryText(): Color =
    if (LocalNBookDarkTheme.current) ModuleColors.TextPrimaryDark else LocalNBookTextTiers.current.title

@Composable
internal fun moduleSecondaryText(): Color =
    if (LocalNBookDarkTheme.current) ModuleColors.TextSecondaryDark else LocalNBookTextTiers.current.secondary

@Composable
internal fun moduleMutedText(): Color =
    if (LocalNBookDarkTheme.current) ModuleColors.TextDisabledDark else LocalNBookTextTiers.current.hint

/** 分类色按索引循环取模（契约 §11.1）。 */
internal fun moduleCategoryColor(index: Int): Color {
    val size = ModuleColors.Categories.size
    return ModuleColors.Categories[((index % size) + size) % size]
}

/** 顶部栏：48dp 高、标题居中 20sp、左侧返回/X（契约 §11.1），供任务详情页与日历页共用。 */
@Composable
internal fun ModuleTopBar(
    title: String,
    onBack: () -> Unit,
    backIcon: ImageVector = NBookIcons.X,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding() // 契约 §12.4：48dp 顶栏整体下移到状态栏下方，X 可点
            .height(NBookSize.topBar)
            .padding(horizontal = NBookSpacing.sm),
    ) {
        Box(
            modifier = Modifier
                .size(NBookSize.touchLarge)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(NBookRadius.md))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = backIcon,
                contentDescription = stringResource(R.string.back),
                tint = modulePrimaryText(),
                modifier = Modifier.size(NBookSize.icon),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), // 契约 §11.1 标题 20sp
            color = modulePrimaryText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/** 圆形勾选：24dp，未完成 1.5dp 描边，完成 = 主色填充 + 白勾（契约 §11.4）。 */
@Composable
internal fun ModuleCheckCircle(
    checked: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val circleModifier = Modifier
        .size(size)
        .clip(CircleShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .then(
            if (checked) {
                Modifier.background(primary)
            } else {
                Modifier.border(NBookBorder.strong, moduleMutedText(), CircleShape)
            },
        )
    Box(modifier = modifier.then(circleModifier), contentAlignment = Alignment.Center) {
        if (checked) {
            Icon(
                imageVector = NBookIcons.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}

/** 信息行右侧值 chip：底色 #1D1D1D、圆角 8dp（契约 §11.4）。 */
@Composable
internal fun ModuleValueChip(text: String) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(moduleRowColor())
            .padding(horizontal = NBookSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = moduleSecondaryText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 分组 chip：分类色 14% 底 + 分类色 12sp 文字、高 22dp、圆角 6dp（契约 §11.4）。 */
@Composable
internal fun ModuleGroupChip(
    name: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
) {
    val color = moduleCategoryColor(colorIndex)
    Box(
        modifier = modifier
            .height(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = NBookSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 任务详情页（契约 §12.4，ui-modules 写作用域）：无底栏、无勾选框、无「时间」行（日期不可改）。
 * 顶部 X 返回（statusBarsPadding 后位于状态栏下方）+ 居中「任务详情」；标题/备注可点击编辑；
 * 信息行 持续时间（周期任务显示区间 + 只读进度 n/N；分钟任务显示截止时刻，契约 §16.4）
 *        / 提醒时间 / 优先级 / 所属清单；
 * 底部整宽 48dp「保存修改」，删除任务红字；任一修改即时 updateTask + ReminderScheduler.scheduleAll。
 * 弹层统一复用 ui-compose 的 NBookDialog 组件（契约 §13.3：圆角 8dp / 面板 #363636 / 标题居中 + 分隔线），页面内不再自绘弹层样式。
 */
@Composable
fun TaskDetailScreen(
    todoId: Long,
    onBack: () -> Unit,
    viewModel: TaskDetailViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val textEdit by viewModel.textEdit.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()

    var showReminderPicker by remember { mutableStateOf(false) }
    var showDurationSheet by remember { mutableStateOf(false) }
    var showCustomDuration by remember { mutableStateOf(false) }
    var showDateRange by remember { mutableStateOf(false) }
    var showPrioritySheet by remember { mutableStateOf(false) }

    // 持续时间当前为日期区间模式（契约 §14.3：两模式互斥）
    val hasRange = uiState.durationStart.isNotEmpty() && uiState.durationEnd.isNotEmpty()

    LaunchedEffect(todoId) { viewModel.start(todoId) }
    LaunchedEffect(finished) { if (finished) onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ModuleTopBar(
                title = stringResource(R.string.task_detail_title),
                onBack = onBack,
            )
        },
        bottomBar = { SaveBar(onClick = viewModel::saveAndFinish) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NBookSpacing.lg),
        ) {
            Spacer(modifier = Modifier.height(NBookSpacing.md))

            // ---- 标题 + 备注（契约 §12.4：不显示勾选态，完成状态在列表页操作）----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.content,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), // 契约 §11.1 标题 20sp
                        color = modulePrimaryText(),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { viewModel.openTextEdit(TaskTextTarget.TITLE) },
                    )
                    Spacer(modifier = Modifier.height(NBookSpacing.xs))
                    if (uiState.note.isNotEmpty()) {
                        Text(
                            text = uiState.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = moduleSecondaryText(),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { viewModel.openTextEdit(TaskTextTarget.NOTE) },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.task_detail_add_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = moduleMutedText(),
                            modifier = Modifier.clickable { viewModel.openTextEdit(TaskTextTarget.NOTE) },
                        )
                    }
                }
                IconButton(
                    onClick = { viewModel.openTextEdit(TaskTextTarget.TITLE) },
                    modifier = Modifier.size(NBookSize.touch),
                ) {
                    Icon(
                        imageVector = NBookIcons.SquarePen,
                        contentDescription = stringResource(R.string.task_detail_title_hint),
                        tint = moduleSecondaryText(),
                        modifier = Modifier.size(NBookSize.iconSmall),
                    )
                }
            }

            Spacer(modifier = Modifier.height(NBookSpacing.xl))

            // ---- 信息行（56dp，左 24dp 图标 + 16sp 标签，右侧值 chip）----
            // 周期任务（契约 §16.4-B）：只读「进度 n/N」，完成只在列表页当天勾选
            if (uiState.isPeriodic) {
                InfoRow(
                    icon = NBookIcons.CircleCheck,
                    label = stringResource(R.string.task_detail_progress),
                    onClick = null,
                ) {
                    ModuleValueChip(
                        text = stringResource(
                            R.string.task_detail_progress_value,
                            uiState.completionCount,
                            uiState.rangeDays,
                        ),
                    )
                }
            }
            InfoRow(
                icon = NBookIcons.Timer,
                label = stringResource(R.string.task_detail_duration),
                onClick = { showDurationSheet = true },
            ) {
                ModuleValueChip(
                    text = if (uiState.isPeriodic) {
                        // 周期任务：显示区间（契约 §16.4-B）
                        stringResource(
                            R.string.duration_range_value,
                            shortDate(uiState.durationStart),
                            shortDate(uiState.durationEnd),
                        )
                    } else {
                        // 分钟任务：显示截止时刻（契约 §16.4-A）
                        deadlineText(uiState.reminderTime, uiState.durationMinutes)
                    },
                )
            }
            InfoRow(
                icon = NBookIcons.Bell,
                label = stringResource(R.string.task_detail_reminder_time),
                onClick = { showReminderPicker = true },
            ) {
                ModuleValueChip(
                    text = uiState.reminderTime.ifEmpty { stringResource(R.string.task_detail_not_set) },
                )
            }
            InfoRow(
                icon = NBookIcons.Flag,
                label = stringResource(R.string.task_detail_priority),
                onClick = { showPrioritySheet = true },
            ) {
                ModuleValueChip(text = priorityLabel(uiState.priority))
            }
            // 所属清单：只读分组 chip
            InfoRow(
                icon = NBookIcons.ListTodo,
                label = stringResource(R.string.task_detail_group),
                onClick = null,
            ) {
                if (uiState.groupName.isNotEmpty()) {
                    ModuleGroupChip(name = uiState.groupName, colorIndex = uiState.groupColorIndex)
                } else {
                    ModuleValueChip(text = stringResource(R.string.task_detail_not_set))
                }
            }

            Spacer(modifier = Modifier.height(NBookSpacing.xl))

            // ---- 删除任务（红字，无二次确认）----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NBookSize.listItem)
                    .clickable { viewModel.deleteAndFinish() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = NBookIcons.Trash2,
                    contentDescription = null,
                    tint = ModuleColors.Delete,
                    modifier = Modifier.size(NBookSize.iconSmall),
                )
                Spacer(modifier = Modifier.width(NBookSpacing.md))
                Text(
                    text = stringResource(R.string.task_detail_delete),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ModuleColors.Delete,
                )
            }

            Spacer(modifier = Modifier.height(NBookSpacing.xl))
        }
    }

    // ---- 标题 / 备注编辑弹窗 ----
    val editTarget = textEdit.target
    if (editTarget != null) {
        TextEditDialog(
            target = editTarget,
            draft = textEdit.draft,
            error = textEdit.error,
            onDraftChange = viewModel::onDraftChange,
            onConfirm = viewModel::confirmTextEdit,
            onDismiss = viewModel::dismissTextEdit,
        )
    }

    // ---- 提醒时间（NBookAlertDialog + TimePicker + 清除，契约 §13.3）----
    if (showReminderPicker) {
        val parts = uiState.reminderTime.split(":")
        val initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val timeState = rememberTimePickerState(initialHour, initialMinute, true)
        NBookAlertDialog(
            title = stringResource(R.string.task_detail_reminder_time),
            onDismissRequest = { showReminderPicker = false },
            confirmText = stringResource(R.string.save),
            onConfirm = {
                viewModel.setReminder(
                    String.format(Locale.ROOT, "%02d:%02d", timeState.hour, timeState.minute),
                )
                showReminderPicker = false
            },
            dismissText = stringResource(R.string.cancel),
            body = {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center,
                    ) {
                        TimePicker(timeState)
                    }
                    NBookListRow(
                        label = stringResource(R.string.module_clear),
                        selected = false,
                        onClick = {
                            viewModel.setReminder("")
                            showReminderPicker = false
                        },
                    )
                }
            },
        )
    }

    // ---- 持续时间（NBookListDialog，契约 §14.3：分钟 / 日期区间 两组）----
    if (showDurationSheet) {
        NBookListDialog(
            title = stringResource(R.string.task_detail_duration),
            onDismissRequest = { showDurationSheet = false },
        ) {
            NBookListSectionLabel(text = stringResource(R.string.duration_minutes_section))
            DURATION_MINUTE_PRESETS.forEach { minutes ->
                NBookListRow(
                    label = stringResource(R.string.task_detail_minutes, minutes),
                    selected = !hasRange && uiState.durationMinutes == minutes,
                    onClick = {
                        viewModel.setDurationMinutes(minutes)
                        showDurationSheet = false
                    },
                )
            }
            NBookListRow(
                label = stringResource(R.string.task_detail_duration_custom),
                selected = false,
                onClick = {
                    showDurationSheet = false
                    showCustomDuration = true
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
                    showDurationSheet = false
                    showDateRange = true
                },
            )
            NBookListRow(
                label = stringResource(R.string.task_detail_not_set),
                selected = uiState.durationMinutes == 0 && !hasRange,
                onClick = {
                    viewModel.clearDuration()
                    showDurationSheet = false
                },
            )
        }
    }

    if (showCustomDuration) {
        CustomDurationDialog(
            initialMinutes = uiState.durationMinutes,
            onConfirm = { minutes ->
                viewModel.setDurationMinutes(minutes)
                showCustomDuration = false
            },
            onDismiss = { showCustomDuration = false },
        )
    }

    if (showDateRange) {
        DurationRangeDialog(
            initialStart = uiState.durationStart,
            initialEnd = uiState.durationEnd,
            onConfirm = { startKey, endKey ->
                viewModel.setDurationRange(startKey, endKey)
                showDateRange = false
            },
            onDismiss = { showDateRange = false },
        )
    }

    // ---- 优先级（NBookListDialog，契约 §13.3）----
    if (showPrioritySheet) {
        NBookListDialog(
            title = stringResource(R.string.task_detail_priority),
            onDismissRequest = { showPrioritySheet = false },
        ) {
            (0..3).forEach { value ->
                NBookListRow(
                    label = priorityLabel(value),
                    selected = uiState.priority == value,
                    onClick = {
                        viewModel.setPriority(value)
                        showPrioritySheet = false
                    },
                )
            }
        }
    }
}

/** 底部整宽 48dp 主色「保存修改」按钮（契约 §11.4）。 */
@Composable
private fun SaveBar(onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NBookSpacing.lg, vertical = NBookSpacing.md)
                .height(NBookSize.touchLarge),
            shape = RoundedCornerShape(NBookRadius.md),
        ) {
            Text(
                text = stringResource(R.string.task_detail_save),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}

/** 信息行：56dp、左 24dp 图标 + 16sp 标签 + 右侧值；onClick 为 null 时只读。 */
@Composable
private fun InfoRow(
    icon: ImageVector,
    label: String,
    onClick: (() -> Unit)?,
    value: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(NBookSize.listItem)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = moduleSecondaryText(),
            modifier = Modifier.size(NBookSize.icon),
        )
        Spacer(modifier = Modifier.width(NBookSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge, // 16sp（契约 §11.1 正文）
            color = modulePrimaryText(),
            modifier = Modifier.weight(1f),
        )
        value()
    }
}

/** 标题 / 备注编辑弹窗（复用 §12.1 统一 NBookAlertDialog）。 */
@Composable
private fun TextEditDialog(
    target: TaskTextTarget,
    draft: String,
    error: Boolean,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isTitle = target == TaskTextTarget.TITLE
    val maxLength = if (isTitle) TASK_CONTENT_MAX_LENGTH else TASK_NOTE_MAX_LENGTH
    NBookAlertDialog(
        title = stringResource(
            if (isTitle) R.string.task_detail_title_hint else R.string.task_detail_note_hint,
        ),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = onConfirm,
        dismissText = stringResource(R.string.cancel),
        body = {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = isTitle,
                maxLines = if (isTitle) 1 else 5,
                isError = error,
                supportingText = {
                    Text(
                        text = if (error) {
                            stringResource(R.string.task_detail_title_invalid)
                        } else {
                            "${draft.length}/$maxLength"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error) MaterialTheme.colorScheme.error else nbookPanelBodyColor(),
                    )
                },
                shape = RoundedCornerShape(NBookDialogRadius), // 契约 §13.3：输入框统一 8dp 圆角
            )
        },
    )
}

/** 自定义分钟弹窗：1-1440 分钟（契约 §14.3，复用 NBookAlertDialog）。 */
@Composable
private fun CustomDurationDialog(
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(if (initialMinutes > 0) initialMinutes.toString() else "") }
    var error by remember { mutableStateOf(false) }
    NBookAlertDialog(
        title = stringResource(R.string.task_detail_duration_custom),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val value = draft.toIntOrNull() ?: 0
            if (value in 1..TASK_DURATION_MAX_MINUTES) {
                onConfirm(value)
            } else {
                error = true
            }
        },
        dismissText = stringResource(R.string.cancel),
        body = {
            OutlinedTextField(
                value = draft,
                onValueChange = { value ->
                    draft = value.filter { it.isDigit() }.take(4)
                    error = false
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = {
                    Text(
                        text = stringResource(R.string.task_detail_duration_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = nbookPanelBodyColor(),
                    )
                },
                isError = error,
                supportingText = {
                    if (error) {
                        Text(
                            text = stringResource(R.string.task_detail_duration_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(NBookDialogRadius), // 契约 §13.3：输入框统一 8dp 圆角
            )
        },
    )
}

/**
 * 日期区间选择：自绘紧凑日历双点选择（契约 §14.3：起始日 → 结束日，风格沿用 §13.3 弹窗）。
 * 选起点后再选终点；终点早于起点时视为重选起点。
 */
@Composable
private fun DurationRangeDialog(
    initialStart: String,
    initialEnd: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialStartDate = remember(initialStart) { runCatching { Dates.parse(initialStart) }.getOrNull() }
    val initialEndDate = remember(initialEnd) { runCatching { Dates.parse(initialEnd) }.getOrNull() }
    var month by remember { mutableStateOf((initialStartDate ?: LocalDate.now()).withDayOfMonth(1)) }
    var startDate by remember { mutableStateOf(initialStartDate) }
    var endDate by remember { mutableStateOf(initialEndDate) }
    var error by remember { mutableStateOf(false) }

    NBookAlertDialog(
        title = stringResource(R.string.duration_range_section),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val start = startDate
            val end = endDate
            if (start != null && end != null) {
                onConfirm(Dates.key(start), Dates.key(end))
            } else {
                error = true
            }
        },
        dismissText = stringResource(R.string.cancel),
        body = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 月份切换
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { month = month.minusMonths(1) }) {
                        Icon(
                            imageVector = NBookIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.calendar_prev_month),
                            tint = nbookPanelTitleColor(),
                        )
                    }
                    Text(
                        text = stringResource(R.string.calendar_month_format, month.year, month.monthValue),
                        style = MaterialTheme.typography.bodyLarge,
                        color = nbookPanelTitleColor(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { month = month.plusMonths(1) }) {
                        Icon(
                            imageVector = NBookIcons.ChevronRight,
                            contentDescription = stringResource(R.string.calendar_next_month),
                            tint = nbookPanelTitleColor(),
                        )
                    }
                }
                // 星期表头（周日起，与日历页一致）
                Row(modifier = Modifier.fillMaxWidth()) {
                    WEEKDAY_LABELS.forEach { labelRes ->
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = nbookPanelBodyColor(),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                // 日期网格
                val leading = month.withDayOfMonth(1).dayOfWeek.value % 7
                val daysInMonth = month.lengthOfMonth()
                val rowCount = (leading + daysInMonth + 6) / 7
                for (row in 0 until rowCount) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val dayNumber = row * 7 + col - leading + 1
                            if (dayNumber in 1..daysInMonth) {
                                val date = month.withDayOfMonth(dayNumber)
                                val start = startDate
                                val end = endDate
                                val isStart = date == start
                                val isEnd = date == end
                                val inRange = start != null && end != null && date > start && date < end
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(2.dp)
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isStart || isEnd -> MaterialTheme.colorScheme.primary
                                                inRange -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .clickable {
                                            error = false
                                            val currentStart = startDate
                                            val currentEnd = endDate
                                            if (currentStart == null || currentEnd != null) {
                                                // 首次选点，或重新开始一轮选择
                                                startDate = date
                                                endDate = null
                                            } else if (date.isBefore(currentStart)) {
                                                startDate = date
                                                endDate = null
                                            } else {
                                                endDate = date
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = dayNumber.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isStart || isEnd) Color.White else nbookPanelTitleColor(),
                                    )
                                }
                            } else {
                                Box(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(NBookSpacing.md))
                val start = startDate
                val end = endDate
                Text(
                    text = when {
                        error -> stringResource(R.string.task_detail_date_range_error)
                        start != null && end != null -> stringResource(
                            R.string.duration_range_value,
                            shortDate(Dates.key(start)),
                            shortDate(Dates.key(end)),
                        )

                        else -> stringResource(R.string.task_detail_date_range_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error) MaterialTheme.colorScheme.error else nbookPanelBodyColor(),
                )
            }
        },
    )
}

/** 日期短文案：例「11月19日」（契约 §14.3）。 */
@Composable
private fun shortDate(dateKey: String): String {
    val date = remember(dateKey) { runCatching { Dates.parse(dateKey) }.getOrNull() }
        ?: return dateKey
    return stringResource(R.string.task_detail_short_date, date.monthValue, date.dayOfMonth)
}

/**
 * 分钟任务截止时刻（契约 §16.4-A）：提醒时间 + durationMinutes；未设提醒时间 → 当天 23:59。
 * 跨零点时显示「截止次日 HH:mm」；未设置持续时间 →「未设置」。
 */
@Composable
private fun deadlineText(reminderTime: String, minutes: Int): String {
    if (minutes <= 0) return stringResource(R.string.task_detail_not_set)
    if (reminderTime.isEmpty()) {
        return stringResource(R.string.task_detail_deadline, "23:59")
    }
    val parts = reminderTime.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull()
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    if (hour == null) {
        return stringResource(R.string.task_detail_deadline, "23:59")
    }
    val total = hour * 60 + minute + minutes
    val nextDay = total >= 24 * 60
    val capped = total % (24 * 60)
    val clock = String.format(Locale.ROOT, "%02d:%02d", capped / 60, capped % 60)
    return if (nextDay) {
        stringResource(R.string.task_detail_deadline_next_day, clock)
    } else {
        stringResource(R.string.task_detail_deadline, clock)
    }
}

/** 星期表头顺序：周日起（与日历页 WeekdayHeader 一致）。 */
private val WEEKDAY_LABELS = listOf(
    R.string.calendar_week_sun,
    R.string.calendar_week_mon,
    R.string.calendar_week_tue,
    R.string.calendar_week_wed,
    R.string.calendar_week_thu,
    R.string.calendar_week_fri,
    R.string.calendar_week_sat,
)

/** 优先级文案：0 默认 / 1 低 / 2 中 / 3 高。 */
@Composable
private fun priorityLabel(priority: Int): String = when (priority) {
    1 -> stringResource(R.string.task_detail_priority_low)
    2 -> stringResource(R.string.task_detail_priority_medium)
    3 -> stringResource(R.string.task_detail_priority_high)
    else -> stringResource(R.string.task_detail_priority_default)
}

/** 分钟模式预设（契约 §14.3：15/25/30/45/60）。 */
private val DURATION_MINUTE_PRESETS = listOf(15, 25, 30, 45, 60)
