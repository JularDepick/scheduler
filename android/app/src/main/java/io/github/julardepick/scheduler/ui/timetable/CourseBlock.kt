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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.ui.theme.DashPattern
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 单个课程块: 底色取课程色,非本周与已结束只淡化底色并改虚线描边,文字保持原色。
 * 可容纳行数由块高与 metrics.blockNameLines / blockDetailLines 共同决定,
 * 名称至少两行,次信息至多一行,再窄只保留名称并由省略号收尾。
 */
@Composable
fun CourseBlock(
    block: SessionBlock,
    week: Int,
    width: Dp,
    height: Dp,
    ended: Boolean,
    /* 是否覆盖当前节次 */
    current: Boolean,
    conflicting: Boolean,
    /* 保存后定位到该课程时的短暂强调 */
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalTimetableMetrics.current
    val semantic = LocalSemanticColors.current
    val palette = LocalCourseColors.current[block.course.colorKey]
    val shape = RoundedCornerShape(metrics.blockCorner)
    val outOfWeek = !block.weeks.contains(week)
    val dimmed = outOfWeek || ended
    val density = LocalDensity.current
    val textHeight = (height - metrics.blockPadding * 2).coerceAtLeast(0.dp)
    val nameLine = with(density) { metrics.blockTextStyle.lineHeight.toPx() }
    val detailLine = with(density) { metrics.blockDetailStyle.lineHeight.toPx() }
    val textHeightPx = with(density) { textHeight.toPx() }
    /* 名称行数受块高与令牌双重限制,余量够一行次信息时才显示次信息 */
    val nameLines = (textHeightPx / nameLine).toInt()
        .coerceIn(1, metrics.blockNameLines.coerceAtLeast(1))
    val detailLines = if (metrics.blockDetailLines >= 1 &&
        textHeightPx - nameLine * nameLines >= detailLine
    ) {
        1
    } else {
        0
    }
    val charsPerLine = with(density) {
        ((width - metrics.blockPadding * 2).toPx() / metrics.blockTextStyle.fontSize.toPx()).toInt()
    }
    val detail = block.location.ifBlank { detailText(block) }
    val showsDetail = detailLines > 0 && charsPerLine >= MIN_DETAIL_CHARS && detail.isNotBlank()
    val container = if (dimmed) semantic.dimContainer(palette.container) else palette.container
    val description = describeBlock(block, outOfWeek, ended, conflicting)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(container)
            .then(if (current) Modifier.currentBar(metrics.currentBarWidth, semantic.accentCurrent) else Modifier)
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
            )
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(onClickLabel = CLICK_LABEL, onClick = onClick)
            .padding(metrics.blockPadding),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = block.course.displayName,
                style = metrics.blockTextStyle,
                color = palette.content,
                maxLines = nameLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (showsDetail) {
                Text(
                    text = detail,
                    style = metrics.blockDetailStyle,
                    color = palette.content,
                    maxLines = detailLines,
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

/* 教师与周次合并为一行,教师为空时只留周次 */
private fun detailText(block: SessionBlock): String {
    val weeks = block.weeks.describe()
    val teacher = block.teacher
    return if (teacher.isBlank()) weeks else teacher + DETAIL_SEPARATOR + weeks
}

/* 读屏描述,把星期、节次与状态一并读出,避免逐块朗读碎片 */
private fun describeBlock(
    block: SessionBlock,
    outOfWeek: Boolean,
    ended: Boolean,
    conflicting: Boolean,
): String = buildString {
    append(weekdayNames.getOrNull(block.weekday - 1).orEmpty())
    append(" 第 ")
    append(
        if (block.startSection == block.endSection) {
            block.startSection.toString()
        } else {
            block.startSection.toString() + "-" + block.endSection
        },
    )
    append(" 节 ")
    append(block.course.name)
    if (block.location.isNotBlank()) {
        append(" ")
        append(block.location)
    }
    append(" ")
    append(block.weeks.describe())
    when {
        outOfWeek -> append(" 非本周")
        ended -> append(" 已结束")
    }
    if (conflicting) append(" 与其它课程时间重叠")
}

/* 次信息至少可容纳的字符数,低于此值只保留课程名 */
private const val MIN_DETAIL_CHARS = 3

/* 冲突三角标记的边长 */
private val CONFLICT_MARK_SIZE = 10.dp

/* 时间覆盖角标直径 */
private val OVERRIDE_MARK_SIZE = 6.dp

/* 教师与周次之间的分隔符 */
private const val DETAIL_SEPARATOR = " · "

private const val CLICK_LABEL = "查看课程详情"
