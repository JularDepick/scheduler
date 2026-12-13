package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 只读课程详情弹层,按课程属性、课次列表与覆盖标记三段排布;
 * 编辑与删除是本层仅有的两个显式出口,删除沿用三秒二次确认。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailSheet(
    course: Course,
    block: SessionBlock,
    sessions: List<Session>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val palette = LocalCourseColors.current[course.colorKey]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ordered = sessions.sortedWith(
        compareBy({ it.weekday }, { it.startSection }, { it.endSection }, { it.id }),
    )
    val memberIds = block.sessions.map { it.id }.toSet()
    val overridden = ordered.filter { it.hasOverride() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantic.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.lg)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(COLOR_DOT_SIZE)
                        .clip(CircleShape)
                        .background(palette.container)
                        .border(StrokeWidth.hairline, palette.border, CircleShape),
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(text = course.name, style = typography.heading, color = semantic.onSurface)
            }
            SectionTitle(text = "课程属性")
            AttributeLine(label = "别名", value = course.shortName)
            AttributeLine(label = "教师", value = course.teacher)
            AttributeLine(label = "备注", value = course.note)
            SectionTitle(text = "课次列表")
            ordered.forEach { session ->
                SessionRow(
                    session = session,
                    courseTeacher = course.teacher,
                    member = session.id in memberIds,
                )
            }
            SectionTitle(text = "覆盖标记")
            if (overridden.isEmpty()) {
                Text(
                    text = "课次全部沿用课程与节次表取值",
                    style = typography.caption,
                    color = semantic.onSurfaceVariant,
                )
            } else {
                overridden.forEach { session ->
                    Text(
                        text = overrideSummary(session),
                        style = typography.caption,
                        color = semantic.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.xxs),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onEdit) {
                    Text(text = "编辑", style = typography.label, color = semantic.onSurface)
                }
                ConfirmActionButton(
                    label = "删除",
                    confirmLabel = "确认删除",
                    onConfirm = onDelete,
                )
            }
        }
    }
}

/* 分段标题 */
@Composable
private fun SectionTitle(text: String) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Text(
        text = text,
        style = typography.label,
        color = semantic.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.xs),
    )
}

/* 属性行,值为空时整行不渲染 */
@Composable
private fun AttributeLine(label: String, value: String) {
    if (value.isBlank()) return
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
        Text(
            text = label,
            style = typography.body,
            color = semantic.onSurfaceVariant,
            modifier = Modifier.width(ATTRIBUTE_LABEL_WIDTH),
        )
        Text(
            text = value,
            style = typography.body,
            color = semantic.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/* 单条课次: 星期与节次、地点与教师、周次与覆盖标记 */
@Composable
private fun SessionRow(session: Session, courseTeacher: String, member: Boolean) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val detail = listOf(session.location, session.teacher.ifBlank { courseTeacher })
        .filter { it.isNotBlank() }
        .joinToString(DETAIL_SEPARATOR)
    val markers = buildList {
        if (member) add("当前块")
        if (session.timeOverride != null) add("时间覆盖")
        if (session.teacher.isNotBlank()) add("教师覆盖")
        if (session.note.isNotBlank()) add("备注覆盖")
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = weekdayName(session.weekday) + " 第 " + sectionText(session) + " 节",
                style = typography.body,
                color = semantic.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = session.weeks.describe(),
                style = typography.caption,
                color = semantic.onSurfaceVariant,
            )
        }
        if (detail.isNotEmpty()) {
            Text(text = detail, style = typography.caption, color = semantic.onSurfaceVariant)
        }
        if (markers.isNotEmpty()) {
            Row(modifier = Modifier.padding(top = Spacing.xxs)) {
                markers.forEach { marker ->
                    MarkerChip(text = marker)
                    Spacer(modifier = Modifier.width(Spacing.xs))
                }
            }
        }
    }
}

/* 覆盖标记的小标签 */
@Composable
private fun MarkerChip(text: String) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Text(
        text = text,
        style = typography.caption,
        color = semantic.onSurfaceVariant,
        modifier = Modifier
            .background(semantic.surfaceVariant, RoundedCornerShape(Radii.sm))
            .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
    )
}

/* 覆盖来源摘要,逐条列出被覆盖的字段与取值 */
private fun overrideSummary(session: Session): String {
    val parts = buildList {
        session.timeOverride?.let {
            add("时间 " + TimeFormat.clockRange(it.startMinute, it.endMinute))
        }
        if (session.teacher.isNotBlank()) add("教师 " + session.teacher)
        if (session.note.isNotBlank()) add("备注 " + session.note)
    }
    return weekdayName(session.weekday) + " 第 " + sectionText(session) + " 节: " + parts.joinToString("、")
}

private fun Session.hasOverride(): Boolean =
    timeOverride != null || teacher.isNotBlank() || note.isNotBlank()

private fun sectionText(session: Session): String =
    if (session.startSection == session.endSection) {
        session.startSection.toString()
    } else {
        session.startSection.toString() + "-" + session.endSection
    }

private fun weekdayName(weekday: Int): String = weekdayNames.getOrNull(weekday - 1).orEmpty()

/* 配色示意点直径 */
private val COLOR_DOT_SIZE = 14.dp

/* 属性标签列宽 */
private val ATTRIBUTE_LABEL_WIDTH = 64.dp

private const val DETAIL_SEPARATOR = " · "
