package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 只读课程详情弹层: 顶部一行块摘要,随后课程属性、课次与覆盖标记三段。
 * 分区标题取 heading,字段取 body,标签取 caption;编辑与删除是本层仅有的两个出口。
 */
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
    val ordered = sessions.sortedWith(
        compareBy({ it.weekday }, { it.startSection }, { it.endSection }, { it.id }),
    )
    val memberIds = block.sessions.map { it.id }.toSet()
    val overridden = ordered.filter { it.hasOverride() }
    val hasAttributes = course.shortName.isNotBlank() ||
        course.teacher.isNotBlank() ||
        course.note.isNotBlank()

    AppDialog(
        title = course.name,
        onDismissRequest = onDismiss,
        confirmLabel = EDIT_LABEL,
        onConfirm = onEdit,
        dismissLabel = CLOSE_LABEL,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = blockSummary(block),
                style = typography.caption,
                color = semantic.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = block.weeks.describe(),
                style = typography.caption,
                color = semantic.onSurfaceVariant,
            )
        }
        SectionHeading(text = SECTION_ATTRIBUTES)
        if (hasAttributes) {
            AttributeLine(label = "别名", value = course.shortName)
            AttributeLine(label = "教师", value = course.teacher)
            AttributeLine(label = "备注", value = course.note)
        } else {
            Text(
                text = "课程属性未填写",
                style = typography.body,
                color = semantic.onSurfaceVariant,
            )
        }
        SectionHeading(text = SECTION_SESSIONS)
        if (ordered.isEmpty()) {
            Text(text = "暂无课次", style = typography.body, color = semantic.onSurfaceVariant)
        } else {
            ordered.forEach { session ->
                SessionLine(
                    session = session,
                    courseTeacher = course.teacher,
                    member = session.id in memberIds,
                )
            }
        }
        SectionHeading(text = SECTION_OVERRIDES)
        if (overridden.isEmpty()) {
            Text(
                text = "课次均沿用课程与节次表取值",
                style = typography.body,
                color = semantic.onSurfaceVariant,
            )
        } else {
            overridden.forEach { session -> OverrideLine(session = session) }
        }
        ConfirmActionButton(
            label = DELETE_LABEL,
            confirmLabel = CONFIRM_DELETE_LABEL,
            onConfirm = onDelete,
            icon = Icons.Default.Delete,
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}

/* 分区标题 */
@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = LocalAppTypography.current.heading,
        color = LocalSemanticColors.current.onSurface,
        modifier = Modifier.padding(top = Spacing.sm),
    )
}

/* 属性行,标签在上取值在下,值为空时整行不渲染 */
@Composable
private fun AttributeLine(label: String, value: String) {
    if (value.isBlank()) return
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = typography.caption, color = semantic.onSurfaceVariant)
        Text(text = value, style = typography.body, color = semantic.onSurface)
    }
}

/* 单条课次: 星期与节次、地点与教师、周次与覆盖标记 */
@Composable
private fun SessionLine(session: Session, courseTeacher: String, member: Boolean) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val detail = listOf(session.location, session.teacher.ifBlank { courseTeacher })
        .filter { it.isNotBlank() }
        .joinToString(DETAIL_SEPARATOR)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = weekdayName(session.weekday) + " " + sectionsText(session),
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
        if (member) {
            Row(
                modifier = Modifier.padding(top = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                MarkerChip(text = MEMBER_MARK, tone = MarkerTone.Neutral)
                if (session.timeOverride != null) MarkerChip(text = TIME_MARK, tone = MarkerTone.Conflict)
                if (session.teacher.isNotBlank()) MarkerChip(text = TEACHER_MARK, tone = MarkerTone.Neutral)
                if (session.note.isNotBlank()) MarkerChip(text = NOTE_MARK, tone = MarkerTone.Neutral)
            }
        }
    }
}

/* 覆盖来源行,时间覆盖取冲突色以便与其它标记区分 */
@Composable
private fun OverrideLine(session: Session) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val parts = buildList {
        session.timeOverride?.let { add("时间 " + TimeFormat.clockRange(it.startMinute, it.endMinute)) }
        if (session.teacher.isNotBlank()) add("教师 " + session.teacher)
        if (session.note.isNotBlank()) add("备注 " + session.note)
    }
    Text(
        text = weekdayName(session.weekday) + " " + sectionsText(session) + ": " + parts.joinToString("、"),
        style = typography.body,
        color = if (session.timeOverride != null) semantic.accentConflict else semantic.onSurface,
    )
}

/* 覆盖标记,描边与文字同色,保证与底色可辨 */
@Composable
private fun MarkerChip(text: String, tone: MarkerTone) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val color = when (tone) {
        MarkerTone.Neutral -> semantic.onSurfaceVariant
        MarkerTone.Conflict -> semantic.accentConflict
    }
    val shape = RoundedCornerShape(Radii.control)
    Text(
        text = text,
        style = typography.caption,
        color = color,
        modifier = Modifier
            .border(StrokeWidth.hairline, color, shape)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
    )
}

/* 标记语义 */
private enum class MarkerTone { Neutral, Conflict }

/* 块摘要,星期与节次区间 */
private fun blockSummary(block: SessionBlock): String = buildString {
    append(weekdayName(block.weekday))
    append(" ")
    if (block.startSection == block.endSection) {
        append("第 " + block.startSection + " 节")
    } else {
        append("第 " + block.startSection + "-" + block.endSection + " 节")
    }
}

private fun Session.hasOverride(): Boolean =
    timeOverride != null || teacher.isNotBlank() || note.isNotBlank()

private fun sectionsText(session: Session): String =
    if (session.startSection == session.endSection) {
        "第 " + session.startSection + " 节"
    } else {
        "第 " + session.startSection + "-" + session.endSection + " 节"
    }

private fun weekdayName(weekday: Int): String = weekdayNames.getOrNull(weekday - 1).orEmpty()

private const val EDIT_LABEL = "编辑"
private const val CLOSE_LABEL = "关闭"
private const val DELETE_LABEL = "删除课程"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val SECTION_ATTRIBUTES = "课程属性"
private const val SECTION_SESSIONS = "课次"
private const val SECTION_OVERRIDES = "覆盖标记"
private const val MEMBER_MARK = "当前块"
private const val TIME_MARK = "时间覆盖"
private const val TEACHER_MARK = "教师覆盖"
private const val NOTE_MARK = "备注覆盖"
private const val DETAIL_SEPARATOR = " · "
