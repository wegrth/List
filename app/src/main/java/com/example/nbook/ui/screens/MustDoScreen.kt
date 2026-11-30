package com.example.nbook.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.R
import com.example.nbook.data.util.Dates
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.NBookSheet
import com.example.nbook.ui.components.NBookTab
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.DayEntry
import com.example.nbook.ui.viewmodel.DayEntryKind
import com.example.nbook.ui.viewmodel.MUST_DO_CONTENT_MAX_LENGTH
import com.example.nbook.ui.viewmodel.MonthCell
import com.example.nbook.ui.viewmodel.MustDoViewModel
import java.util.Locale
import kotlinx.coroutines.flow.first

// ---- 色彩（契约 §18.3 + 第十三轮返工 §B）----
private val PERIODIC_PURPLE = Color(0xFF8687E7)
private val DONE_GREY = Color(0xFFAFAFAF)
private val MUST_DO_ORANGE = Color(0xFFFFA500)
private val WEEKEND_DARK = Color(0xFF161616)
private val WEEKEND_LIGHT = Color(0xFFFAFAFA)
private val DIVIDER_DARK = Color(0xFF2A2A2A)
private val DIVIDER_LIGHT = Color(0xFFEEEEEE)
private val WEEKDAY_HEADER_WEEKEND = Color(0xFF8A8A8A)

/** 格内最多显示条目数（严格 3 条 + 「+n」）。 */
private const val CELL_MAX_ENTRIES = 3

/** 缩放范围（契约 §18.2：0.5x–3x）与默认缩放。 */
private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 3f
private const val INITIAL_SCALE = 1f

/** 表格尺寸（固定列宽 120dp × 7 = 840dp，1x 约一屏 2.7 列，整表可缩放拖动查看）。 */
private val CELL_WIDTH = 120.dp
private val GRID_WIDTH = 840.dp // 7 × 120dp，大于手机屏宽
private val ROW_HEIGHT = 117.dp
private val HEADER_HEIGHT = 36.dp
private val GRID_HEIGHT = 738.dp // 星期头 36 + 6 × 行高 117

/** 8pt 体系尺寸。 */
private val PAGE_H_PADDING = 12.dp
private val PAGE_TOP_SPACE = 16.dp
private val BOTTOM_BAR_SPACE = 118.dp
private val MONTH_ROW_HEIGHT = 48.dp
private val MONTH_TOUCH = 40.dp
private val CELL_PADDING = 6.dp
private val ENTRY_HEIGHT = 22.dp
private val ENTRY_GAP = 3.dp
private val ENTRY_RADIUS = 4.dp
private val TODAY_CIRCLE = 20.dp

/** 星期头顺序：周日起（日 一 二 三 四 五 六）。 */
private val WEEKDAY_HEADER_RES = listOf(
    R.string.calendar_week_sun,
    R.string.calendar_week_mon,
    R.string.calendar_week_tue,
    R.string.calendar_week_wed,
    R.string.calendar_week_thu,
    R.string.calendar_week_fri,
    R.string.calendar_week_sat,
)

/** 必做项可选星期：周一..周五（weekday 1..5，契约 §10.2）。 */
private val MUST_DO_WEEKDAYS = listOf(1, 2, 3, 4, 5)
private val MUST_DO_WEEKDAY_RES = listOf(
    R.string.calendar_week_mon,
    R.string.calendar_week_tue,
    R.string.calendar_week_wed,
    R.string.calendar_week_thu,
    R.string.calendar_week_fri,
)

/** 时间选择弹窗的发起方。 */
private enum class TimePickerTarget { NONE, EDIT, ADD }

/**
 * 必做星页（契约 §18 + 返工二）：
 * 表格直接铺在页面底色上（无卡片外壳），固定列宽 120dp × 7 列（840dp，超屏宽），
 * 整表在可缩放/平移容器里查看（0.5x–3x，进入 1.0x 聚焦今天，双击复位）；
 * 顶栏 [今天][+]：今天回当月并聚焦，+ 新建每周必做；
 * 点格子开当天只读列表浮层（任务可进详情），长按橙色必做项进编辑。
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MustDoScreen(
    tabs: List<NBookTab>,
    onTabSelected: (NBookTab) -> Unit,
    onOpenTask: (Long) -> Unit = {},
    refreshTick: Int = 0,
    viewModel: MustDoViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    val addState by viewModel.addState.collectAsStateWithLifecycle()
    // 跨天刷新：refreshTick 变化时更新今天（月份内含今天则保持月份并重新聚焦）
    LaunchedEffect(refreshTick) { viewModel.refreshToday() }
    var selectedCell by remember { mutableStateOf<MonthCell?>(null) }
    var timePickerTarget by remember { mutableStateOf(TimePickerTarget.NONE) }
    var focusTick by remember { mutableStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MustDoTopBar(
                onToday = {
                    viewModel.goToday()
                    focusTick++
                },
                onAdd = viewModel::openAddDialog,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Spacer(modifier = Modifier.height(PAGE_TOP_SPACE))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = PAGE_H_PADDING),
            ) {
                MonthRow(
                    year = uiState.year,
                    month = uiState.month,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                )
                ZoomableMonthTable(
                    modifier = Modifier.weight(1f),
                    cells = uiState.cells,
                    monthKey = "${uiState.year}-${uiState.month}",
                    focusTodayKey = if (uiState.todayInMonth) uiState.todayKey else null,
                    focusTick = focusTick,
                    todayColumn = if (uiState.todayInMonth) {
                        runCatching { Dates.parse(uiState.todayKey).dayOfWeek.value % 7 }.getOrNull()
                    } else {
                        null
                    },
                    onCellClick = { cell -> selectedCell = cell },
                    onMustDoLongPress = viewModel::openEditDialog,
                )
            }
            Spacer(modifier = Modifier.height(BOTTOM_BAR_SPACE)) // 底栏留白（根级导航栏浮于内容之上）
        }
    }

    // ---- 当天任务列表浮层（只读，可点进任务详情；橙色必做项点击进编辑）----
    selectedCell?.let { cell ->
        DayTasksSheet(
            cell = cell,
            onDismiss = { selectedCell = null },
            onOpenTask = { todoId ->
                selectedCell = null
                onOpenTask(todoId)
            },
            onEditMustDo = { id ->
                selectedCell = null
                viewModel.openEditDialog(id)
            },
        )
    }

    // ---- 编辑 / 新建必做项弹窗 ----
    if (editState.visible) {
        MustDoEditorDialog(
            title = stringResource(R.string.mustdo_edit_title),
            content = editState.content,
            weekday = editState.weekday,
            hour = editState.hour,
            minute = editState.minute,
            error = editState.error,
            onContentChange = viewModel::onEditContentChange,
            onWeekdayChange = viewModel::onEditWeekdayChange,
            onTimeClick = { timePickerTarget = TimePickerTarget.EDIT },
            onConfirm = viewModel::confirmEdit,
            onDelete = viewModel::deleteEditing,
            onDismiss = viewModel::dismissEditDialog,
        )
    }
    if (addState.visible) {
        MustDoEditorDialog(
            title = stringResource(R.string.mustdo_add_title),
            content = addState.content,
            weekday = addState.weekday,
            hour = addState.hour,
            minute = addState.minute,
            error = addState.error,
            onContentChange = viewModel::onAddContentChange,
            onWeekdayChange = viewModel::onAddWeekdayChange,
            onTimeClick = { timePickerTarget = TimePickerTarget.ADD },
            onConfirm = viewModel::confirmAdd,
            onDelete = null,
            onDismiss = viewModel::dismissAddDialog,
        )
    }

    // ---- 时间选择弹窗 ----
    when (timePickerTarget) {
        TimePickerTarget.EDIT -> MustDoTimePickerDialog(
            hour = editState.hour,
            minute = editState.minute,
            onConfirm = { hour, minute ->
                viewModel.onEditTimeChange(hour, minute)
                timePickerTarget = TimePickerTarget.NONE
            },
            onDismiss = { timePickerTarget = TimePickerTarget.NONE },
        )
        TimePickerTarget.ADD -> MustDoTimePickerDialog(
            hour = addState.hour,
            minute = addState.minute,
            onConfirm = { hour, minute ->
                viewModel.onAddTimeChange(hour, minute)
                timePickerTarget = TimePickerTarget.NONE
            },
            onDismiss = { timePickerTarget = TimePickerTarget.NONE },
        )
        TimePickerTarget.NONE -> Unit
    }
}

/** 顶栏：居中「必做星」+ 右侧 [今天][+]（契约 §18.2 + 返工二 B）。 */
@Composable
private fun MustDoTopBar(onToday: () -> Unit, onAdd: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(NBookSize.topBar)
            .padding(horizontal = NBookSpacing.sm),
    ) {
        Text(
            text = stringResource(R.string.mustdo_title),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onToday) {
                Text(
                    text = stringResource(R.string.mustdo_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onAdd,
                modifier = Modifier.size(NBookSize.touchLarge),
            ) {
                Icon(
                    imageVector = NBookIcons.Plus,
                    contentDescription = stringResource(R.string.mustdo_add_title),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(NBookSize.icon),
                )
            }
        }
    }
}

/** 月份行：‹ › 各 40dp 触摸区 + 居中「YYYY 年 M 月」20sp 粗体（直接排在页面上，无卡片）。 */
@Composable
private fun MonthRow(
    year: Int,
    month: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(MONTH_ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(MONTH_TOUCH),
        ) {
            Icon(
                imageVector = NBookIcons.ChevronLeft,
                contentDescription = stringResource(R.string.calendar_prev_month),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(NBookSize.icon),
            )
        }
        Text(
            text = stringResource(R.string.calendar_month_format, year, month),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(MONTH_TOUCH),
        ) {
            Icon(
                imageVector = NBookIcons.ChevronRight,
                contentDescription = stringResource(R.string.calendar_next_month),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(NBookSize.icon),
            )
        }
    }
}

/**
 * 预计算的 chip 文本与底色（Canvas 直接绘制，避免每帧 measure）。
 * done / textWidth 显式保存：删除线由绘制阶段用 drawLine 画，不依赖 TextStyle.textDecoration 与量测结果复用。
 */
private class ChipVisual(
    val layout: TextLayoutResult,
    val background: Color,
    val done: Boolean,
    val textWidth: Float,
)

/** 预计算的单元格文本（日期 / chip / 溢出「+n」）。 */
private class CellVisual(
    val date: TextLayoutResult,
    val chips: List<ChipVisual>,
    val overflow: TextLayoutResult?,
)

/**
 * 月历表格（单 Canvas 直接绘制，不依赖任何子节点布局）：
 * 所有几何都是 px：内容坐标系 840×738dp 的 px 尺寸，draw 时 withTransform(translate + scale)；
 * 手势：双指缩放（围绕手指中心）+ 单指拖动 + 双击聚焦，clamp 保证内容覆盖视口；
 * 命中测试反算内容坐标 → 格子 → 点击/长按。
 */
@Composable
private fun ZoomableMonthTable(
    modifier: Modifier = Modifier,
    cells: List<MonthCell>,
    monthKey: String,
    focusTodayKey: String?,
    focusTick: Int,
    todayColumn: Int?,
    onCellClick: (MonthCell) -> Unit,
    onMustDoLongPress: (Long) -> Unit,
) {
    val density = LocalDensity.current
    val res = LocalResources.current
    val dark = LocalNBookDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val onBackground = MaterialTheme.colorScheme.onBackground
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val weekendColor = if (dark) WEEKEND_DARK else WEEKEND_LIGHT
    val dividerColor = if (dark) DIVIDER_DARK else DIVIDER_LIGHT
    val todayColumnTint = primary.copy(alpha = 0.06f)
    val textMeasurer = rememberTextMeasurer()

    var scale by remember { mutableFloatStateOf(INITIAL_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    val cellW = with(density) { CELL_WIDTH.toPx() }
    val rowH = with(density) { ROW_HEIGHT.toPx() }
    val headerH = with(density) { HEADER_HEIGHT.toPx() }
    val gridW = with(density) { GRID_WIDTH.toPx() }
    val gridH = with(density) { GRID_HEIGHT.toPx() }
    val cellPad = with(density) { CELL_PADDING.toPx() }
    val chipH = with(density) { ENTRY_HEIGHT.toPx() }
    val chipGap = with(density) { ENTRY_GAP.toPx() }
    val chipRadius = with(density) { ENTRY_RADIUS.toPx() }
    val chipPadH = with(density) { 6.dp.toPx() }
    val dateRowH = with(density) { TODAY_CIRCLE.toPx() }
    val todayCircleR = with(density) { TODAY_CIRCLE.toPx() } / 2f
    val lineWidth = with(density) { 1.dp.toPx() }
    val chipTextMax = (cellW - cellPad * 2f - chipPadH * 2f).toInt().coerceAtLeast(1)
    val dateTextMax = (cellW - cellPad * 2f).toInt().coerceAtLeast(1)

    val headerLayouts = remember(todayColumn, primary, onSurfaceVariant, textMeasurer, res) {
        WEEKDAY_HEADER_RES.mapIndexed { index, labelRes ->
            val color = when {
                todayColumn == index -> primary
                index == 0 || index == 6 -> WEEKDAY_HEADER_WEEKEND
                else -> onSurfaceVariant
            }
            textMeasurer.measure(
                text = AnnotatedString(res.getString(labelRes)),
                style = TextStyle(fontSize = 12.sp, color = color),
            )
        }
    }

    val cellVisuals = remember(
        cells,
        dark,
        primary,
        onBackground,
        onSurfaceVariant,
        textMeasurer,
        cellW,
        res,
    ) {
        cells.map { cell ->
            val dateColor = if (cell.inMonth) onBackground else onBackground.copy(alpha = 0.35f)
            val dateLayout = textMeasurer.measure(
                text = AnnotatedString(cell.day.toString()),
                style = TextStyle(
                    fontSize = 12.sp,
                    color = if (cell.isToday) Color.White else dateColor,
                    fontWeight = if (cell.isToday) FontWeight.Medium else null,
                ),
                maxLines = 1,
                constraints = Constraints(maxWidth = dateTextMax),
            )
            val chips = cell.entries.take(CELL_MAX_ENTRIES).map { entry ->
                val chipColor = if (entry.done) {
                    DONE_GREY
                } else {
                    when (entry.kind) {
                        DayEntryKind.PERIODIC -> PERIODIC_PURPLE
                        DayEntryKind.NORMAL -> primary
                        DayEntryKind.MUST_DO -> MUST_DO_ORANGE
                    }
                }
                // 只量测纯文本：删除线不在 TextStyle 里（避免量测结果复用/装饰泄漏），绘制时显式画线
                val layout = textMeasurer.measure(
                    text = AnnotatedString(entry.title),
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = chipColor,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = chipTextMax),
                )
                ChipVisual(
                    layout = layout,
                    background = chipColor.copy(alpha = 0.14f),
                    done = entry.done,
                    textWidth = layout.size.width.toFloat(),
                )
            }
            val overflowCount = cell.entries.size - CELL_MAX_ENTRIES
            val overflowLayout = if (overflowCount > 0) {
                textMeasurer.measure(
                    text = AnnotatedString(res.getString(R.string.mustdo_more, overflowCount)),
                    style = TextStyle(fontSize = 10.sp, color = onSurfaceVariant),
                )
            } else {
                null
            }
            CellVisual(date = dateLayout, chips = chips, overflow = overflowLayout)
        }
    }

    /** clamp（px，origin 左上角）：offset ∈ [viewport - scale*content, 0]；内容小于视口时该轴居中。 */
    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        val vp = viewport
        if (vp == IntSize.Zero) return raw
        fun axis(value: Float, viewportPx: Float, contentPx: Float): Float {
            val scaled = currentScale * contentPx
            val min = viewportPx - scaled
            val max = 0f
            return if (min > max) (min + max) / 2f else value.coerceIn(min, max)
        }
        return Offset(
            x = axis(raw.x, vp.width.toFloat(), gridW),
            y = axis(raw.y, vp.height.toFloat(), gridH),
        )
    }

    /** 聚焦：今天在当月 → 1.0x 且今天格中心落到视口中心；今天不在当月 → 1x 居中整表。 */
    fun focusTodayOrReset() {
        val vp = viewport
        if (vp == IntSize.Zero) return
        val index = focusTodayKey?.let { key -> cells.indexOfFirst { it.dateKey == key } } ?: -1
        if (index >= 0) {
            val targetScale = INITIAL_SCALE
            val centerX = (index % 7) * cellW + cellW / 2f
            val centerY = headerH + (index / 7) * rowH + rowH / 2f
            scale = targetScale
            offset = clampOffset(
                Offset(
                    x = vp.width / 2f - targetScale * centerX,
                    y = vp.height / 2f - targetScale * centerY,
                ),
                targetScale,
            )
        } else {
            scale = 1f
            offset = clampOffset(
                Offset(
                    x = (vp.width - gridW) / 2f,
                    y = (vp.height - gridH) / 2f,
                ),
                1f,
            )
        }
    }

    /** 命中测试：屏幕坐标 → 内容坐标 → 格子下标（越界返回 null）。 */
    fun cellIndexAt(position: Offset): Int? {
        if (scale <= 0f) return null
        val contentX = (position.x - offset.x) / scale
        val contentY = (position.y - offset.y) / scale
        if (contentX < 0f || contentY < headerH) return null
        val column = (contentX / cellW).toInt()
        val row = ((contentY - headerH) / rowH).toInt()
        if (column !in 0..6 || row !in 0..5) return null
        return (row * 7 + column).takeIf { it in cells.indices }
    }

    // 首帧测量完成 / 切月 / 点「今天」后聚焦（等视口测量完再算，不用 0 尺寸）
    LaunchedEffect(monthKey, focusTodayKey, focusTick, cells.isNotEmpty()) {
        snapshotFlow { viewport }.first { it != IntSize.Zero }
        focusTodayOrReset()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewport = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val oldScale = scale
                    if (oldScale <= 0f) return@detectTransformGestures
                    val nextScale = (oldScale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    // 围绕手指中心缩放：手指下的内容点保持不动
                    val ratio = nextScale / oldScale
                    val scaledOffset = Offset(
                        x = centroid.x + (offset.x - centroid.x) * ratio,
                        y = centroid.y + (offset.y - centroid.y) * ratio,
                    )
                    scale = nextScale
                    offset = clampOffset(scaledOffset + pan, nextScale)
                }
            }
            .pointerInput(cells) {
                detectTapGestures(
                    onTap = { tap ->
                        cellIndexAt(tap)?.let { index -> onCellClick(cells[index]) }
                    },
                    onLongPress = { tap ->
                        val index = cellIndexAt(tap)
                        if (index != null) {
                            cells[index].entries
                                .firstOrNull { it.kind == DayEntryKind.MUST_DO }
                                ?.let { entry -> onMustDoLongPress(entry.id) }
                        }
                    },
                    onDoubleTap = { focusTodayOrReset() },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            withTransform({
                translate(offset.x, offset.y)
                this.scale(scale, scale, Offset.Zero)
            }) {
                // 周末列底色 + 今天整列 6% 主色
                for (column in 0..6) {
                    val x = column * cellW
                    if (column == 0 || column == 6) {
                        drawRect(color = weekendColor, topLeft = Offset(x, 0f), size = Size(cellW, gridH))
                    }
                    if (todayColumn == column) {
                        drawRect(color = todayColumnTint, topLeft = Offset(x, 0f), size = Size(cellW, gridH))
                    }
                }
                // 1dp 分隔线（列间 / 行间，含表头下边）
                for (column in 1..6) {
                    drawLine(
                        color = dividerColor,
                        start = Offset(column * cellW, 0f),
                        end = Offset(column * cellW, gridH),
                        strokeWidth = lineWidth,
                    )
                }
                for (row in 0..5) {
                    val y = headerH + row * rowH
                    drawLine(
                        color = dividerColor,
                        start = Offset(0f, y),
                        end = Offset(gridW, y),
                        strokeWidth = lineWidth,
                    )
                }
                // 星期头
                headerLayouts.forEachIndexed { column, layout ->
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            column * cellW + (cellW - layout.size.width) / 2f,
                            (headerH - layout.size.height) / 2f,
                        ),
                    )
                }
                // 格子
                cellVisuals.forEachIndexed { index, visual ->
                    val cell = cells.getOrNull(index) ?: return@forEachIndexed
                    val column = index % 7
                    val row = index / 7
                    val left = column * cellW
                    val top = headerH + row * rowH
                    if (cell.isToday) {
                        drawCircle(
                            color = primary,
                            radius = todayCircleR,
                            center = Offset(left + cellPad + todayCircleR, top + cellPad + todayCircleR),
                        )
                    }
                    drawText(
                        textLayoutResult = visual.date,
                        topLeft = if (cell.isToday) {
                            Offset(
                                left + cellPad + (dateRowH - visual.date.size.width) / 2f,
                                top + cellPad + (dateRowH - visual.date.size.height) / 2f,
                            )
                        } else {
                            Offset(left + cellPad, top + cellPad)
                        },
                    )
                    visual.overflow?.let { overflowLayout ->
                        drawText(
                            textLayoutResult = overflowLayout,
                            topLeft = Offset(
                                left + cellW - cellPad - overflowLayout.size.width,
                                top + cellPad + (dateRowH - overflowLayout.size.height) / 2f,
                            ),
                        )
                    }
                    var chipTop = top + cellPad + dateRowH + chipGap
                    val takenEntries = cell.entries.take(CELL_MAX_ENTRIES)
                    visual.chips.forEachIndexed { chipIndex, chip ->
                        drawRoundRect(
                            color = chip.background,
                            topLeft = Offset(left + cellPad, chipTop),
                            size = Size(cellW - cellPad * 2f, chipH),
                            cornerRadius = CornerRadius(chipRadius, chipRadius),
                        )
                        val chipTextLeft = left + cellPad + chipPadH
                        drawText(
                            textLayoutResult = chip.layout,
                            topLeft = Offset(
                                chipTextLeft,
                                chipTop + (chipH - chip.layout.size.height) / 2f,
                            ),
                        )
                        // 已完成：文字垂直中线画删除线（done 取 live cell.entries，颜色固定 DONE_GREY）
                        val entryDone = takenEntries.getOrNull(chipIndex)?.done ?: chip.done
                        if (entryDone) {
                            drawLine(
                                color = DONE_GREY,
                                start = Offset(chipTextLeft, chipTop + chipH / 2f),
                                end = Offset(
                                    chipTextLeft + chip.textWidth.coerceAtMost(chipTextMax.toFloat()),
                                    chipTop + chipH / 2f,
                                ),
                                strokeWidth = lineWidth,
                            )
                        }
                        chipTop += chipH + chipGap
                    }
                }
            }
        }
    }
}

/** 状态色：周期紫 / 正常主色蓝 / 必做橙。 */
@Composable
private fun entryColor(entry: DayEntry): Color = when (entry.kind) {
    DayEntryKind.PERIODIC -> PERIODIC_PURPLE
    DayEntryKind.NORMAL -> MaterialTheme.colorScheme.primary
    DayEntryKind.MUST_DO -> MUST_DO_ORANGE
}

/** 当天任务列表浮层（NBookSheet，§13.3 风格）：只读列表，任务可进详情；必做项可进编辑。 */
@Composable
private fun DayTasksSheet(
    cell: MonthCell,
    onDismiss: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onEditMustDo: (Long) -> Unit,
) {
    val date = remember(cell.dateKey) { runCatching { Dates.parse(cell.dateKey) }.getOrNull() }
    val title = if (date == null) {
        cell.dateKey
    } else {
        stringResource(R.string.task_detail_short_date, date.monthValue, date.dayOfMonth)
    }
    NBookSheet(onDismissRequest = onDismiss, title = title) {
        if (cell.entries.isEmpty()) {
            Text(
                text = stringResource(R.string.mustdo_day_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = NBookSpacing.md),
            )
        } else {
            cell.entries.forEach { entry ->
                // 完成态与删除线成套出现：done 时色条也必须用完成灰，不能是状态色
                val color = if (entry.done) DONE_GREY else entryColor(entry)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            if (entry.kind == DayEntryKind.MUST_DO) {
                                onEditMustDo(entry.id)
                            } else {
                                onOpenTask(entry.id)
                            }
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(16.dp)
                            .background(color),
                    )
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (entry.done) DONE_GREY else MaterialTheme.colorScheme.onBackground,
                        textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = NBookSpacing.sm),
                    )
                }
            }
        }
    }
}

/** 必做项编辑 / 新建弹窗：内容 / 星期几 / 时间（编辑态另带删除）。 */
@Composable
private fun MustDoEditorDialog(
    title: String,
    content: String,
    weekday: Int,
    hour: Int,
    minute: Int,
    error: Boolean,
    onContentChange: (String) -> Unit,
    onWeekdayChange: (Int) -> Unit,
    onTimeClick: () -> Unit,
    onConfirm: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    NBookAlertDialog(
        title = title,
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = onConfirm,
        dismissText = stringResource(R.string.cancel),
        body = {
            OutlinedTextField(
                value = content,
                onValueChange = onContentChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 3,
                label = {
                    Text(
                        text = stringResource(R.string.mustdo_content_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                isError = error,
                supportingText = {
                    Text(
                        text = if (error) {
                            stringResource(R.string.mustdo_content_invalid)
                        } else {
                            stringResource(
                                R.string.mustdo_content_counter,
                                content.length,
                                MUST_DO_CONTENT_MAX_LENGTH,
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
                shape = RoundedCornerShape(NBookRadius.md),
            )
            Spacer(modifier = Modifier.height(NBookSpacing.md))
            Text(
                text = stringResource(R.string.mustdo_weekday_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(NBookSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(NBookSpacing.sm),
            ) {
                MUST_DO_WEEKDAYS.forEach { day ->
                    val selected = weekday == day
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(NBookRadius.md))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                },
                            )
                            .clickable { onWeekdayChange(day) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.mustdo_weekday_format,
                                stringResource(MUST_DO_WEEKDAY_RES[day - 1]),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(NBookSpacing.md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(onClick = onTimeClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.mustdo_time_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatTimeOfDay(hour, minute),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (onDelete != null) {
                Spacer(modifier = Modifier.height(NBookSpacing.sm))
                Text(
                    text = stringResource(R.string.mustdo_delete),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = NBookDanger,
                    modifier = Modifier
                        .clickable(onClick = onDelete)
                        .padding(vertical = NBookSpacing.sm),
                )
            }
        },
    )
}

/** 时间选择弹窗（NBookAlertDialog + M3 TimePicker，横向可滚避免窄屏裁切）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MustDoTimePickerDialog(
    hour: Int,
    minute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val timeState = rememberTimePickerState(hour, minute, true)
    NBookAlertDialog(
        title = stringResource(R.string.mustdo_time_picker_title),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = { onConfirm(timeState.hour, timeState.minute) },
        dismissText = stringResource(R.string.cancel),
        body = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                TimePicker(timeState)
            }
        },
    )
}

@Composable
private fun formatTimeOfDay(hour: Int, minute: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", hour, minute)
