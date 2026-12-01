package com.example.nbook.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.R
import com.example.nbook.data.model.TodoOrdering
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.export.ExportMode
import com.example.nbook.ui.components.EmptyState
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.nbookPanelColor
import com.example.nbook.ui.components.nbookPanelTitleColor
import com.example.nbook.ui.components.NBookTopBar
import com.example.nbook.ui.components.TopBarIconButton
import com.example.nbook.ui.components.TopBarTextButton
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.NBookBorder
import com.example.nbook.ui.theme.NBookMotion
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.theme.SemanticError
import com.example.nbook.ui.viewmodel.ExportEvent
import com.example.nbook.ui.viewmodel.GroupDetailViewModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 待办内容上限（与契约 §9.1 一致）。 */
private const val TODO_MAX_LENGTH = 200

/** 勾选后延迟沉底时长（行先划线置灰，再触发重排）。 */
private const val PENDING_SINK_MS = 280L

/** 超时徽标刷新周期；页面不可见时不 tick。 */
private const val TIMEOUT_TICK_MS = 30_000L

/**
 * 清单详情页（非顶层页，无底部导航）：
 * 顶栏 返回 + 清单名（点击重命名，SquarePen 提示）+ 导出菜单（今日/全部）+ 删除清单；
 * 今日待办：CircleCheck 勾选、左滑露出 80dp 删除操作区（点击才删）、点文字编辑、右侧删除图标；
 * 底部输入栏 + 空状态。
 */
@Composable
fun GroupDetailScreen(
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onExpandAddTask: () -> Unit,
    refreshTick: Int = 0,
    viewModel: GroupDetailViewModel = viewModel(),
) {
    val context = LocalContext.current
    // 资源对象在 Composition 中获取：避免在 LaunchedEffect 内通过 LocalContext 查询资源值
    val resources = context.resources
    val textTiers = LocalNBookTextTiers.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val nameEdit by viewModel.nameEdit.collectAsStateWithLifecycle()
    val exportEvent by viewModel.exportEvent.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    // 该日完成记录（周期任务完成态以此为准，契约 §16.4B）
    val dayCompletions by viewModel.dayCompletions.collectAsStateWithLifecycle(initialValue = emptySet())
    val undoDelete by viewModel.undoDelete.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // 勾选延迟沉底：已提交完成但仍停在原位的 todoId（280ms 后移除触发重排）
    var pendingSinkIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // 左滑位移页级缓存：LazyColumn 回收后滚回来仍保持滑开状态
    val swipeOffsets = remember { mutableStateMapOf<Long, Float>() }
    // 超时判定基准：进入页面初始化，RESUMED 期间每 30s 推进
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val snackbarHostState = remember { SnackbarHostState() }
    // 展示排序（data 层 TodoOrdering）：周期任务完成态取 dayCompletions，已完成沉底；remember 缓存避免重复排序
    val sortedTodos = remember(uiState.todos, dayCompletions, pendingSinkIds) {
        TodoOrdering.sortedForDisplay(uiState.todos, dayCompletions, pendingSinkIds)
    }
    // 分组标签色（契约 §21.2）：顶部标题前的色标
    val groupTagHex by viewModel.groupTagColor.collectAsStateWithLifecycle()
    val groupTagColor = remember(groupTagHex) { parseGroupColor(groupTagHex) }

    var draft by rememberSaveable { mutableStateOf("") }
    var showDeleteGroupConfirm by rememberSaveable { mutableStateOf(false) }
    var showExportMenu by rememberSaveable { mutableStateOf(false) }
    // 记录最近一次导出模式：权限授予后按同一模式重试
    var lastExportMode by remember { mutableStateOf(ExportMode.TODAY) }

    fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    // 进入详情页即跨天处理 + 刷新今日列表（契约 5.3 第二处触发）
    LaunchedEffect(refreshTick) { viewModel.refresh() }

    // 超时徽标 ticker：RESUMED 期间每 30s 推进 nowMillis，离开页面自动暂停
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel.displayDateKey) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            nowMillis = System.currentTimeMillis()
            while (true) {
                delay(TIMEOUT_TICK_MS)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    // 删除撤销：Snackbar 4s 内点「撤销」恢复快照；再次删除时新 Snackbar 顶替旧的
    // 文案在 composition 里取（stringResource 配置感知），不在 LaunchedEffect 内查资源
    val undoMessage = undoDelete?.let { event ->
        stringResource(R.string.todo_deleted_message, event.title)
    }.orEmpty()
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(undoDelete) {
        val event = undoDelete ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = undoMessage,
            actionLabel = undoLabel,
            duration = androidx.compose.material3.SnackbarDuration.Short,
            withDismissAction = false,
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            viewModel.undoDelete()
        } else {
            viewModel.clearUndoDelete()
        }
    }

    // 删除完成后回上一页
    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) onBack()
    }

    // 重命名校验失败提示
    LaunchedEffect(nameEdit.errorRes) {
        val errorRes = nameEdit.errorRes
        if (errorRes != null) {
            toast(errorRes)
            viewModel.clearRenameError()
        }
    }

    // API<=28 写相册权限：申请后重试导出
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.export(lastExportMode) else viewModel.onPermissionDenied()
    }

    LaunchedEffect(exportEvent) {
        when (val event = exportEvent) {
            ExportEvent.None -> Unit
            ExportEvent.EmptyList -> {
                toast(R.string.export_no_todos)
                viewModel.clearExportEvent()
            }

            ExportEvent.NeedsPermission -> {
                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                viewModel.clearExportEvent()
            }

            ExportEvent.PermissionDenied -> {
                toast(R.string.export_permission_denied)
                viewModel.clearExportEvent()
            }

            ExportEvent.Saved -> {
                toast(R.string.export_saved)
                viewModel.clearExportEvent()
            }

            is ExportEvent.Failure -> {
                Toast.makeText(
                    context,
                    resources.getString(R.string.export_failed, event.message),
                    Toast.LENGTH_SHORT,
                ).show()
                viewModel.clearExportEvent()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            NBookTopBar(
                onBack = { if (nameEdit.editing) viewModel.cancelRename() else onBack() },
                titleContent = {
                    if (nameEdit.editing) {
                        BasicTextField(
                            value = nameEdit.draft,
                            onValueChange = viewModel::onRenameDraftChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                color = textTiers.title,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { viewModel.submitRename() }),
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable(onClick = viewModel::startRename),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 分组标签色标（契约 §21.2）
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(groupTagColor),
                            )
                            Spacer(modifier = Modifier.width(NBookSpacing.xs))
                            Text(
                                text = uiState.groupName,
                                style = MaterialTheme.typography.titleLarge,
                                color = textTiers.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(modifier = Modifier.width(NBookSpacing.xs))
                            Icon(
                                imageVector = NBookIcons.SquarePen,
                                contentDescription = null,
                                tint = textTiers.hint,
                                modifier = Modifier.size(NBookSize.iconSmall),
                            )
                        }
                    }
                },
                actions = {
                    if (nameEdit.editing) {
                        TopBarTextButton(
                            text = stringResource(R.string.save),
                            onClick = viewModel::submitRename,
                        )
                    } else {
                        // 导出菜单：今日 / 全部（契约 §9.3.5）
                        Box {
                            TopBarIconButton(onClick = { showExportMenu = true }) {
                                Icon(
                                    imageVector = NBookIcons.Download,
                                    contentDescription = stringResource(R.string.export_menu),
                                    tint = textTiers.secondary,
                                    modifier = Modifier.size(NBookSize.icon),
                                )
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false },
                                shape = RoundedCornerShape(NBookRadius.lg),
                                containerColor = nbookPanelColor(),
                                tonalElevation = 0.dp,
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.export_today),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = nbookPanelTitleColor(),
                                        )
                                    },
                                    onClick = {
                                        showExportMenu = false
                                        lastExportMode = ExportMode.TODAY
                                        viewModel.export(ExportMode.TODAY)
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.export_all),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = nbookPanelTitleColor(),
                                        )
                                    },
                                    onClick = {
                                        showExportMenu = false
                                        lastExportMode = ExportMode.ALL
                                        viewModel.export(ExportMode.ALL)
                                    },
                                )
                            }
                        }
                        TopBarIconButton(onClick = { showDeleteGroupConfirm = true }) {
                            Icon(
                                imageVector = NBookIcons.Trash2,
                                contentDescription = stringResource(R.string.delete_group),
                                tint = textTiers.secondary,
                                modifier = Modifier.size(NBookSize.icon),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            TodoInputBar(
                onExpandAddTask = onExpandAddTask,
                draft = draft,
                onDraftChange = { value -> draft = value },
                onSend = {
                    val text = draft.trim()
                    if (text.isNotEmpty() && text.length <= TODO_MAX_LENGTH) {
                        viewModel.addTodo(text)
                        draft = ""
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!uiState.loading && uiState.todos.isEmpty()) {
                EmptyState(
                    icon = NBookIcons.CircleCheck,
                    title = stringResource(R.string.empty_todos),
                    hint = stringResource(R.string.empty_todos_hint),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = NBookSpacing.lg,
                        end = NBookSpacing.lg,
                        top = NBookSpacing.lg,
                        // 底部操作区 + 让位留白 160dp，避免最后一张卡被遮挡
                        bottom = 160.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(NBookSpacing.sm),
                ) {
                    items(items = sortedTodos, key = { todo -> todo.id }) { todo ->
                        val isCycle = todo.isCycleTask()
                        val onDate = todo.id in dayCompletions
                        SwipeRevealTodoRow(
                            todo = todo,
                            checked = if (isCycle) onDate else todo.isDone,
                            cycleTotalDays = if (isCycle) todo.cycleTotalDays() else 0,
                            timeout = isMinutesTaskTimeout(
                                todo = todo,
                                dateKey = viewModel.displayDateKey,
                                nowMillis = nowMillis,
                            ),
                            onToggle = {
                                // 先原地保留 280ms（立即划线/置灰），再移除 pending 触发沉底
                                pendingSinkIds = pendingSinkIds + todo.id
                                swipeOffsets.remove(todo.id)
                                scope.launch {
                                    if (isCycle) {
                                        viewModel.toggleCycleDone(todo.id, onDate)
                                    } else {
                                        viewModel.toggleTodo(todo.id, !todo.isDone)
                                    }
                                    delay(PENDING_SINK_MS)
                                    pendingSinkIds = pendingSinkIds - todo.id
                                }
                            },
                            onDelete = {
                                swipeOffsets.remove(todo.id)
                                viewModel.deleteTodo(todo.id, todo.content)
                            },
                            onEdit = { onOpenTask(todo.id) },
                            cycleRefreshKey = dayCompletions,
                            cycleDoneProvider = { target -> viewModel.progressDone(target) },
                            swipeOffsets = swipeOffsets,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }

    // 删除清单二次确认
    if (showDeleteGroupConfirm) {
        NBookAlertDialog(
            title = stringResource(R.string.delete_group),
            message = stringResource(R.string.delete_group_message, uiState.groupName),
            onDismissRequest = { showDeleteGroupConfirm = false },
            confirmText = stringResource(R.string.delete),
            onConfirm = {
                showDeleteGroupConfirm = false
                viewModel.deleteGroup()
            },
            dismissText = stringResource(R.string.cancel),
            danger = true,
        )
    }

    // 重命名重名二次确认
    val duplicateRename = nameEdit.duplicateName
    if (duplicateRename != null) {
        NBookAlertDialog(
            title = stringResource(R.string.duplicate_name_title),
            message = stringResource(R.string.duplicate_name_message, duplicateRename),
            onDismissRequest = viewModel::cancelDuplicateRename,
            confirmText = stringResource(R.string.save),
            onConfirm = viewModel::confirmDuplicateRename,
            dismissText = stringResource(R.string.cancel),
        )
    }

    // 导出成功：预览 Dialog（Toast 已在事件里提示）
    val previewResult = preview
    if (previewResult != null) {
        ExportPreviewDialog(
            result = previewResult,
            onDismiss = viewModel::dismissPreview,
        )
    }
}

/** 待办编辑弹窗：预填原文、最多 200 字、实时字数、空内容禁用保存。 */
@Composable
private fun TodoEditDialog(
    todo: TodoEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    var text by remember(todo.id) { mutableStateOf(todo.content) }
    val trimmed = text.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.todo_edit_title),
                style = MaterialTheme.typography.titleMedium,
                color = textTiers.title,
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { value ->
                    if (value.length <= TODO_MAX_LENGTH) text = value
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = stringResource(R.string.todo_edit_hint),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                isError = trimmed.isEmpty(),
                supportingText = {
                    Text(
                        text = stringResource(R.string.todo_edit_counter, text.length),
                        style = MaterialTheme.typography.bodySmall,
                        color = textTiers.hint,
                    )
                },
                shape = RoundedCornerShape(NBookRadius.md),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(trimmed) },
                enabled = trimmed.isNotEmpty(),
            ) {
                Text(text = stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel), color = textTiers.secondary)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

/**
 * 左滑露出删除（契约 §9.3.3）：左滑露出 80dp 操作区（#D54941 底 + 白色 Trash2 20dp + 「删除」12sp），
 * 点击操作区才删除；右滑/点击行收起；不再使用 SwipeToDismissBox 直接 dismiss。
 */
@Composable
private fun SwipeRevealTodoRow(
    todo: TodoEntity,
    checked: Boolean,
    cycleTotalDays: Int,
    timeout: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    /** 周期任务进度：刷新键（完成集合变化时重算）与区间计数提供器（避免子 composable 持有 ViewModel）。 */
    cycleRefreshKey: Any? = null,
    cycleDoneProvider: suspend (TodoEntity) -> Int = { _ -> 0 },
    /** 页级滑开位移缓存：LazyColumn 回收后滚回来仍保持滑开状态（删除/完成时由页面清 key）。 */
    swipeOffsets: MutableMap<Long, Float> = mutableMapOf(),
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    val scope = rememberCoroutineScope()
    val maxOffset = -with(LocalDensity.current) { NBookSize.swipeActionWidth.toPx() }
    val shape = RoundedCornerShape(NBookRadius.md)
    val initialOffset = swipeOffsets[todo.id] ?: 0f
    val swipeOffset = remember(todo.id) { Animatable(initialOffset) }
    // 跟手位移：onDelta 内直接累加（零协程、零调度），松手后仅一次协程做吸附
    var dragOffset by remember(todo.id) { mutableFloatStateOf(initialOffset) }
    var dragging by remember(todo.id) { mutableStateOf(false) }

    fun settle(reveal: Boolean) {
        scope.launch {
            swipeOffset.animateTo(
                targetValue = if (reveal) maxOffset else 0f,
                animationSpec = tween(durationMillis = NBookMotion.quick),
            )
            swipeOffsets[todo.id] = swipeOffset.value
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NBookSize.listItem)
            .clip(shape),
    ) {
        // 右侧删除操作区（默认被前景行盖住）
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(NBookSize.swipeActionWidth)
                .fillMaxHeight()
                .background(SemanticError)
                .clickable(onClick = onDelete),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = NBookIcons.Trash2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(NBookSize.iconSmall),
            )
            Spacer(modifier = Modifier.width(NBookSpacing.xs))
            Text(
                text = stringResource(R.string.swipe_delete),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onError,
            )
        }

        // 前景待办行：可左滑、可点击（点击文字编辑；已滑开时点击收起）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = NBookSize.listItem)
                .offset {
                    IntOffset(
                        (if (dragging) dragOffset else swipeOffset.value).roundToInt(),
                        0,
                    )
                }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        // 纯状态累加：不 launch、不调 suspend，跟手无调度延迟
                        dragOffset = (dragOffset + delta).coerceIn(maxOffset, 0f)
                    },
                    onDragStarted = {
                        dragging = true
                        dragOffset = swipeOffset.value
                    },
                    onDragStopped = {
                        dragging = false
                        scope.launch {
                            swipeOffset.snapTo(dragOffset)
                            val reveal = dragOffset <= maxOffset * NBookMotion.sweepRevealSnap
                            swipeOffset.animateTo(
                                targetValue = if (reveal) maxOffset else 0f,
                                animationSpec = tween(durationMillis = NBookMotion.quick),
                            )
                            swipeOffsets[todo.id] = swipeOffset.value
                        }
                    },
                )
                .background(MaterialTheme.colorScheme.surface)
                .clickable {
                    val current = if (dragging) dragOffset else swipeOffset.value
                    if (current != 0f) settle(reveal = false) else onEdit()
                }
                .padding(horizontal = NBookSpacing.xs, vertical = NBookSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TodoCheckbox(checked = checked, onCheckedChange = { onToggle() })
            Text(
                text = todo.content,
                style = MaterialTheme.typography.bodyLarge,
                // 完成态文字统一 #AFAFAF；删除线只在完成时出现
                color = if (checked) androidx.compose.ui.graphics.Color(0xFFAFAFAF) else textTiers.body,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = NBookSpacing.sm),
            )
            if (timeout) {
                DetailTimeoutBadge()
            }
            if (cycleTotalDays > 0) {
                DetailCycleProgress(
                    todo = todo,
                    total = cycleTotalDays,
                    refreshKey = cycleRefreshKey,
                    doneProvider = cycleDoneProvider,
                )
                Spacer(modifier = Modifier.width(NBookSpacing.xs))
            }
            TopBarIconButton(onClick = onDelete) {
                Icon(
                    imageVector = NBookIcons.Trash2,
                    contentDescription = stringResource(R.string.delete_todo),
                    tint = textTiers.hint,
                    modifier = Modifier.size(NBookSize.iconSmall),
                )
            }
        }
    }
}

/** 勾选框：未选中 22dp 圆角 6 描边 #C5C5C5；选中 CircleCheck 22dp 主色。 */
@Composable
private fun TodoCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    val borderColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else textTiers.disabled,
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "todoCheckboxBorder",
    )
    Box(
        modifier = Modifier
            .size(NBookSize.touch)
            .clip(RoundedCornerShape(NBookRadius.md))
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                imageVector = NBookIcons.CircleCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(NBookSize.checkbox),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(NBookSize.checkbox)
                    .clip(RoundedCornerShape(NBookRadius.checkbox))
                    .border(
                        width = NBookBorder.strong,
                        color = borderColor,
                        shape = RoundedCornerShape(NBookRadius.checkbox),
                    ),
            )
        }
    }
}

/** 底部输入栏：白底 + 顶部 1dp 分割线；输入框 48 高圆角 12；发送按钮 48×48。 */
@Composable
private fun TodoInputBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onExpandAddTask: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    val overLimit = draft.length > TODO_MAX_LENGTH
    val errorText: (@Composable () -> Unit)? = if (overLimit) {
        {
            Text(
                text = stringResource(R.string.todo_too_long),
                style = MaterialTheme.typography.bodySmall,
                color = textTiers.error,
            )
        }
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        HorizontalDivider(
            thickness = NBookBorder.thin,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = NBookSpacing.lg, vertical = NBookSpacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TodoInputField(
                    value = draft,
                    onValueChange = onDraftChange,
                    isError = overLimit,
                    onSend = onSend,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(NBookSpacing.sm))
                SendButton(
                    enabled = draft.isNotBlank() && !overLimit,
                    onClick = onSend,
                )
                Spacer(modifier = Modifier.width(NBookSpacing.sm))
                // 展开：进入全屏添加任务页（预选当前清单 + 今天）
                TopBarIconButton(onClick = onExpandAddTask) {
                    Icon(
                        imageVector = NBookIcons.SquarePen,
                        contentDescription = stringResource(R.string.expand_add_task),
                        tint = textTiers.secondary,
                        modifier = Modifier.size(NBookSize.icon),
                    )
                }
            }
            val errorSlot = errorText
            if (errorSlot != null) {
                Spacer(modifier = Modifier.height(NBookSpacing.xs))
                errorSlot()
            }
        }
    }
}

/** 输入框：48 高、圆角 12、1dp 描边；聚焦 1.5dp primary 描边；placeholder #8B8B8B。 */
@Composable
private fun TodoInputField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(NBookRadius.md)
    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> MaterialTheme.colorScheme.error
            focused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "inputBorderColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused || isError) NBookBorder.strong else NBookBorder.thin,
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "inputBorderWidth",
    )

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .height(NBookSize.touchLarge)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(borderWidth, borderColor, shape),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = textTiers.body),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = true,
        interactionSource = interactionSource,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = NBookSpacing.md),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.todo_input_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textTiers.hint,
                    )
                }
                innerTextField()
            }
        },
    )
}

/** 发送按钮：48×48、圆角 12、实心 primary；禁用时 surfaceVariant 底 + disabled 图标。 */
@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val textTiers = LocalNBookTextTiers.current
    val background by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "sendButtonBackground",
    )
    val iconTint by animateColorAsState(
        targetValue = if (enabled) MaterialTheme.colorScheme.onPrimary else textTiers.disabled,
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "sendButtonIcon",
    )
    Box(
        modifier = Modifier
            .size(NBookSize.touchLarge)
            .clip(RoundedCornerShape(NBookRadius.md))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = NBookIcons.Send,
            contentDescription = stringResource(R.string.send),
            tint = iconTint,
            modifier = Modifier.size(NBookSize.icon),
        )
    }
}


/** 超时 badge（分组页同款，契约 §16.4A）。 */
@Composable
private fun DetailTimeoutBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(NBookRadius.checkbox))
            .background(NBookDanger.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            text = stringResource(R.string.timeout),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
            color = NBookDanger,
            maxLines = 1,
        )
    }
}

/** 周期任务进度 n/N（分组页，契约 §16.4B）：done 用区间计数 dayDoneCountInRange，避免全量计数虚高。 */
@Composable
private fun DetailCycleProgress(
    todo: TodoEntity,
    total: Int,
    refreshKey: Any?,
    doneProvider: suspend (TodoEntity) -> Int,
) {
    val done by produceState(initialValue = 0, todo.id, total, refreshKey) {
        value = runCatching { doneProvider(todo) }.getOrDefault(0).coerceAtMost(total)
    }
    val textTiers = LocalNBookTextTiers.current
    Text(
        text = stringResource(R.string.task_progress_count, done, total),
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
        color = textTiers.secondary,
        maxLines = 1,
    )
}

/** 分组色 hex → Compose Color；解析失败回退主题主色等价灰蓝。 */
private fun parseGroupColor(hex: String): androidx.compose.ui.graphics.Color = runCatching {
    androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(androidx.compose.ui.graphics.Color(0xFF5B8FF5))

/** 周期任务判定：起止日期跨度 ≥ 1 天（契约 §16.4B）。 */
private fun TodoEntity.isCycleTask(): Boolean = runCatching {
    durationStart.isNotEmpty() && durationEnd.isNotEmpty() &&
        ChronoUnit.DAYS.between(
            LocalDate.parse(durationStart),
            LocalDate.parse(durationEnd),
        ) >= 1L
}.getOrDefault(false)

/** 周期任务总次数 = 起止日期闭区间天数。 */
private fun TodoEntity.cycleTotalDays(): Int = runCatching {
    if (!isCycleTask()) {
        0
    } else {
        (ChronoUnit.DAYS.between(
            LocalDate.parse(durationStart),
            LocalDate.parse(durationEnd),
        ) + 1L).toInt()
    }
}.getOrDefault(0)

/** 分钟任务超时判定：date + 提醒时间（缺省 23:59）+ durationMinutes < now（契约 §16.4A）。 */
private fun isMinutesTaskTimeout(todo: TodoEntity, dateKey: String, nowMillis: Long): Boolean {
    if (todo.durationMinutes <= 0 || todo.isDone) return false
    val date = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: return false
    val time = if (todo.reminderTime.length >= 5) todo.reminderTime else "23:59"
    val hour = time.substring(0, 2).toIntOrNull() ?: 23
    val minute = time.substring(3, 5).toIntOrNull() ?: 59
    val deadline = LocalDateTime.of(date, LocalTime.of(hour, minute))
        .plusMinutes(todo.durationMinutes.toLong())
    return deadline.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() < nowMillis
}
