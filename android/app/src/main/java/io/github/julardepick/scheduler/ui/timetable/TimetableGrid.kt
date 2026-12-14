package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.ScheduleClock
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.rememberNow
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.theme.TimetableMetrics
import io.github.julardepick.scheduler.ui.theme.rememberTimetableMetrics
import java.time.LocalDate

/*
 * 课程表网格: 表头与节次列固定,内容区共享同一组横向与纵向滚动状态。
 * 单日列宽优先按可读宽度铺满屏宽,放不下时压到绝对下限;压到底仍放不下才横向滚动,
 * 此时右缘给渐隐提示。度量由 rememberTimetableMetrics 按系统字号派生。
 */
@Composable
fun TimetableGrid(
    data: AppData,
    timetable: Timetable,
    week: Int,
    showWeekend: Boolean,
    density: GridDensity,
    onBlockClick: (SessionBlock) -> Unit,
    modifier: Modifier = Modifier,
    highlightCourseId: String? = null,
) {
    val metrics = rememberTimetableMetrics(density)
    val dayCount = if (showWeekend) WEEKDAY_COUNT else WORKDAY_COUNT
    CompositionLocalProvider(LocalTimetableMetrics provides metrics) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val maxColumn = maxOf(metrics.minDayColumnWidth, MAX_DAY_COLUMN_WIDTH)
            val freeWidth = (maxWidth - metrics.sectionColumnWidth).coerceAtLeast(0.dp)
            val fitWidth = if (freeWidth > 0.dp) freeWidth / dayCount else metrics.minDayColumnWidth
            /* 铺得下就铺满,铺不下压到下限,压到下限仍超出才允许横向滚动 */
            val dayWidth = fitWidth.coerceIn(metrics.minDayColumnWidth, maxColumn)
            /* 大屏上网格会窄于可用宽度, 左右居中避免整块贴在左侧留出大片空白 */
            val gridWidth = metrics.sectionColumnWidth + dayWidth * dayCount
            val overflowing = gridWidth > maxWidth
            val sideInset = if (maxWidth > gridWidth) (maxWidth - gridWidth) / 2 else 0.dp
            Box(modifier = Modifier.fillMaxSize().padding(horizontal = sideInset)) {
                GridBody(
                    data = data,
                    timetable = timetable,
                    week = week,
                    dayCount = dayCount,
                    dayWidth = dayWidth,
                    overflowing = overflowing,
                    metrics = metrics,
                    highlightCourseId = highlightCourseId,
                    onBlockClick = onBlockClick,
                )
            }
        }
    }
}

/* 网格主体,表头与节次列不参与纵向滚动,节次列不参与横向滚动 */
@Composable
private fun GridBody(
    data: AppData,
    timetable: Timetable,
    week: Int,
    dayCount: Int,
    dayWidth: Dp,
    overflowing: Boolean,
    metrics: TimetableMetrics,
    highlightCourseId: String?,
    onBlockClick: (SessionBlock) -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val sections = timetable.sections
    val rowCount = sections.size.coerceAtLeast(1)
    val gridHeight = metrics.sectionHeight * rowCount
    val dayAreaWidth = dayWidth * dayCount
    val now = rememberNow()
    val today = now.toLocalDate()
    val todayWeek = WeekMath.weekOf(today, timetable.startEpochDay)
    val weekdayOfToday = today.dayOfWeek.value
    /* 当天不属于所示周次或所在列未显示时,不标今天 */
    val todayWeekday = if (todayWeek == week && weekdayOfToday <= dayCount) weekdayOfToday else NO_WEEKDAY
    val nowMinute = now.hour * MINUTES_PER_HOUR + now.minute
    val currentSection = currentSectionIndex(sections, todayWeekday, nowMinute)
    val blocks = remember(data, timetable.id, week) {
        TimetableQuery.weekBlocks(data, timetable.id, week)
    }
    val placements = remember(blocks, dayCount) { placementsOf(blocks, dayCount) }
    val horizontalState = rememberScrollState()
    val verticalState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().height(metrics.headerHeight)) {
                Box(
                    modifier = Modifier.width(metrics.sectionColumnWidth).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = SECTION_HEADER, style = typography.caption, color = semantic.onSurfaceVariant)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(horizontalState),
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        for (weekday in 1..dayCount) {
                            DayHeader(
                                weekday = weekday,
                                date = WeekMath.dateOf(timetable, week, weekday),
                                isToday = weekday == todayWeekday,
                                width = dayWidth,
                                todayTint = semantic.todayTint,
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(StrokeWidth.hairline)
                    .background(semantic.outlineVariant),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            SectionColumn(
                sections = sections,
                metrics = metrics,
                currentSection = currentSection,
                scrollState = verticalState,
                modifier = Modifier.width(metrics.sectionColumnWidth),
            )
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                /* 纵向外层、横向内层: 两个方向各由一层识别拖动,斜向拖动不再被纵向独占 */
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(verticalState),
                ) {
                    Box(modifier = Modifier.horizontalScroll(horizontalState)) {
                        Box(modifier = Modifier.width(dayAreaWidth).height(gridHeight)) {
                            if (todayWeekday != NO_WEEKDAY) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = dayWidth * (todayWeekday - 1))
                                        .width(dayWidth)
                                        .fillMaxHeight()
                                        .background(semantic.todayTint),
                                )
                            }
                            GridLines(
                                rowCount = rowCount,
                                dayCount = dayCount,
                                dayWidth = dayWidth,
                                lineColor = semantic.outlineVariant,
                            )
                            placements.forEach { placement ->
                                val block = placement.block
                                val startRow = rowIndexOf(sections, block.startSection)
                                val endRow = rowIndexOf(sections, block.endSection).coerceAtLeast(startRow)
                                CourseBlock(
                                    block = block,
                                    week = week,
                                    width = (dayWidth / placement.columnCount - metrics.blockGap * 2)
                                        .coerceAtLeast(MIN_BLOCK_WIDTH),
                                    height = metrics.sectionHeight * (endRow - startRow + 1) -
                                        metrics.blockGap,
                                    ended = isEnded(
                                        week = week,
                                        weekday = block.weekday,
                                        endMinute = endMinuteOf(timetable, block),
                                        todayWeek = todayWeek,
                                        todayWeekday = weekdayOfToday,
                                        nowMinute = nowMinute,
                                    ),
                                    current = coversCurrent(block, currentSection, todayWeekday),
                                    conflicting = placement.columnCount > 1,
                                    highlighted = block.course.id == highlightCourseId,
                                    onClick = { onBlockClick(block) },
                                    modifier = Modifier.offset(
                                        x = dayWidth * (block.weekday - 1) +
                                            dayWidth / placement.columnCount * placement.columnIndex +
                                            metrics.blockGap,
                                        y = metrics.sectionHeight * startRow + metrics.blockGap / 2,
                                    ),
                                )
                            }
                        }
                    }
                }
                /* 内容宽于可视区且尚未滚到最右时,右缘渐隐提示还有日期在屏外 */
                if (overflowing) {
                    val canScrollRight by remember {
                        derivedStateOf { horizontalState.value < horizontalState.maxValue }
                    }
                    if (canScrollRight) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(RIGHT_HINT_WIDTH)
                                .fillMaxHeight()
                                .background(
                                        Brush.horizontalGradient(
                                        listOf(Color.Transparent, semantic.panel),
                                    ),
                                )
                                .clearAndSetSemantics { contentDescription = RIGHT_HINT_DESC },
                        )
                    }
                }
            }
        }
    }
}

/* 表头单日列,今天列用浅层底色并换用强调色,日期取等宽数字 */
@Composable
private fun DayHeader(
    weekday: Int,
    date: LocalDate,
    isToday: Boolean,
    width: Dp,
    todayTint: Color,
) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = Spacing.xxs, vertical = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier
                .background(
                    if (isToday) semantic.accentToday else Color.Transparent,
                    RoundedCornerShape(Radii.control),
                )
                .padding(horizontal = Spacing.xxs, vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = weekdayNames[weekday - 1],
                style = typography.label,
                color = if (isToday) semantic.onAccent else semantic.onSurface,
                maxLines = 1,
            )
            Text(
                text = TimeFormat.monthDay(date),
                style = typography.numeric,
                color = if (isToday) semantic.onAccent.copy(alpha = 0.9f) else semantic.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/* 左侧节次列,节号取 label,上课时间取等宽数字;当前节次行左侧用强调竖条标出 */
@Composable
private fun SectionColumn(
    sections: List<SectionSlot>,
    metrics: TimetableMetrics,
    currentSection: Int,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    Column(modifier = modifier.verticalScroll(scrollState)) {
        sections.forEach { slot ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(metrics.sectionHeight)
                    .clearAndSetSemantics {
                        contentDescription = slotDescription(slot)
                    },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.xxs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = slot.index.toString(),
                        style = typography.label,
                        color = if (slot.index == currentSection) {
                            semantic.accentCurrent
                        } else {
                            semantic.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                    Text(
                        text = TimeFormat.clock(slot.startMinute),
                        style = metrics.timeTextStyle,
                        color = semantic.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (slot.index == currentSection) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(metrics.currentBarWidth)
                            .fillMaxHeight()
                            .background(semantic.accentCurrent),
                    )
                }
            }
        }
    }
}

/* 节次读屏描述,含起止时刻 */
private fun slotDescription(slot: SectionSlot): String =
    "第 " + slot.index + " 节 " + TimeFormat.clockRange(slot.startMinute, slot.endMinute)

/* 网格分隔线,行线与列线均取语义描边色 */
@Composable
private fun GridLines(rowCount: Int, dayCount: Int, dayWidth: Dp, lineColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val stroke = StrokeWidth.hairline.toPx()
        val rowHeight = size.height / rowCount
        for (row in 0..rowCount) {
            val y = rowHeight * row
            drawLine(color = lineColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = stroke)
        }
        val columnWidth = dayWidth.toPx()
        for (day in 0..dayCount) {
            val x = columnWidth * day
            drawLine(color = lineColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = stroke)
        }
    }
}

/* 显示块在所属日列中的横向分列位置 */
private data class BlockPlacement(
    val block: SessionBlock,
    val columnIndex: Int,
    val columnCount: Int,
)

/*
 * 按天把显示块排进横向分列。先按相交关系切出连通组,组内再做区间着色:
 * 每块取当前未被占用的最小列,列数取实际用到的列数,链式相邻不再被压成三等分。
 */
private fun placementsOf(blocks: List<SessionBlock>, dayCount: Int): List<BlockPlacement> {
    val placements = mutableListOf<BlockPlacement>()
    for (weekday in 1..dayCount) {
        val sameDay = blocks
            .filter { it.weekday == weekday }
            .sortedWith(compareBy({ it.startSection }, { it.endSection }, { it.course.id }))
        var index = 0
        while (index < sameDay.size) {
            var reach = sameDay[index].endSection
            var tail = index + 1
            /* 区间相交即并入同组,并集端点随组扩张形成传递合并 */
            while (tail < sameDay.size && sameDay[tail].startSection <= reach) {
                reach = maxOf(reach, sameDay[tail].endSection)
                tail++
            }
            val columns = mutableListOf<MutableList<SessionBlock>>()
            val assigned = mutableListOf<Pair<SessionBlock, Int>>()
            for (cursor in index until tail) {
                val block = sameDay[cursor]
                var column = columns.indexOfFirst { placed ->
                    placed.none { it.endSection >= block.startSection }
                }
                if (column < 0) {
                    columns.add(mutableListOf())
                    column = columns.lastIndex
                }
                columns[column].add(block)
                assigned.add(block to column)
            }
            val columnCount = columns.size
            assigned.forEach { (block, column) ->
                placements.add(BlockPlacement(block, column, columnCount))
            }
            index = tail
        }
    }
    return placements
}

/* 由节次序号取行下标,序号缺失时退回顺序位置 */
private fun rowIndexOf(sections: List<SectionSlot>, index: Int): Int {
    if (sections.isEmpty()) return 0
    val found = sections.indexOfFirst { it.index == index }
    return if (found >= 0) found else (index - 1).coerceIn(0, sections.size - 1)
}

/* 当前节次序号,不在当天或不在上课时段时为负 */
private fun currentSectionIndex(sections: List<SectionSlot>, todayWeekday: Int, nowMinute: Int): Int {
    if (todayWeekday == NO_WEEKDAY) return NO_SECTION
    return sections.firstOrNull { nowMinute >= it.startMinute && nowMinute < it.endMinute }?.index ?: NO_SECTION
}

/* 显示块是否覆盖当前节次 */
private fun coversCurrent(block: SessionBlock, currentSection: Int, todayWeekday: Int): Boolean =
    currentSection != NO_SECTION &&
        todayWeekday != NO_WEEKDAY &&
        block.weekday == todayWeekday &&
        currentSection in block.startSection..block.endSection

/* 取块内末条课次的结束分钟,供已结束判定 */
private fun endMinuteOf(timetable: Timetable, block: SessionBlock): Int {
    val last = block.sessions.lastOrNull() ?: return Int.MAX_VALUE
    return ScheduleClock.clockRangeOf(timetable, last)?.endMinute ?: Int.MAX_VALUE
}

/* 已结束: 早于本周整周视为结束,本周按星期与结束分钟判定 */
private fun isEnded(
    week: Int,
    weekday: Int,
    endMinute: Int,
    todayWeek: Int,
    todayWeekday: Int,
    nowMinute: Int,
): Boolean {
    if (week < todayWeek) return true
    if (week > todayWeek) return false
    if (todayWeekday == NO_WEEKDAY) return false
    if (weekday < todayWeekday) return true
    if (weekday > todayWeekday) return false
    return endMinute <= nowMinute
}


/* 一周七列 */
private const val WEEKDAY_COUNT = 7

/* 仅工作日时五列 */
private const val WORKDAY_COUNT = 5

/* 当天不属于所示周次 */
private const val NO_WEEKDAY = 0

/* 当前无对应节次 */
private const val NO_SECTION = -1

private const val MINUTES_PER_HOUR = 60

/* 时钟推进间隔 */
private const val CLOCK_TICK_MILLIS = 30_000L

/* 块宽下限,重叠分列后仍保留可辨认与可点的宽度 */
private val MIN_BLOCK_WIDTH = 24.dp

/* 单日列宽上限,大屏与横屏不再无限拉伸 */
private val MAX_DAY_COLUMN_WIDTH = 160.dp

/* 右缘渐隐提示宽度 */
private val RIGHT_HINT_WIDTH = 24.dp

/* 右缘渐隐提示的读屏文案 */
private const val RIGHT_HINT_DESC = "右侧还有日期,可横向滚动查看"

/* 节次列表头文案 */
private const val SECTION_HEADER = "节次"

/* 所示周次没有课次时的提示 */
private const val EMPTY_WEEK_HINT = "本周暂无课程"
