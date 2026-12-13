package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.TermSettings
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.theme.CoursePalette
import io.github.julardepick.scheduler.ui.theme.TimetableMetrics
import java.time.LocalDate

/* 课程表网格,左侧节次栏,右侧按天分列,课程块绝对定位覆盖对应节次 */
@Composable
fun TimetableGrid(
    term: TermSettings,
    courses: List<Course>,
    week: Int,
    showWeekend: Boolean,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val dayCount = if (showWeekend) 7 else 5
        val fitDayWidth = if (maxWidth.value.isFinite()) {
            (maxWidth - TimetableMetrics.sectionColumnWidth) / dayCount
        } else {
            TimetableMetrics.dayColumnWidth
        }
        val dayWidth = if (fitDayWidth > TimetableMetrics.dayColumnWidth) {
            fitDayWidth
        } else {
            TimetableMetrics.dayColumnWidth
        }
        GridBody(
            term = term,
            courses = courses,
            week = week,
            dayCount = dayCount,
            dayWidth = dayWidth,
            onCourseClick = onCourseClick,
        )
    }
}

/* 网格主体,横向与纵向都可滚动 */
@Composable
private fun GridBody(
    term: TermSettings,
    courses: List<Course>,
    week: Int,
    dayCount: Int,
    dayWidth: Dp,
    onCourseClick: (Course) -> Unit,
) {
    val sections = term.sections
    val today = WeekMath.today()
    val horizontalState = rememberScrollState()
    val verticalState = rememberScrollState()
    val rowCount = sections.size.coerceAtLeast(1)
    val gridHeight = TimetableMetrics.sectionHeight * rowCount
    val dayAreaWidth = dayWidth * dayCount
    val totalWidth = TimetableMetrics.sectionColumnWidth + dayAreaWidth
    val visibleCourses = courses.filter { it.weekday in 1..dayCount && it.weeks.contains(week) }
    val blockLayouts = layoutCourses(visibleCourses, dayCount)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(horizontalState)
            .verticalScroll(verticalState),
    ) {
        Column(modifier = Modifier.width(totalWidth)) {
            GridHeader(term = term, week = week, dayCount = dayCount, dayWidth = dayWidth, today = today)
            Row(modifier = Modifier.width(totalWidth).height(gridHeight)) {
                SectionColumn(sections = sections)
                Box(modifier = Modifier.width(dayAreaWidth).height(gridHeight)) {
                    GridLines(sections = sections, dayCount = dayCount, dayWidth = dayWidth)
                    blockLayouts.forEach { layout ->
                        CourseBlock(
                            course = layout.course,
                            sections = sections,
                            dayWidth = dayWidth,
                            columnWidth = dayWidth / layout.columnCount,
                            columnIndex = layout.columnIndex,
                            onClick = { onCourseClick(layout.course) },
                        )
                    }
                    if (visibleCourses.isEmpty()) {
                        Text(
                            text = EMPTY_HINT,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

/* 表头,显示星期与当天日期,今天高亮 */
@Composable
private fun GridHeader(
    term: TermSettings,
    week: Int,
    dayCount: Int,
    dayWidth: Dp,
    today: LocalDate,
) {
    Row(modifier = Modifier.height(TimetableMetrics.headerHeight)) {
        Box(
            modifier = Modifier
                .width(TimetableMetrics.sectionColumnWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "节次",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        for (weekday in 1..dayCount) {
            val date = WeekMath.dateOf(week, weekday, term.startEpochDay)
            val isToday = date == today
            Column(
                modifier = Modifier
                    .width(dayWidth)
                    .fillMaxHeight()
                    .background(
                        if (isToday) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = weekdayNames[weekday - 1],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = TimeFormat.monthDay(date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/* 左侧节次栏,显示节次序号与开始时间 */
@Composable
private fun SectionColumn(sections: List<SectionSlot>) {
    Column(modifier = Modifier.width(TimetableMetrics.sectionColumnWidth)) {
        sections.forEach { slot ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TimetableMetrics.sectionHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = slot.index.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = TimeFormat.clock(slot.startMinute),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

/* 网格分隔线 */
@Composable
private fun GridLines(sections: List<SectionSlot>, dayCount: Int, dayWidth: Dp) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = Modifier.fillMaxSize()) {
        val stroke = 1.dp.toPx()
        val rowHeight = TimetableMetrics.sectionHeight.toPx()
        val columnWidth = dayWidth.toPx()
        for (row in 0..sections.size) {
            val y = rowHeight * row
            drawLine(
                color = lineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
            )
        }
        for (day in 0..dayCount) {
            val x = columnWidth * day
            drawLine(
                color = lineColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = stroke,
            )
        }
    }
}

/* 课程块,按起止节次覆盖对应行,重叠课程在列内横向分列 */
@Composable
private fun CourseBlock(
    course: Course,
    sections: List<SectionSlot>,
    dayWidth: Dp,
    columnWidth: Dp,
    columnIndex: Int,
    onClick: () -> Unit,
) {
    val startRow = rowIndexOf(sections, course.startSection)
    val endRow = rowIndexOf(sections, course.endSection).coerceAtLeast(startRow)
    val rows = endRow - startRow + 1
    val blockWidth = (columnWidth - TimetableMetrics.blockGap * 2).coerceAtLeast(1.dp)
    val blockHeight = TimetableMetrics.sectionHeight * rows - TimetableMetrics.blockGap * 2
    val narrow = columnWidth < NARROW_COLUMN_WIDTH
    val veryNarrow = columnWidth < VERY_NARROW_COLUMN_WIDTH
    /* 高度不足以再放一行时不显示地点,避免文字被裁切 */
    val showLocation = !veryNarrow && course.location.isNotBlank() && (!narrow || rows >= 2)
    val container = CoursePalette.container(course.colorIndex)
    val content = CoursePalette.content(course.colorIndex)

    Column(
        modifier = Modifier
            .offset(
                x = dayWidth * (course.weekday - 1) + columnWidth * columnIndex + TimetableMetrics.blockGap,
                y = TimetableMetrics.sectionHeight * startRow + TimetableMetrics.blockGap,
            )
            .width(blockWidth)
            .height(blockHeight)
            .clip(RoundedCornerShape(TimetableMetrics.blockCorner))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = if (narrow) 2.dp else 5.dp, vertical = 3.dp),
    ) {
        Text(
            text = if (veryNarrow) course.name.take(1) else course.name,
            style = if (narrow) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.labelMedium
            },
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = if (veryNarrow) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (showLocation) {
            Text(
                text = course.location,
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* 课程块的横向分列位置 */
private data class BlockLayout(
    val course: Course,
    val columnIndex: Int,
    val columnCount: Int,
)

/* 按天对课程做重叠分组,组内按起始节次排序后等分列宽 */
private fun layoutCourses(courses: List<Course>, dayCount: Int): List<BlockLayout> {
    val layouts = mutableListOf<BlockLayout>()
    for (weekday in 1..dayCount) {
        val dayCourses = courses
            .filter { it.weekday == weekday }
            .sortedWith(compareBy({ it.startSection }, { it.endSection }))
        var cursor = 0
        while (cursor < dayCourses.size) {
            val group = mutableListOf<Course>()
            var groupEnd = dayCourses[cursor].endSection
            group.add(dayCourses[cursor])
            var probe = cursor + 1
            /* 区间相交即并入同组,并集端点随组扩张形成传递合并 */
            while (probe < dayCourses.size && dayCourses[probe].startSection <= groupEnd) {
                group.add(dayCourses[probe])
                groupEnd = maxOf(groupEnd, dayCourses[probe].endSection)
                probe++
            }
            group.forEachIndexed { index, course ->
                layouts.add(BlockLayout(course = course, columnIndex = index, columnCount = group.size))
            }
            cursor = probe
        }
    }
    return layouts
}

/* 由节次序号取行下标,序号缺失时退回顺序位置 */
private fun rowIndexOf(sections: List<SectionSlot>, index: Int): Int {
    if (sections.isEmpty()) return 0
    val found = sections.indexOfFirst { it.index == index }
    if (found >= 0) return found
    return (index - 1).coerceIn(0, sections.size - 1)
}

/* 空周提示文案 */
private const val EMPTY_HINT = "本周暂无课程,点右上角添加"

/* 窄列阈值,低于此宽度缩小字号并隐藏地点 */
private val NARROW_COLUMN_WIDTH = 56.dp

/* 极窄列阈值,低于此宽度只显示课程名首字 */
private val VERY_NARROW_COLUMN_WIDTH = 40.dp