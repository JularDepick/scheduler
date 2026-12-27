package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.DayClass
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.theme.DashPattern
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 单个课程块: 左侧课程色条加课程色浅底,名称半粗至多两行,按块高依次补充地点、教师与周次。
 * 非本周与已结束只淡化底色并改虚线描边,文字保持原色;当前课次底色左侧另加强调竖条。
 * 重叠课程以叠放为主块加右上计数角标;onClick 为空时作为背后装饰层不参与点击与读屏。
 */
@Composable
fun CourseBlock(
    dayClass: DayClass,
    week: Int,
    width: Dp,
    height: Dp,
    ended: Boolean,
    /* 是否覆盖今天当前节次 */
    current: Boolean,
    /* 保存后定位到该课程时的短暂强调 */
    highlighted: Boolean,
    /* 重叠组内课程数,大于一时显示计数角标 */
    conflictCount: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalTimetableMetrics.current
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val session = dayClass.session
    val span = dayClass.span
    val course = dayClass.course
    val palette = LocalCourseColors.current[course.colorKey]
    val shape = RoundedCornerShape(metrics.blockCorner)
    val outOfWeek = !session.weeks.contains(week) && !dayClass.adjusted
    val dimmed = outOfWeek || ended
    val density = LocalDensity.current
    val textHeight = (height - metrics.blockPadding * 2).coerceAtLeast(0.dp)
    val nameLine = with(density) { metrics.blockTextStyle.lineHeight.toPx() }
    val detailLine = with(density) { metrics.blockDetailStyle.lineHeight.toPx() }
    val textHeightPx = with(density) { textHeight.toPx() }
    /* 名称行数受块高与令牌双重限制,余量够时才补充次信息行 */
    val nameLines = (textHeightPx / nameLine).toInt()
        .coerceAtLeast(1)
        .coerceAtMost(metrics.blockNameLines.coerceAtLeast(1))
    val spareDetailLines = ((textHeightPx - nameLine * nameLines) / detailLine).toInt().coerceAtLeast(0)
    val horizontalPadding = metrics.currentBarWidth + LEFT_BAR_WIDTH + metrics.blockPadding * 2
    val charsPerLine = with(density) {
        ((width - horizontalPadding).toPx() / metrics.blockTextStyle.fontSize.toPx()).toInt()
    }
    val details = detailParts(session, dayClass.course, week, outOfWeek)
    val showsDetail = spareDetailLines > 0 && charsPerLine >= MIN_DETAIL_CHARS && details.isNotBlank()
    val container = if (dimmed) semantic.dimContainer(palette.container) else palette.container
    val description = describeClass(dayClass, week, ended, current, conflictCount)
    val weekdayName = weekdayNames.getOrNull(span.weekday - 1).orEmpty()

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(container)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics(mergeDescendants = true) { contentDescription = description }
                        .clickable(onClickLabel = CLICK_LABEL, onClick = onClick)
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .then(
                when {
                    highlighted -> Modifier.border(StrokeWidth.accentBar, semantic.accentToday, shape)
                    dimmed -> Modifier.dashedOutline(
                        corner = metrics.blockCorner,
                        dash = metrics.outOfWeekDash,
                        color = if (outOfWeek) {
                            semantic.dimOutline(semantic.outOfWeekOutline)
                        } else {
                            semantic.dimOutline(palette.border)
                        },
                    )

                    else -> Modifier.border(StrokeWidth.hairline, palette.border, shape)
                },
            ),
    ) {
        /* 当前课次竖条固定占底宽,未激活时留出同等位置保持所有块文字起点一致 */
        if (current) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(metrics.currentBarWidth)
                    .fillMaxHeight()
                    .background(semantic.accentCurrent),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = metrics.currentBarWidth)
                .width(LEFT_BAR_WIDTH)
                .fillMaxHeight()
                .background(palette.border),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = metrics.currentBarWidth + LEFT_BAR_WIDTH + metrics.blockPadding,
                    end = metrics.blockPadding,
                    top = metrics.blockPadding,
                    bottom = metrics.blockPadding,
                ),
        ) {
            Text(
                text = course.displayName,
                style = metrics.blockTextStyle,
                color = palette.content,
                maxLines = nameLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (showsDetail) {
                Text(
                    text = details,
                    style = metrics.blockDetailStyle,
                    color = palette.content,
                    maxLines = spareDetailLines.coerceAtMost(MAX_DETAIL_LINES),
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (conflictCount > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(CONFLICT_BADGE_INSET)
                    .background(semantic.accentConflict, RoundedCornerShape(Radii.pill))
                    .padding(horizontal = BADGE_PADDING_H, vertical = BADGE_PADDING_V),
            ) {
                Text(
                    text = conflictCount.toString(),
                    style = typography.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = semantic.onAccent,
                    maxLines = 1,
                )
            }
        }
        if (dayClass.adjusted || span.overridden) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(MARKER_INSET),
                horizontalArrangement = Arrangement.spacedBy(MARKER_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dayClass.adjusted) {
                    Box(
                        modifier = Modifier
                            .size(MARKER_SIZE)
                            .background(semantic.accentToday, CircleShape),
                    )
                }
                if (span.overridden) {
                    Box(
                        modifier = Modifier
                            .size(MARKER_SIZE)
                            .background(palette.content, CircleShape),
                    )
                }
            }
        }
    }
}

/* 非本周与已结束的虚线描边,虚线度量取自网格令牌 */
private fun Modifier.dashedOutline(corner: Dp, dash: DashPattern, color: Color): Modifier = drawBehind {
    val stroke = dash.width.toPx()
    val inset = stroke / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(corner.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(dash.dashLength.toPx(), dash.gapLength.toPx()),
            ),
        ),
    )
}

/* 按地点、教师、周次的顺序组织次信息,空项跳过 */
private fun detailParts(
    session: Session,
    course: Course,
    week: Int,
    outOfWeek: Boolean,
): String {
    val teacher = session.teacher.ifBlank { course.teacher }
    return buildList {
        if (session.location.isNotBlank()) add(session.location)
        if (teacher.isNotBlank()) add(teacher)
        add(session.weeks.describe())
        if (outOfWeek) add("非本周")
    }.joinToString(DETAIL_SEPARATOR)
}

/* 读屏描述,合并星期、节次、时刻、课程与全部状态 */
private fun describeClass(
    dayClass: DayClass,
    week: Int,
    ended: Boolean,
    current: Boolean,
    conflictCount: Int,
): String = buildString {
    val span = dayClass.span
    val session = dayClass.session
    val outOfWeek = !session.weeks.contains(week) && !dayClass.adjusted
    append(weekdayNames.getOrNull(span.weekday - 1).orEmpty())
    append(" 第 ")
    append(
        if (span.startSection == span.endSection) {
            span.startSection.toString()
        } else {
            span.startSection.toString() + "-" + span.endSection
        },
    )
    append(" 节 ")
    append(TimeFormat.clockRange(span.startMinute, span.endMinute))
    append(" ")
    append(dayClass.course.name)
    if (session.location.isNotBlank()) {
        append(" ")
        append(session.location)
    }
    append(" ")
    append(session.weeks.describe())
    if (outOfWeek) append(" 非本周")
    if (dayClass.movedIn) append(" 由调课移入")
    if (dayClass.adjusted) append(" 已调课")
    if (span.overridden) append(" 时间已覆盖")
    if (current) append(" 当前课次")
    if (ended) append(" 已结束")
    if (conflictCount > 1) append(" 与其它课程重叠，共 " + conflictCount + " 门")
}

/* 左侧课程色条宽度 */
private val LEFT_BAR_WIDTH = 3.dp

/* 次信息至少可容纳的字符数,低于此值只保留课程名 */
private const val MIN_DETAIL_CHARS = 2

/* 次信息最多显示行数 */
private const val MAX_DETAIL_LINES = 2

/* 位置与标记尺寸 */
private val CONFLICT_BADGE_INSET = 2.dp
private val BADGE_PADDING_H = 4.dp
private val BADGE_PADDING_V = 1.dp
private val MARKER_INSET = 3.dp
private val MARKER_GAP = 2.dp
private val MARKER_SIZE = 6.dp

/* 教师与周次之间的分隔符 */
private const val DETAIL_SEPARATOR = " · "

private const val CLICK_LABEL = "查看课程详情"
