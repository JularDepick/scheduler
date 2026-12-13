package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.ui.theme.DashPattern
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.StateOpacity
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 单个课程块: 三层配色、状态透明度与按列宽逐级降级;
 * 非本周叠加虚线描边作为第二通道,当前节次在左侧立竖条;
 * 列宽不足时依次丢弃教师与周次、地点,极窄只留课程名首字,完整信息交给详情层。
 */
@Composable
fun CourseBlock(
    block: SessionBlock,
    week: Int,
    width: Dp,
    height: Dp,
    /* 整列宽度,作为降级阈值的参照 */
    columnWidth: Dp,
    ended: Boolean,
    /* 是否覆盖当前节次 */
    current: Boolean,
    conflicting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalTimetableMetrics.current
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    val palette = LocalCourseColors.current[block.course.colorKey]
    val shape = RoundedCornerShape(metrics.blockCorner)
    val outOfWeek = !block.weeks.contains(week)
    val alpha = when {
        outOfWeek -> StateOpacity.OUT_OF_WEEK
        ended -> StateOpacity.ENDED
        else -> 1f
    }
    val density = LocalDensity.current
    /* 块高可容纳的文字行数,行数不足时逐级丢弃尾部信息 */
    val capacity = with(density) {
        ((height - metrics.blockPadding * 2).toPx() / metrics.blockTextStyle.lineHeight.toPx()).toInt()
    }.coerceAtLeast(1)
    val full = width >= columnWidth * FULL_WIDTH_RATIO && capacity >= FULL_LINE_COUNT
    val withLocation = !full && width >= columnWidth * LOCATION_WIDTH_RATIO && capacity >= LOCATION_LINE_COUNT
    val showsName = width >= columnWidth * NAME_WIDTH_RATIO
    val nameMaxLines = when {
        full -> capacity - FULL_LINE_COUNT + 1
        withLocation -> capacity - LOCATION_LINE_COUNT + 1
        else -> capacity
    }.coerceAtLeast(1)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape)
            .background(palette.container)
            .then(if (current) Modifier.currentBar(metrics.currentBarWidth, semantic.accentCurrent) else Modifier)
            .then(
                if (outOfWeek) {
                    Modifier.dashedOutline(metrics.blockCorner, metrics.outOfWeekDash, semantic.outOfWeekOutline)
                } else {
                    Modifier.border(StrokeWidth.hairline, palette.border, shape)
                },
            )
            .clickable(onClick = onClick)
            .padding(metrics.blockPadding),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = if (showsName) block.course.displayName else block.course.name.take(1),
                style = metrics.blockTextStyle,
                color = palette.content,
                maxLines = if (showsName) nameMaxLines else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if ((full || withLocation) && block.location.isNotBlank()) {
                Text(
                    text = block.location,
                    style = typography.caption,
                    color = palette.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (full) {
                Text(
                    text = detailText(block),
                    style = typography.caption,
                    color = palette.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (conflicting) {
            Canvas(modifier = Modifier.align(Alignment.TopEnd).size(CONFLICT_MARK_SIZE)) {
                val path = Path().apply {
                    moveTo(size.width, 0f)
                    lineTo(0f, 0f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path = path, color = semantic.accentConflict)
            }
        }
        if (block.timeOverridden) {
            Canvas(modifier = Modifier.align(Alignment.BottomEnd).size(OVERRIDE_MARK_SIZE)) {
                drawCircle(color = palette.content, radius = size.minDimension / 2f)
            }
        }
    }
}

/* 当前节次竖条,贴块左侧满高绘制 */
private fun Modifier.currentBar(width: Dp, color: Color): Modifier = drawBehind {
    drawRect(color = color, size = Size(width.toPx(), size.height))
}

/* 非本周虚线描边,虚线度量取自网格令牌 */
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

/* 教师与周次合并为一行,教师为空时只留周次 */
private fun detailText(block: SessionBlock): String {
    val weeks = block.weeks.describe()
    val teacher = block.teacher
    return if (teacher.isBlank()) weeks else teacher + DETAIL_SEPARATOR + weeks
}

/* 满行降级阈值,相对整列宽度 */
private const val FULL_WIDTH_RATIO = 0.9f

/* 名称加地点阈值 */
private const val LOCATION_WIDTH_RATIO = 0.6f

/* 只留课程名阈值,低于此值只显示首字 */
private const val NAME_WIDTH_RATIO = 0.3f

/* 满行所需的最小行数: 名称、地点、教师与周次 */
private const val FULL_LINE_COUNT = 3

/* 名称加地点所需的最小行数 */
private const val LOCATION_LINE_COUNT = 2

/* 冲突三角标记的边长 */
private val CONFLICT_MARK_SIZE = 10.dp

/* 时间覆盖角标直径 */
private val OVERRIDE_MARK_SIZE = 6.dp

/* 教师与周次之间的分隔符 */
private const val DETAIL_SEPARATOR = " · "