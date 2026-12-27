package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.DayClass
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.domain.WeekScheduleQuery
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

/* 网格中的课次引用: 所在列、日期与按日解析结果 */
data class TimetableBlock(
    val weekday: Int,
    val date: LocalDate,
    val dayClass: DayClass,
)

/*
 * 课程表网格: 表头与节次列固定,内容区共享同一组横向与纵向滚动状态;
 * 网格直接铺在页面底色上,空白格点击新建,重叠课程叠放为一张主块并带计数角标。
 * 单日列宽优先按可读宽度铺满屏宽,放不下时压到绝对下限;压到底仍放不下才横向滚动,
 * 此时右缘给渐隐提示;未横向溢出时允许左右滑动手势切换周次。
 */
@Composable
fun TimetableGrid(
    data: AppData,
    timetable: Timetable,
    week: Int,
    showWeekend: Boolean,
    density: GridDensity,
    onBlockClick: (List<TimetableBlock>) -> Unit,
    onEmptyCellClick: (weekday: Int, startSection: Int) -> Unit,
    modifier: Modifier = Modifier,
    highlightCourseId: String? = null,
    onSwipeWeek: ((Int) -> Unit)? = null,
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
            /* 大屏上网格会窄于可用宽度,左右居中避免整块贴在左侧留出大片空白 */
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
                    onEmptyCellClick = onEmptyCellClick,
                    onSwipeWeek = onSwipeWeek,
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
    onBlockClick: (List<TimetableBlock>) -> Unit,
    onEmptyCellClick: (weekday: Int, startSection: Int) -> Unit,
    onSwipeWeek: ((Int) -> Unit)?,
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
    val currentSection = if (todayWeekday != NO_WEEKDAY) {
        sections.firstOrNull { nowMinute >= it.startMinute && nowMinute < it.endMinute }?.index ?: NO_SECTION
    } else {
        NO_SECTION
    }
    val days = remember(data, timetable.id, week) {
        WeekScheduleQuery.daysOf(data, timetable.id, week)
    }
    val blocks = remember(days, dayCount) {
        days.filter { it.weekday <= dayCount }.flatMap { day ->
            day.schedule.classes.map { dayClass ->
                TimetableBlock(weekday = day.weekday, date = day.date, dayClass = dayClass)
            }
        }
    }
    val groups = remember(blocks) { conflictGroupsOf(blocks) }
    val horizontalState = rememberScrollState()
    val verticalState = rememberScrollState()
    val swipeWeek = onSwipeWeek
    /* 未横向溢出时由父层识别左右滑动切周;横向可滚时优先让内容滚动日期 */
    val swipeModifier = if (swipeWeek != null && !overflowing) {
        Modifier.pointerInput(week, swipeWeek) {
            val threshold = SWIPE_THRESHOLD.toPx()
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragCancel = { total = 0f },
                onDragEnd = {
                    if (total <= -threshold) {
                        swipeWeek(1)
                    } else if (total >= threshold) {
                        swipeWeek(-1)
                    }
                    total = 0f
                },
            ) { _, dragAmount ->
                total += dragAmount
            }
        }
    } else {
        Modifier
    }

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
                        .then(if (overflowing) Modifier.horizontalScroll(horizontalState) else Modifier),
                ) {
                    Row(
                        modifier = Modifier
                            .then(if (overflowing) Modifier else Modifier.fillMaxWidth())
                            .fillMaxHeight(),
                    ) {
                        for (weekday in 1..dayCount) {
                            DayHeader(
                                weekday = weekday,
                                date = WeekMath.dateOf(timetable, week, weekday),
                                isToday = weekday == todayWeekday,
                                width = dayWidth,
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(swipeModifier),
            ) {
                /* 纵向外层、横向内层: 两个方向各由一层识别拖动,斜向拖动不再被纵向独占 */
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(verticalState),
                ) {
                    Box(
                        modifier = Modifier.then(
                            if (overflowing) Modifier.horizontalScroll(horizontalState) else Modifier,
                        ),
                    ) {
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
                            EmptyCellLayer(
                                sections = sections,
                                dayCount = dayCount,
                                dayWidth = dayWidth,
                                sectionHeight = metrics.sectionHeight,
                                onEmptyCellClick = onEmptyCellClick,
                            )
                            groups.forEach { group ->
                                val stackLayers = group.blocks.size.coerceAtMost(MAX_STACK_LAYERS)
                                val stackShift = STACK_OFFSET * (stackLayers - 1)
                                val primary = group.blocks.first()
                                val blockWidth = (dayWidth - metrics.blockGap * 2 - stackShift)
                                    .coerceAtLeast(MIN_BLOCK_WIDTH)
                                val dayStart = dayWidth * (primary.weekday - 1)
                                /* 底层先画并向右下错开,主块最后画在最上层 */
                                for (layer in stackLayers - 1 downTo 1) {
                                    val block = group.blocks[layer]
                                    val startRow = rowIndexOf(sections, block.dayClass.span.startSection)
                                    val endRow = rowIndexOf(sections, block.dayClass.span.endSection)
                                        .coerceAtLeast(startRow)
                                    CourseBlock(
                                        dayClass = block.dayClass,
                                        week = week,
                                        width = blockWidth,
                                        height = metrics.sectionHeight * (endRow - startRow + 1) -
                                            metrics.blockGap,
                                        ended = isEnded(
                                            date = block.date,
                                            endMinute = block.dayClass.span.endMinute,
                                            today = today,
                                            nowMinute = nowMinute,
                                        ),
                                        current = coversCurrent(block, today, currentSection),
                                        highlighted = false,
                                        conflictCount = 1,
                                        onClick = null,
                                        modifier = Modifier.offset(
                                            x = dayStart + metrics.blockGap + STACK_OFFSET * layer,
                                            y = metrics.sectionHeight * startRow +
                                                metrics.blockGap / 2 + STACK_OFFSET * layer,
                                        ),
                                    )
                                }
                                val primaryStart = rowIndexOf(
                                    sections,
                                    primary.dayClass.span.startSection,
                                )
                                val primaryEnd = rowIndexOf(
                                    sections,
                                    primary.dayClass.span.endSection,
                                ).coerceAtLeast(primaryStart)
                                CourseBlock(
                                    dayClass = primary.dayClass,
                                    week = week,
                                    width = blockWidth,
                                    height = metrics.sectionHeight * (primaryEnd - primaryStart + 1) -
                                        metrics.blockGap,
                                    ended = isEnded(
                                        date = primary.date,
                                        endMinute = primary.dayClass.span.endMinute,
                                        today = today,
                                        nowMinute = nowMinute,
                                    ),
                                    current = coversCurrent(primary, today, currentSection),
                                    highlighted = primary.dayClass.course.id == highlightCourseId,
                                    conflictCount = group.blocks.size,
                                    onClick = { onBlockClick(group.blocks) },
                                    modifier = Modifier.offset(
                                        x = dayStart + metrics.blockGap,
                                        y = metrics.sectionHeight * primaryStart + metrics.blockGap / 2,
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
                                        listOf(Color.Transparent, semantic.surface),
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

/* 空白格点击层,位于课程块之下;坐标按单日列宽与单节行高换算 */
@Composable
private fun EmptyCellLayer(
    sections: List<SectionSlot>,
    dayCount: Int,
    dayWidth: Dp,
    sectionHeight: Dp,
    onEmptyCellClick: (weekday: Int, startSection: Int) -> Unit,
) {
    val currentOnEmptyCellClick by rememberUpdatedState(onEmptyCellClick)
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(dayCount, sections, dayWidth, sectionHeight) {
                val dayWidthPx = with(density) { dayWidth.toPx() }
                val sectionHeightPx = with(density) { sectionHeight.toPx() }
                if (dayWidthPx <= 0f || sectionHeightPx <= 0f) return@pointerInput
                detectTapGestures { offset ->
                    val dayIndex = (offset.x / dayWidthPx).toInt()
                    val rowIndex = (offset.y / sectionHeightPx).toInt()
                    if (dayIndex in 0 until dayCount && rowIndex in sections.indices) {
                        currentOnEmptyCellClick(dayIndex + 1, sections[rowIndex].index)
                    }
                }
            },
    )
}

/* 表头单日列,今天列用浅层底色并换用强调色,日期取等宽数字 */
@Composable
private fun DayHeader(
    weekday: Int,
    date: LocalDate,
    isToday: Boolean,
    width: Dp,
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
                .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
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

/* 左侧节次列,每格两行: 节号与起止时间;当前节次行左侧用强调竖条标出 */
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
                        style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                        color = if (slot.index == currentSection) {
                            semantic.accentCurrent
                        } else {
                            semantic.onSurface
                        },
                        maxLines = 1,
                    )
                    Text(
                        text = TimeFormat.clockRange(slot.startMinute, slot.endMinute),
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

/* 重叠组: 同一天内节次区间经传递相交连成一组,组内保持稳定顺序 */
private data class ConflictGroup(
    val blocks: List<TimetableBlock>,
)

/* 按天切出重叠组,单块也成组;排序规则保证主块为最早开始的课次 */
private fun conflictGroupsOf(blocks: List<TimetableBlock>): List<ConflictGroup> {
    val groups = mutableListOf<ConflictGroup>()
    blocks.groupBy { it.weekday }.toSortedMap().forEach { (_, sameDay) ->
        val ordered = sameDay.sortedWith(
            compareBy(
                { it.dayClass.span.startSection },
                { it.dayClass.span.endSection },
                { it.dayClass.course.name },
                { it.dayClass.session.id },
            ),
        )
        var index = 0
        while (index < ordered.size) {
            var reach = ordered[index].dayClass.span.endSection
            var tail = index + 1
            while (tail < ordered.size && ordered[tail].dayClass.span.startSection <= reach) {
                reach = maxOf(reach, ordered[tail].dayClass.span.endSection)
                tail++
            }
            groups.add(ConflictGroup(ordered.subList(index, tail).toList()))
            index = tail
        }
    }
    return groups
}

/* 由节次序号取行下标,序号缺失时退回顺序位置 */
private fun rowIndexOf(sections: List<SectionSlot>, index: Int): Int {
    if (sections.isEmpty()) return 0
    val found = sections.indexOfFirst { it.index == index }
    return if (found >= 0) found else (index - 1).coerceIn(0, sections.size - 1)
}

/* 显示块是否覆盖当前节次: 日期必须是今天且节次区间包含当前节次 */
private fun coversCurrent(block: TimetableBlock, today: LocalDate, currentSection: Int): Boolean =
    currentSection != NO_SECTION &&
        block.date == today &&
        currentSection in block.dayClass.span.startSection..block.dayClass.span.endSection

/* 已结束: 早于今天视为结束,今天按结束分钟判定 */
private fun isEnded(date: LocalDate, endMinute: Int, today: LocalDate, nowMinute: Int): Boolean = when {
    date < today -> true
    date > today -> false
    else -> endMinute <= nowMinute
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

/* 块宽下限,重叠叠放后仍保留可辨认与可点的宽度 */
private val MIN_BLOCK_WIDTH = 24.dp

/* 单日列宽上限,大屏与横屏不再无限拉伸 */
private val MAX_DAY_COLUMN_WIDTH = 160.dp

/* 右缘渐隐提示宽度 */
private val RIGHT_HINT_WIDTH = 24.dp

/* 右缘渐隐提示的读屏文案 */
private const val RIGHT_HINT_DESC = "右侧还有日期,可横向滚动查看"

/* 节次列表头文案 */
private const val SECTION_HEADER = "节次"

/* 重叠课程叠放的最大可见层数,其余只计入角标 */
private const val MAX_STACK_LAYERS = 3

/* 叠放层间右下偏移 */
private val STACK_OFFSET = 4.dp

/* 左右滑动切周的位移阈值 */
private val SWIPE_THRESHOLD = 64.dp
