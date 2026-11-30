package com.example.nbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.R
import com.example.nbook.data.util.Dates
import com.example.nbook.ui.components.EmptyState
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.theme.NBookBorder
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.CalendarCell
import com.example.nbook.ui.viewmodel.CalendarFilter
import com.example.nbook.ui.viewmodel.CalendarTaskItem
import com.example.nbook.ui.viewmodel.CalendarViewModel
import java.time.LocalDate

/** 网格格高 44dp（契约 §11.4）。 */
private val CELL_HEIGHT = 44.dp

/** 完成态统一灰（#AFAFAF）：与删除线成套出现。 */
private val DONE_GREY = Color(0xFFAFAFAF)

/** 选中日胶囊宽 36dp（契约 §11.4）。 */
private val SELECTED_CAPSULE_WIDTH = 36.dp

/**
 * 日历页（契约 §11.4，ui-modules 写作用域）：无底栏。
 * 顶部返回 + 居中「日历」；月份行（左右 chevron）+ 星期条 + 6×7 月网格（44dp 格高、选中胶囊、任务圆点）
 * + 「今天 / 已完成」分段筛选 + 选中日任务卡列表 + 右下 FAB（日期预选 = 选中日）。
 * 数据：observeDayStatsInRange 画点（范围 = 当月网格首尾）；observeByDateAllGroups 列任务。
 */
@Composable
fun CalendarScreen(
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (dateKey: String) -> Unit,
    refreshTick: Int = 0,
    viewModel: CalendarViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 跨天刷新：重新取今天（用户没手动选日期时选中日跟随今天）
    LaunchedEffect(refreshTick) { viewModel.refresh() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ModuleTopBar(
                title = stringResource(R.string.calendar_title),
                onBack = onBack,
                backIcon = NBookIcons.ArrowLeft,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ---- 月份行 ----
                MonthHeader(
                    year = uiState.year,
                    month = uiState.month,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                )
                WeekdayHeader()
                MonthGrid(
                    cells = uiState.cells,
                    selectedDate = uiState.selectedDate,
                    today = uiState.today,
                    onSelect = viewModel::selectDate,
                )
                Spacer(modifier = Modifier.height(NBookSpacing.md))
                FilterRow(filter = uiState.filter, onFilter = viewModel::setFilter)
                Spacer(modifier = Modifier.height(NBookSpacing.sm))

                // ---- 选中日任务列表 ----
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (!uiState.loading && uiState.tasks.isEmpty()) {
                        EmptyState(
                            icon = NBookIcons.CalendarDays,
                            title = stringResource(R.string.calendar_empty),
                            hint = stringResource(R.string.calendar_empty_hint),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = NBookSpacing.lg,
                                end = NBookSpacing.lg,
                                top = NBookSpacing.xs,
                                bottom = NBookSpacing.xxl + NBookSize.fab,
                            ),
                            verticalArrangement = Arrangement.spacedBy(NBookSpacing.sm),
                        ) {
                            items(items = uiState.tasks, key = { task -> task.id }) { task ->
                                CalendarTaskCard(
                                    task = task,
                                    onClick = { onOpenTask(task.id) },
                                )
                            }
                        }
                    }
                }
            }

            // ---- FAB：添加任务（日期预选 = 选中日）----
            FloatingActionButton(
                onClick = { onAddTask(Dates.key(uiState.selectedDate)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(NBookSpacing.lg),
                shape = RoundedCornerShape(NBookRadius.md),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = NBookIcons.Plus,
                    contentDescription = stringResource(R.string.calendar_add_task),
                    modifier = Modifier.size(NBookSize.icon),
                )
            }
        }
    }
}

/** 月份行：左 chevron + 「2026 年 11 月」20sp + 右 chevron（契约 §11.4）。 */
@Composable
private fun MonthHeader(
    year: Int,
    month: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = NBookSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(NBookSize.touch),
        ) {
            Icon(
                imageVector = NBookIcons.ChevronLeft,
                contentDescription = stringResource(R.string.calendar_prev_month),
                tint = moduleSecondaryText(),
                modifier = Modifier.size(NBookSize.icon),
            )
        }
        Text(
            text = stringResource(R.string.calendar_month_format, year, month),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), // 契约 §11.1 标题 20sp
            color = modulePrimaryText(),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(NBookSize.touch),
        ) {
            Icon(
                imageVector = NBookIcons.ChevronRight,
                contentDescription = stringResource(R.string.calendar_next_month),
                tint = moduleSecondaryText(),
                modifier = Modifier.size(NBookSize.icon),
            )
        }
    }
}

/** 星期条：日 一 二 三 四 五 六（12sp 次色，契约 §11.4）。 */
@Composable
private fun WeekdayHeader() {
    val labels = listOf(
        R.string.calendar_week_sun,
        R.string.calendar_week_mon,
        R.string.calendar_week_tue,
        R.string.calendar_week_wed,
        R.string.calendar_week_thu,
        R.string.calendar_week_fri,
        R.string.calendar_week_sat,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NBookSpacing.sm, vertical = NBookSpacing.xs),
    ) {
        labels.forEach { labelRes ->
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.bodySmall,
                color = moduleMutedText(),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 月网格 6×7（格高 44dp，契约 §11.4）。 */
@Composable
private fun MonthGrid(
    cells: List<CalendarCell>,
    selectedDate: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = NBookSpacing.sm)) {
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth().height(CELL_HEIGHT)) {
                week.forEach { cell ->
                    DayCell(
                        cell = cell,
                        selected = cell.date == selectedDate,
                        isToday = cell.date == today,
                        onSelect = { onSelect(cell.date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 单日格：数字 14sp；选中日 36×44 主色胶囊 + 白字；有任务时下方 3dp 圆点。 */
@Composable
private fun DayCell(
    cell: CalendarCell,
    selected: Boolean,
    isToday: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(SELECTED_CAPSULE_WIDTH)
                .height(CELL_HEIGHT)
                .clip(RoundedCornerShape(NBookRadius.md))
                .then(
                    if (selected) {
                        Modifier.background(MaterialTheme.colorScheme.primary)
                    } else {
                        Modifier
                    },
                )
                .clickable(onClick = onSelect),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = cell.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.bodyMedium, // 14sp（契约 §11.4）
                    color = when {
                        selected -> Color.White
                        cell.inMonth -> modulePrimaryText()
                        else -> moduleMutedText()
                    },
                    fontWeight = if (isToday && !selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (cell.hasTasks) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(
                                if (cell.allDone) moduleSecondaryText() else MaterialTheme.colorScheme.primary,
                            ),
                    )
                }
            }
        }
    }
}

/** 分段筛选：今天 / 已完成（选中 = 主色填充白字；未选 = 1dp 描边灰）。 */
@Composable
private fun FilterRow(
    filter: CalendarFilter,
    onFilter: (CalendarFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NBookSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(NBookSpacing.md),
    ) {
        FilterButton(
            text = stringResource(R.string.calendar_filter_today),
            selected = filter == CalendarFilter.TODAY,
            modifier = Modifier.weight(1f),
            onClick = { onFilter(CalendarFilter.TODAY) },
        )
        FilterButton(
            text = stringResource(R.string.calendar_filter_completed),
            selected = filter == CalendarFilter.COMPLETED,
            modifier = Modifier.weight(1f),
            onClick = { onFilter(CalendarFilter.COMPLETED) },
        )
    }
}

@Composable
private fun FilterButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(NBookRadius.md)
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primary)
                } else {
                    Modifier.border(NBookBorder.thin, moduleMutedText(), shape)
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else moduleSecondaryText(),
        )
    }
}

/** 日历任务卡：圆形勾选 + 标题 + 分组 chip + 副标题；点击进任务详情（契约 §11.4）。 */
@Composable
private fun CalendarTaskCard(
    task: CalendarTaskItem,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(NBookRadius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(moduleCardColor())
            .clickable(onClick = onClick)
            .padding(NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModuleCheckCircle(checked = task.isDone, onClick = null)
        Spacer(modifier = Modifier.width(NBookSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.content,
                style = MaterialTheme.typography.bodyLarge, // 16sp（契约 §11.4 主标题）
                // 完成态与删除线成套出现：完成文字必须是 #AFAFAF 灰
                color = if (task.isDone) DONE_GREY else modulePrimaryText(),
                textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(NBookSpacing.xs))
            Text(
                text = task.subtitle,
                style = MaterialTheme.typography.bodySmall, // 12sp（契约 §11.4 副标题）
                color = moduleSecondaryText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (task.groupName.isNotEmpty()) {
            Spacer(modifier = Modifier.width(NBookSpacing.sm))
            ModuleGroupChip(name = task.groupName, colorIndex = task.groupColorIndex)
        }
    }
}
