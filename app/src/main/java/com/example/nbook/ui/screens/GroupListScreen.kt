package com.example.nbook.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.data.model.TodoOrdering
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.entity.TodoEntity
import com.example.nbook.data.model.GroupColors
import com.example.nbook.data.model.GroupSummary
import com.example.nbook.data.util.Dates
import com.example.nbook.export.ExportContent
import com.example.nbook.export.ExportGroup
import com.example.nbook.export.ExportItem
import com.example.nbook.export.ExportMode
import com.example.nbook.export.ExportPeriod
import com.example.nbook.export.ExportRequest
import com.example.nbook.export.ExportResult
import com.example.nbook.export.TodoImageExporter
import com.example.nbook.ui.components.EmptyState
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.NBookSheet
import com.example.nbook.ui.components.NBookSheetActionRow
import com.example.nbook.ui.components.TopBarIconButton
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookBorder
import com.example.nbook.ui.theme.NBookElevation
import com.example.nbook.ui.theme.NBookMotion
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookRingTrackDark
import com.example.nbook.ui.theme.NBookRingTrackLight
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.components.nbookFieldBorderColor
import com.example.nbook.ui.components.nbookPanelBodyColor
import com.example.nbook.ui.components.nbookPanelColor
import com.example.nbook.ui.theme.NBookTaskCardDark
import com.example.nbook.ui.viewmodel.CreateGroupDialogState
import com.example.nbook.ui.viewmodel.GroupListViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 勾选后延迟沉底时长（行先划线置灰，再触发重排）。 */
private const val PENDING_SINK_MS = 280L

/** 超时徽标刷新周期；页面不可见时不 tick。 */
private const val TIMEOUT_TICK_MS = 30_000L

/** 日期栏文本格式：M月d日。 */
private val DATE_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")

/**
 * 清单页（契约 §11.4 / 参考 home.png）：
 * 顶栏 48dp 居中「清单」+ 右侧日历图标；下方分组 chips（全部 / 各分组 / + 新建）；
 * 任务卡：24dp 圆形勾选 + 标题 16sp + 副标题 12sp（提醒 / 时长 / 今天）+ 分组分类 chip + 优先级 chip；
 * FAB → 全屏添加任务页；长按分组 chip 进入多选合并导出（沿用 §10.5 能力）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupListScreen(
    onOpenGroup: (Long, String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (Long, String) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    refreshTick: Int = 0,
    viewModel: GroupListViewModel = viewModel(),
) {
    val context = LocalContext.current
    val resources = context.resources
    val container = remember(context) {
        (context.applicationContext as NBookApplication).container
    }
    val darkTheme = LocalNBookDarkTheme.current
    val textTiers = LocalNBookTextTiers.current
    val createDialog by viewModel.createDialog.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()

    // 日期栏所选日期（契约 §15.1）：默认今天，rememberSaveable 保证旋转后保留
    var selectedDateKey by rememberSaveable { mutableStateOf(Dates.key()) }
    // 记录「上次已知的今天」：跨午夜后若用户还停在旧今天，自动推进到新的今天
    val lastKnownToday = remember { mutableStateOf(Dates.key()) }
    var showDatePicker by remember { mutableStateOf(false) }

    // 列表与分组计数跟随所选日期（契约 §15.2）
    val tasks by remember(selectedDateKey) {
        container.todoRepository.observeByDateAllGroups(selectedDateKey)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val dateGroups by remember(selectedDateKey) {
        container.groupRepository.observeSummaries(selectedDateKey)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    // 该日已完成记录（周期任务完成态以 completions 为准，契约 §16.4B）
    val dayCompletions by remember(selectedDateKey) {
        container.todoRepository.observeCompletionsOnDate(selectedDateKey)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val doneOnDateIds = remember(dayCompletions) { dayCompletions.map { it.todoId }.toSet() }
    // 超时判定基准时间：日期切换时初始化，页面 RESUMED 期间每 30s 推进（到点自动变红）
    var nowMillis by remember(selectedDateKey) { mutableLongStateOf(System.currentTimeMillis()) }
    // 勾选延迟沉底：已提交完成但仍在原位置停留的 todoId（280ms 后移除触发重排）
    var pendingSinkIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // 日期文案缓存：避免每次重组重新 parse（契约 §16.1-4）
    val dateLabel = remember(selectedDateKey, resources) {
        formatDateLabel(resources, selectedDateKey)
    }

    var selectedGroupId by rememberSaveable { mutableStateOf(0L) } // 0 = 全部

    // 选择态（分组多选合并导出）
    var selectionMode by remember { mutableStateOf(false) }
    var selectedGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var preview by remember { mutableStateOf<ExportResult.Success?>(null) }
    var retryExport by remember { mutableStateOf<(() -> Unit)?>(null) }

    // 分组长按操作（重命名 / 导出该清单 / 删除）
    var actionGroup by remember { mutableStateOf<GroupSummary?>(null) }
    var renameTarget by remember { mutableStateOf<GroupSummary?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GroupSummary?>(null) }

    fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    fun exitSelection() {
        selectionMode = false
        selectedGroupIds = emptySet()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val retry = retryExport
        retryExport = null
        if (granted && retry != null) retry() else toast(R.string.export_permission_denied)
    }

    /** 导出指定分组集合（合并导出 / 单组导出共用，契约 §13.1）。 */
    fun exportGroupIds(ids: Set<Long>, title: String) {
        if (ids.isEmpty()) return
        val groups = dateGroups.filter { it.groupId in ids }
        scope.launch {
            // 单组导出：外层标题已是分组名，分组小标题留空避免重复绘制（契约 §17 反馈）
            val singleGroup = groups.size == 1
            val exportGroups = groups.map { group ->
                val items = container.todoRepository.loadAllForGroup(group.groupId)
                    .map { todo ->
                        ExportItem(
                            text = todo.content,
                            done = ExportPeriod.exportDone(
                                todo.durationStart, todo.durationEnd, todo.isDone,
                            ),
                            note = todo.note,
                            subtitle = ExportPeriod.titleSuffix(todo.durationStart, todo.durationEnd),
                        )
                    }
                val heading = if (singleGroup && title == group.name) "" else group.name
                ExportGroup(title = heading, items = items)
            }
            if (exportGroups.sumOf { g -> g.items.size } == 0) {
                toast(R.string.export_no_todos)
                return@launch
            }
            val request = ExportRequest(
                title = title,
                content = ExportContent.Groups(exportGroups),
                footerText = resources.getString(R.string.export_footer),
            )
            when (val result = TodoImageExporter.export(context, request, ExportMode.MERGED)) {
                is ExportResult.Success -> {
                    preview = result
                    toast(R.string.export_saved)
                }

                ExportResult.Empty -> toast(R.string.export_no_todos)
                ExportResult.PermissionRequired -> {
                    retryExport = { exportGroupIds(ids, title) }
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }

                is ExportResult.Failure -> Toast.makeText(
                    context,
                    resources.getString(R.string.export_failed, result.message),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    /** 多选合并导出（长按「全部」chip 进入多选后使用）。 */
    fun exportSelected() {
        exportGroupIds(selectedGroupIds, resources.getString(R.string.export_title_merged))
    }

    // 底栏由根级统一渲染：选择态时隐藏
    LaunchedEffect(selectionMode) { onSelectionModeChange(selectionMode) }

    // 跨天刷新：若用户停留在「当时今天」，跟随推进到新的今天；跨天处理无条件执行（引擎幂等，历史日期也安全）
    LaunchedEffect(refreshTick) {
        val today = Dates.key()
        if (selectedDateKey == lastKnownToday.value) {
            selectedDateKey = today
        }
        lastKnownToday.value = today
        runCatching { container.carryOverEngine.applyIfNeeded() }
    }

    // 超时徽标 ticker：页面 RESUMED 时每 30s 推进 nowMillis，离开页面/切后台自动暂停
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, selectedDateKey) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            nowMillis = System.currentTimeMillis()
            while (true) {
                delay(TIMEOUT_TICK_MS)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    // 选中分组被删除时回到「全部」
    LaunchedEffect(dateGroups) {
        if (selectedGroupId != 0L && dateGroups.none { it.groupId == selectedGroupId }) {
            selectedGroupId = 0L
        }
        val existing = dateGroups.map { it.groupId }.toSet()
        if (selectedGroupIds.isNotEmpty()) {
            selectedGroupIds = selectedGroupIds intersect existing
            if (selectedGroupIds.isEmpty()) selectionMode = false
        }
    }

    val groupIds = dateGroups.map { it.groupId }
    val visibleTasks = if (selectedGroupId == 0L) {
        tasks
    } else {
        tasks.filter { todo -> todo.groupId == selectedGroupId }
    }
    // 展示排序（契约：data 层 TodoOrdering）：有效完成态沉底（周期任务取 completedIds）→ priority 降序 → createdAt 升序
    // remember 缓存，避免每次重组重复排序；items 的 key 仍是 todo.id
    val sortedTasks = remember(visibleTasks, doneOnDateIds, pendingSinkIds) {
        TodoOrdering.sortedForDisplay(visibleTasks, doneOnDateIds, pendingSinkIds)
    }
    val defaultAddGroupId = when {
        selectedGroupId != 0L -> selectedGroupId
        groupIds.isNotEmpty() -> groupIds.first()
        else -> -1L
    }
    val allGroupsSelected = groupIds.isNotEmpty() && selectedGroupIds.size == groupIds.size

    // 选择态切换时内容底部 padding 平滑过渡（184↔16 类硬跳）
    val listBottomPadding by animateDpAsState(
        targetValue = if (selectionMode) NBookSpacing.lg else NBookSize.listFabClearance,
        animationSpec = tween(durationMillis = NBookMotion.quick),
        label = "listBottomPadding",
    )
    // 删除撤销 Snackbar（本页脚手架内承载，不改全局导航）
    val snackbarHostState = remember { SnackbarHostState() }
    // 滚动位置跨日期切换保留（不随 selectedDateKey 重置）
    val listState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            // 选择态切换：标题/日期栏做短 Crossfade，避免内容顶部 padding 硬跳
            Crossfade(targetState = selectionMode, label = "listTopBar") { selecting ->
                Column(modifier = Modifier.animateContentSize()) {
                    if (selecting) {
                        ListTopBar(
                            title = stringResource(R.string.selection_title, selectedGroupIds.size),
                            onClose = { exitSelection() },
                            actions = {},
                        )
                    } else {
                        ListTopBar(
                            title = stringResource(R.string.group_list_title),
                            actions = {
                                TopBarIconButton(onClick = onOpenCalendar) {
                                    Icon(
                                        imageVector = NBookIcons.CalendarDays,
                                        contentDescription = stringResource(R.string.open_calendar),
                                        tint = textTiers.title,
                                        modifier = Modifier.size(NBookSize.icon),
                                    )
                                }
                            },
                        )
                        // 日期栏（契约 §15.1）：仅非选择态显示
                        ListDateBar(
                            dateKey = selectedDateKey,
                            dateLabel = dateLabel,
                            onPrevious = {
                                selectedDateKey = runCatching {
                                    Dates.key(Dates.parse(selectedDateKey).minusDays(1))
                                }.getOrDefault(selectedDateKey)
                            },
                            onNext = {
                                selectedDateKey = runCatching {
                                    Dates.key(Dates.parse(selectedDateKey).plusDays(1))
                                }.getOrDefault(selectedDateKey)
                            },
                            onPick = { showDatePicker = true },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                GroupChipsRow(
                    groups = dateGroups,
                    selectedGroupId = selectedGroupId,
                    onOpenGroup = { id -> onOpenGroup(id, selectedDateKey) },
                    selectionMode = selectionMode,
                    selectedGroupIds = selectedGroupIds,
                    onSelectGroup = { id -> selectedGroupId = id },
                    onToggleSelection = { id ->
                        if (!selectionMode) selectionMode = true
                        selectedGroupIds = if (id in selectedGroupIds) {
                            selectedGroupIds - id
                        } else {
                            selectedGroupIds + id
                        }
                        if (selectedGroupIds.isEmpty()) selectionMode = false
                    },
                    onLongPressAll = {
                        // 长按「全部」进入多选合并导出（契约 §13.1）
                        if (!selectionMode) {
                            selectionMode = true
                            selectedGroupIds = emptySet()
                        }
                    },
                    onOpenGroupActions = { group -> actionGroup = group },
                    onAddGroup = viewModel::openCreateDialog,
                )
                if (visibleTasks.isEmpty()) {
                    EmptyState(
                        icon = NBookIcons.ListTodo,
                        title = stringResource(R.string.empty_todos_day),
                        hint = stringResource(R.string.empty_todos_hint),
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = NBookSpacing.lg,
                            end = NBookSpacing.lg,
                            top = NBookSpacing.sm,
                            // 滚到底时最后一张卡要完全露出 FAB；选择态平滑收窄
                            bottom = listBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(NBookSpacing.sm),
                    ) {
                        items(items = sortedTasks, key = { todo -> todo.id }) { todo ->
                            // 所属分组的解析色（契约 §21.2）：未设置按创建顺序取调色板
                            val groupSummary = dateGroups.firstOrNull { it.groupId == todo.groupId }
                            val groupIndex = groupIds.indexOf(todo.groupId).coerceAtLeast(0)
                            val onDate = todo.id in doneOnDateIds
                            TaskRow(
                                todo = todo,
                                groupName = groupSummary?.name ?: "",
                                groupColor = groupSummary?.let { summary ->
                                    parseGroupColorHex(GroupColors.resolve(summary.color, groupIndex))
                                },
                                cardColor = if (darkTheme) NBookTaskCardDark else MaterialTheme.colorScheme.surface,
                                checked = if (todo.isCycleTask()) onDate else todo.isDone,
                                timeout = isMinutesTaskTimeout(todo, selectedDateKey, nowMillis),
                                onToggle = {
                                    // 先原地保留 280ms（立即划线/置灰），再移除 pending 标记触发沉底
                                    pendingSinkIds = pendingSinkIds + todo.id
                                    scope.launch {
                                        if (todo.isCycleTask()) {
                                            // 周期任务：当天可打勾/取消（契约 §16.4B）
                                            if (onDate) {
                                                container.todoRepository.unmarkDayDone(
                                                    todo.id,
                                                    selectedDateKey,
                                                )
                                            } else {
                                                container.todoRepository.markDayDone(
                                                    todo.id,
                                                    selectedDateKey,
                                                )
                                            }
                                        } else {
                                            container.todoRepository.setDone(todo.id, !todo.isDone)
                                        }
                                        delay(PENDING_SINK_MS)
                                        pendingSinkIds = pendingSinkIds - todo.id
                                    }
                                },
                                onClick = { onOpenTask(todo.id) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }

            if (!selectionMode) {
                FloatingActionButton(
                    onClick = { onAddTask(defaultAddGroupId, selectedDateKey) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = NBookSpacing.lg,
                            bottom = NBookSize.navCanvasHeight + NBookSize.navBottomOffset + NBookSpacing.lg,
                        )
                        .size(NBookSize.fab),
                    shape = RoundedCornerShape(NBookRadius.lg),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = NBookElevation.fab,
                        pressedElevation = NBookElevation.fab,
                    ),
                ) {
                    Icon(
                        imageVector = NBookIcons.Plus,
                        contentDescription = stringResource(R.string.add_task),
                        modifier = Modifier.size(NBookSize.icon),
                    )
                }
            } else {
                // 长按多选操作条：统一弹层风格面板（契约 §12.1）
                SelectionActionBar(
                    allSelected = allGroupsSelected,
                    canExport = selectedGroupIds.isNotEmpty(),
                    onToggleAll = {
                        selectedGroupIds = if (allGroupsSelected) emptySet() else groupIds.toSet()
                    },
                    onExport = { exportSelected() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = NBookSpacing.lg,
                            end = NBookSpacing.lg,
                            bottom = NBookSize.navBottomOffset + NBookSpacing.md,
                        ),
                )
            }
        }
    }

    if (createDialog.visible) {
        CreateGroupDialog(
            state = createDialog,
            onNameChange = viewModel::onNameChange,
            onConfirm = viewModel::submitCreate,
            onDismiss = viewModel::dismissCreateDialog,
        )
    }

    val duplicateName = createDialog.duplicateName
    if (duplicateName != null) {
        NBookAlertDialog(
            title = stringResource(R.string.duplicate_name_title),
            message = stringResource(R.string.duplicate_name_message, duplicateName),
            onDismissRequest = viewModel::cancelDuplicateCreate,
            confirmText = stringResource(R.string.save),
            onConfirm = viewModel::confirmDuplicateCreate,
            dismissText = stringResource(R.string.cancel),
        )
    }

    val previewResult = preview
    if (previewResult != null) {
        ExportPreviewDialog(result = previewResult, onDismiss = { preview = null })
    }

    // 长按分组 chip：底部操作弹层（重命名 / 导出该清单 / 删除清单，契约 §13.1）
    val actionTarget = actionGroup
    if (actionTarget != null) {
        NBookSheet(
            onDismissRequest = { actionGroup = null },
            title = actionTarget.name,
        ) {
            NBookSheetActionRow(
                label = stringResource(R.string.rename_group),
                onClick = {
                    renameDraft = actionTarget.name
                    renameTarget = actionTarget
                    actionGroup = null
                },
            )
            NBookSheetActionRow(
                label = stringResource(R.string.export_group),
                onClick = {
                    actionGroup = null
                    exportGroupIds(setOf(actionTarget.groupId), actionTarget.name)
                },
            )
            NBookSheetActionRow(
                label = stringResource(R.string.delete_group),
                danger = true,
                onClick = {
                    deleteTarget = actionTarget
                    actionGroup = null
                },
            )
        }
    }

    // 重命名清单
    val renameTargetGroup = renameTarget
    if (renameTargetGroup != null) {
        NBookAlertDialog(
            title = stringResource(R.string.rename_group),
            onDismissRequest = { renameTarget = null },
            confirmText = stringResource(R.string.save),
            onConfirm = {
                val name = renameDraft.trim()
                if (name.isNotEmpty()) {
                    scope.launch {
                        container.groupRepository.rename(renameTargetGroup.groupId, name)
                        toast(R.string.group_renamed)
                    }
                }
                renameTarget = null
            },
            dismissText = stringResource(R.string.cancel),
            body = {
                val fieldShape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(fieldShape)
                        .border(1.dp, nbookFieldBorderColor(), fieldShape)
                        .padding(NBookSpacing.md),
                ) {
                    if (renameDraft.isEmpty()) {
                        Text(
                            text = stringResource(R.string.group_name_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textTiers.hint,
                        )
                    }
                    BasicTextField(
                        value = renameDraft,
                        onValueChange = { input -> renameDraft = input.take(20) },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = textTiers.title,
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    )
                }
            },
        )
    }

    // 删除清单二次确认
    val deleteTargetGroup = deleteTarget
    if (deleteTargetGroup != null) {
        NBookAlertDialog(
            title = stringResource(R.string.delete_group),
            message = stringResource(R.string.delete_group_message, deleteTargetGroup.name),
            onDismissRequest = { deleteTarget = null },
            confirmText = stringResource(R.string.delete),
            onConfirm = {
                val id = deleteTargetGroup.groupId
                deleteTarget = null
                if (selectedGroupId == id) selectedGroupId = 0L
                selectedGroupIds = selectedGroupIds - id
                scope.launch {
                    container.groupRepository.delete(id)
                    toast(R.string.group_deleted)
                }
            },
            dismissText = stringResource(R.string.cancel),
            danger = true,
        )
    }

    // 日期栏点击：M3 DatePickerDialog 选任意日（契约 §15.1）
    if (showDatePicker) {
        val initialMillis = runCatching {
            Dates.parse(selectedDateKey).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val dateState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        selectedDateKey = Dates.key(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                        )
                    }
                    showDatePicker = false
                }) {
                    Text(text = stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = textTiers.secondary,
                    )
                }
            },
        ) {
            DatePicker(state = dateState, title = null, headline = null)
        }
    }
}

/** 日期栏：40dp，左 ChevronLeft / 中间日期文本（可点选任意日）/ 右 ChevronRight（契约 §15.1）。 */
@Composable
private fun ListDateBar(
    dateKey: String,
    dateLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPick: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateChevron(icon = NBookIcons.ChevronLeft, description = stringResource(R.string.yesterday), onClick = onPrevious)
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.bodyLarge,
            color = textTiers.title,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(NBookRadius.md))
                .clickable(onClick = onPick)
                .padding(vertical = NBookSpacing.xs),
        )
        DateChevron(icon = NBookIcons.ChevronRight, description = stringResource(R.string.task_tomorrow), onClick = onNext)
    }
}

@Composable
private fun DateChevron(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(NBookRadius.md))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = LocalNBookTextTiers.current.secondary,
            modifier = Modifier.size(NBookSize.iconSmall),
        )
    }
}

/** 日期文案：今天 / 昨天 / 明天 / M月d日 周X（契约 §15.1）。非 Compose，可由 remember 缓存。 */
private fun formatDateLabel(resources: android.content.res.Resources, dateKey: String): String {
    val date = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: return dateKey
    val today = Dates.today()
    return when (date) {
        today -> resources.getString(R.string.task_today)
        today.minusDays(1) -> resources.getString(R.string.yesterday)
        today.plusDays(1) -> resources.getString(R.string.task_tomorrow)
        else -> {
            val weekdayRes = when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> R.string.weekday_monday
                DayOfWeek.TUESDAY -> R.string.weekday_tuesday
                DayOfWeek.WEDNESDAY -> R.string.weekday_wednesday
                DayOfWeek.THURSDAY -> R.string.weekday_thursday
                DayOfWeek.FRIDAY -> R.string.weekday_friday
                DayOfWeek.SATURDAY -> R.string.weekday_saturday
                DayOfWeek.SUNDAY -> R.string.weekday_sunday
            }
            "${DATE_DAY_FORMATTER.format(date)} ${resources.getString(weekdayRes)}"
        }
    }
}

/** 顶部栏：48dp，左侧 X（选择态）可选，标题居中 20sp，右侧动作。 */
@Composable
private fun ListTopBar(
    title: String,
    onClose: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(NBookSize.topBar)
            .padding(start = NBookSpacing.sm, end = NBookSpacing.xs),
    ) {
        if (onClose != null) {
            TopBarIconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    imageVector = NBookIcons.X,
                    contentDescription = stringResource(R.string.close),
                    tint = textTiers.title,
                    modifier = Modifier.size(NBookSize.icon),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = textTiers.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** 分组色 hex → Compose Color；解析失败/空串返回 null（调用处回退主题主色）。 */
private fun parseGroupColorHex(hex: String): androidx.compose.ui.graphics.Color? = runCatching {
    androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))
}.getOrNull()

/** 分组 chips：全部 / 各分组 / + 新建；长按进入多选导出。 */
@Composable
private fun GroupChipsRow(
    groups: List<com.example.nbook.data.model.GroupSummary>,
    selectedGroupId: Long,
    onOpenGroup: (Long) -> Unit,
    selectionMode: Boolean,
    selectedGroupIds: Set<Long>,
    onSelectGroup: (Long) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onLongPressAll: () -> Unit,
    onOpenGroupActions: (GroupSummary) -> Unit,
    onAddGroup: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NBookSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(NBookSpacing.sm),
        contentPadding = PaddingValues(vertical = NBookSpacing.sm),
    ) {
        item(key = "all") {
            GroupChipButton(
                text = stringResource(R.string.all_groups),
                selected = !selectionMode && selectedGroupId == 0L,
                onClick = { if (!selectionMode) onSelectGroup(0L) },
                onLongClick = onLongPressAll,
            )
        }
        itemsIndexed(items = groups, key = { _, group -> "group-${group.groupId}" }) { index, group ->
            // 分组解析色（契约 §21.2）：未设置按创建顺序取调色板
            // hex → Color（失败为 null，chip 内部回退主题主色）
            val accent = parseGroupColorHex(GroupColors.resolve(group.color, index))
            if (selectionMode) {
                GroupChipButton(
                    text = group.name,
                    selected = group.groupId in selectedGroupIds,
                    onClick = { onToggleSelection(group.groupId) },
                    onLongClick = null,
                    accent = accent,
                )
            } else {
                GroupChipButton(
                    text = group.name,
                    selected = selectedGroupId == group.groupId,
                    accent = accent,
                    onClick = {
                        // 已选中时再次点击进入该清单详情（重命名 / 删除 / 导出入口）
                        if (selectedGroupId == group.groupId) {
                            onOpenGroup(group.groupId)
                        } else {
                            onSelectGroup(group.groupId)
                        }
                    },
                    onLongClick = { onOpenGroupActions(group) },
                )
            }
        }
        item(key = "add") {
            Box(
                modifier = Modifier
                    .height(NBookSize.chipHeight + NBookSpacing.sm)
                    .clip(RoundedCornerShape(NBookRadius.lg))
                    .clickable(onClick = onAddGroup)
                    .padding(horizontal = NBookSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NBookIcons.Plus,
                    contentDescription = stringResource(R.string.new_group),
                    tint = textTiers.secondary,
                    modifier = Modifier.size(NBookSize.iconSmall),
                )
            }
        }
    }
}

/** 分组 chip 按钮：选中 = 主色填充白字；长按进入多选。 */
@Composable
private fun GroupChipButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    /** 分组解析色；null = 「全部」chip，保持主题主色（契约 §21.2）。 */
    accent: androidx.compose.ui.graphics.Color? = null,
) {
    val textTiers = LocalNBookTextTiers.current
    val background by animateColorAsState(
        targetValue = when {
            selected && accent != null -> accent
            accent != null -> accent.copy(alpha = 0.18f)
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(NBookMotion.quick),
        label = "groupChipBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected && accent != null -> androidx.compose.ui.graphics.Color.White
            accent != null -> accent
            selected -> MaterialTheme.colorScheme.onPrimary
            else -> textTiers.secondary
        },
        animationSpec = tween(NBookMotion.quick),
        label = "groupChipContent",
    )
    Box(
        modifier = Modifier
            .height(NBookSize.chipHeight + NBookSpacing.sm)
            .clip(RoundedCornerShape(NBookRadius.lg))
            .background(background)
            .pointerInput(onLongClick) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick?.invoke() },
                )
            }
            .padding(horizontal = NBookSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 任务卡：24dp 圆形勾选 + 标题 16sp + 副标题 12sp + 分组 chip（+ 优先级 chip）。 */
@Composable
private fun TaskRow(
    todo: TodoEntity,
    groupName: String,
    /** 所属分组解析色；null → 回退主题主色。 */
    groupColor: androidx.compose.ui.graphics.Color?,
    cardColor: androidx.compose.ui.graphics.Color,
    checked: Boolean,
    timeout: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    val shape = RoundedCornerShape(NBookRadius.md)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardColor)
            // 契约 §16.1-3：任务卡不用 elevation/shadow，用背景 + 边框区分
            .border(1.dp, textTiers.divider.copy(alpha = 0.45f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.lg, vertical = NBookSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(NBookSize.checkCircle)
                .clip(CircleShape)
                .background(
                    if (checked) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                )
                .border(
                    width = if (checked) 0.dp else NBookBorder.strong,
                    color = if (checked) androidx.compose.ui.graphics.Color.Transparent else textTiers.disabled,
                    shape = CircleShape,
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = NBookIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(NBookSize.checkIcon),
                )
            }
        }
        Spacer(modifier = Modifier.width(NBookSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = todo.content,
                    style = MaterialTheme.typography.bodyLarge,
                    // 完成态文字统一 #AFAFAF；删除线只在完成时出现
                    color = if (checked) androidx.compose.ui.graphics.Color(0xFFAFAFAF) else textTiers.title,
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(NBookSpacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = taskSubtitle(todo),
                    style = MaterialTheme.typography.bodySmall,
                    color = textTiers.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (timeout) {
                    Spacer(modifier = Modifier.width(NBookSpacing.xs))
                    TimeoutBadge()
                }
            }
        }
        Spacer(modifier = Modifier.width(NBookSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NBookSpacing.xs),
        ) {
            if (groupName.isNotEmpty()) {
                val color = groupColor ?: MaterialTheme.colorScheme.primary
                if (todo.isCycleTask()) {
                    // 契约 §17B：环形进度包住学科标签，环下显示 n/N
                    CycleRingGroupChip(
                        todo = todo,
                        label = groupName,
                        color = color,
                        refreshKey = checked,
                    )
                } else {
                    TaskChip(text = groupName, color = color)
                }
            }
            if (todo.priority > 0) {
                TaskChip(text = priorityText(todo.priority), color = priorityColor(todo.priority))
            }
        }
    }
}

/** 超时 badge：分钟任务超过截止时刻后显示红色「超时」（契约 §16.4A）。 */
@Composable
private fun TimeoutBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(NBookRadius.checkbox))
            .background(NBookDanger.copy(alpha = 0.16f))
            .padding(horizontal = NBookSpacing.xs, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.timeout),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
            color = NBookDanger,
            maxLines = 1,
        )
    }
}

/**
 * 周期任务环形进度（契约 §17B / 反馈修正）：环直径 = max(标签宽, 标签高) + 12dp，随标签自适应，
 * 上限 72dp（超出则标签字号降到 11sp）；2dp 描边、底环保留完整一圈，主色进度弧从 12 点顺时针扫过 n/N；
 * 标签文字在环中心（淡色圆角 4dp 底、12sp），「n/N」在环下 10sp #AFAFAF。
 */
@Composable
private fun CycleRingGroupChip(
    todo: TodoEntity,
    label: String,
    color: androidx.compose.ui.graphics.Color,
    refreshKey: Any? = null,
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as NBookApplication).container
    }
    val total = todo.cycleTotalDays()
    // 区间内完成次数（dayDoneCountInRange），避免全量计数虚高；refreshKey 变化（勾选态）时重算
    val done by produceState(initialValue = 0, todo.id, total, refreshKey) {
        value = if (total > 0) {
            runCatching {
                container.todoRepository.dayDoneCountInRange(
                    todo.id,
                    todo.durationStart,
                    todo.durationEnd,
                )
            }.getOrDefault(0).coerceAtMost(total)
        } else {
            0
        }
    }
    val fraction = if (total > 0) done.toFloat() / total else 0f
    val dark = LocalNBookDarkTheme.current
    val track = if (dark) NBookRingTrackDark else NBookRingTrackLight
    val primary = MaterialTheme.colorScheme.primary

    // 量文本算环直径：直径 = max(标签宽, 标签高) + 12dp，上限 RING_MAX_DIAMETER（超出降 11sp）
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val bodyStyle = MaterialTheme.typography.bodySmall
    val labelPadH = 4.dp
    val labelPadV = 1.dp
    fun measureDiameter(fontSp: TextUnit): Dp {
        val result = textMeasurer.measure(
            text = label,
            style = bodyStyle.copy(fontSize = fontSp),
            maxLines = 1,
            softWrap = false,
        )
        val textW = with(density) { result.size.width.toDp() }
        val textH = with(density) { result.size.height.toDp() }
        val labelW = textW + labelPadH * 2
        val labelH = maxOf(textH + labelPadV * 2, NBookSize.chipHeight)
        return maxOf(labelW, labelH) + RING_LABEL_GAP
    }
    val (labelFontSize, ringDiameter) = remember(label, bodyStyle) {
        val d12 = measureDiameter(12.sp)
        if (d12 <= RING_MAX_DIAMETER) {
            12.sp to d12
        } else {
            // 长标签：字号降到 11sp，仍受上限约束
            11.sp to minOf(measureDiameter(11.sp), RING_MAX_DIAMETER)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(ringDiameter),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = RING_STROKE.toPx()
                val diameter = size.minDimension - stroke
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                // 底环
                drawArc(
                    color = track,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(diameter, diameter),
                    style = Stroke(width = stroke),
                )
                // 主色进度弧：从 12 点顺时针
                if (fraction > 0f) {
                    drawArc(
                        color = primary,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            // 标签：淡色圆角 4dp 底，文字完整落在环内（不省略）
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(color.copy(alpha = 0.14f))
                    .padding(horizontal = labelPadH, vertical = labelPadV),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = bodyStyle.copy(fontSize = labelFontSize),
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
        if (total > 0) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.task_progress_count, done, total),
                style = bodyStyle.copy(fontSize = 10.sp),
                // 契约 §17B：n/N 用 #AFAFAF
                color = androidx.compose.ui.graphics.Color(0xFFAFAFAF),
                maxLines = 1,
            )
        }
    }
}

/** 环形进度尺寸（契约 §17B / 反馈修正）：标签外 12dp 留给 2dp 描边与间隙，直径上限 72dp。 */
private val RING_LABEL_GAP = 12.dp
private val RING_MAX_DIAMETER = 72.dp
private val RING_STROKE = 2.dp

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

/** 副标题：有提醒 →「提醒 16:45」；有持续时间 →「25 分钟」；否则「今天」。 */
@Composable
private fun taskSubtitle(todo: TodoEntity): String = when {
    todo.reminderTime.isNotEmpty() -> stringResource(R.string.task_reminder_prefix, todo.reminderTime)
    todo.durationMinutes > 0 -> stringResource(R.string.task_duration_value, todo.durationMinutes)
    else -> stringResource(R.string.task_today)
}

@Composable
private fun priorityText(priority: Int): String = when (priority) {
    1 -> stringResource(R.string.priority_low)
    2 -> stringResource(R.string.priority_medium)
    3 -> stringResource(R.string.priority_high)
    else -> stringResource(R.string.priority_default)
}

private fun priorityColor(priority: Int): androidx.compose.ui.graphics.Color = when (priority) {
    1 -> androidx.compose.ui.graphics.Color(0xFF2BA471)
    2 -> androidx.compose.ui.graphics.Color(0xFFFFA500)
    else -> androidx.compose.ui.graphics.Color(0xFFFF4949)
}

/** 小 chip：14% 分类色底 + 分类色 12sp 文字（高 22dp、圆角 6dp）。 */
@Composable
private fun TaskChip(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .height(NBookSize.chipHeight)
            .clip(RoundedCornerShape(NBookRadius.checkbox))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = NBookSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 新建清单弹窗：1-20 字校验。 */
@Composable
private fun CreateGroupDialog(
    state: CreateGroupDialogState,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    val errorRes = state.errorRes
    val fieldShape = RoundedCornerShape(8.dp)

    NBookAlertDialog(
        title = stringResource(R.string.new_group),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = onConfirm,
        dismissText = stringResource(R.string.cancel),
        body = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(fieldShape)
                    .border(1.dp, textTiers.divider, fieldShape)
                    .padding(NBookSpacing.md),
            ) {
                if (state.name.isEmpty()) {
                    Text(
                        text = stringResource(R.string.group_name_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textTiers.hint,
                    )
                }
                BasicTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = textTiers.title),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
            if (errorRes != null) {
                Spacer(modifier = Modifier.height(NBookSpacing.xs))
                Text(
                    text = stringResource(errorRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = textTiers.error,
                )
            }
        },
    )
}

/** 多选操作条：面板 #313132（浅色 #FFFFFF）/ 圆角 16 / 主色导出按钮（契约 §12.1）。 */
@Composable
private fun SelectionActionBar(
    allSelected: Boolean,
    canExport: Boolean,
    onToggleAll: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(NBookRadius.lg))
            .background(nbookPanelColor())
            .padding(horizontal = NBookSpacing.lg, vertical = NBookSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NBookSpacing.xs),
    ) {
        TextButton(onClick = onToggleAll) {
            Text(
                text = stringResource(
                    if (allSelected) R.string.deselect_all else R.string.select_all,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = nbookPanelBodyColor(),
            )
        }
        TextButton(onClick = onExport, enabled = canExport) {
            Text(
                text = stringResource(R.string.export),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                ),
                color = if (canExport) {
                    MaterialTheme.colorScheme.primary
                } else {
                    nbookPanelBodyColor()
                },
            )
        }
    }
}
