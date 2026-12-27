package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.AdjustmentResolver
import io.github.julardepick.scheduler.domain.ScheduleClock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/*
 * 只读课程详情底部面板: 顶部块摘要与调停课入口,其后依次是课程属性、全部课次、
 * 覆盖标记与日期级调课停课记录;编辑与删除在底部动作条,删除走两段确认与撤销提示。
 */
@Composable
fun CourseDetailSheet(
    repository: SchedulerRepository,
    timetable: Timetable,
    block: TimetableBlock,
    week: Int,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onAdjust: (session: Session, originalEpochDay: Long, existing: SessionAdjustment?) -> Unit,
) {
    val data by repository.data.collectAsState()
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val message = LocalAppMessage.current
    val dayClass = block.dayClass
    val course = dayClass.course
    val span = dayClass.span
    val palette = LocalCourseColors.current[course.colorKey]
    val adjustment = dayClass.adjustment
    val originalEpochDay = adjustment?.originalEpochDay ?: block.date.toEpochDay()
    val orderedSessions = remember(data.sessions, course.id) {
        data.sessions
            .filter { it.courseId == course.id }
            .sortedWith(compareBy({ it.weekday }, { it.startSection }, { it.endSection }, { it.id }))
    }
    val sessionIds = remember(orderedSessions) { orderedSessions.map { it.id }.toSet() }
    val sessionsById = remember(orderedSessions) { orderedSessions.associateBy { it.id } }
    val records = remember(data.adjustments, sessionIds, timetable.id) {
        AdjustmentResolver.activeOf(data, timetable.id)
            .filter { it.sessionId in sessionIds }
            .sortedWith(compareBy({ it.originalEpochDay }, { it.sessionId }))
    }
    val overridden = orderedSessions.filter { it.hasOverride() }
    val hasAttributes = course.shortName.isNotBlank() ||
        course.teacher.isNotBlank() ||
        course.note.isNotBlank()

    AppSheet(
        title = course.name,
        onDismissRequest = onDismiss,
        actions = {
            ConfirmActionButton(
                label = DELETE_LABEL,
                confirmLabel = CONFIRM_DELETE_LABEL,
                onConfirm = {
                    val deletion = repository.deleteCourseWithUndo(course.id)
                    onDismiss()
                    if (deletion == null) {
                        message.show("课程已不存在")
                    } else {
                        message.showUndo(
                            text = "已删除课程「" + deletion.course.name + "」与 " +
                                deletion.sessions.size + " 个课次",
                            onUndo = { repository.restoreCourse(deletion) },
                        )
                    }
                },
                icon = AppIcons.Delete,
            )
            AppButton(
                label = EDIT_LABEL,
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(DOT_SIZE)
                    .background(palette.border, CircleShape),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = "第 " + week + " 周 · " + TimeFormat.monthDay(block.date),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            text = weekdayName(span.weekday) + " " +
                sectionsRange(span.startSection, span.endSection) + " · " +
                TimeFormat.clockRange(span.startMinute, span.endMinute),
            style = typography.heading,
            color = colors.onSurface,
        )
        val markers = buildList {
            if (dayClass.adjusted) add("已调课" to MarkerTone.Accent)
            if (span.weekday != dayClass.session.weekday) {
                add("原 " + weekdayName(dayClass.session.weekday) to MarkerTone.Neutral)
            }
            if (dayClass.movedIn) add("移入本日" to MarkerTone.Neutral)
            if (span.overridden) add("时间覆盖" to MarkerTone.Conflict)
        }
        if (markers.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                markers.forEach { (text, tone) -> MarkerChip(text = text, tone = tone) }
            }
        }
        if (!adjustment?.note.isNullOrBlank()) {
            Text(
                text = "调课备注: " + adjustment?.note.orEmpty(),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
        AppButton(
            label = if (adjustment != null) EDIT_ADJUST_LABEL else ADJUST_LABEL,
            onClick = { onAdjust(dayClass.session, originalEpochDay, adjustment) },
            tone = AppButtonTone.Secondary,
            fillWidth = true,
        )

        SectionHeading(text = SECTION_ATTRIBUTES)
        if (hasAttributes) {
            AttributeLine(label = "别名", value = course.shortName)
            AttributeLine(label = "教师", value = course.teacher)
            AttributeLine(label = "备注", value = course.note)
        } else {
            Text(
                text = "未填写别名、教师与备注",
                style = typography.body,
                color = colors.onSurfaceVariant,
            )
        }

        SectionHeading(text = SECTION_SESSIONS)
        if (orderedSessions.isEmpty()) {
            Text(text = "暂无课次", style = typography.body, color = colors.onSurfaceVariant)
        } else {
            orderedSessions.forEachIndexed { index, session ->
                if (index > 0) AppDivider()
                SessionLine(
                    session = session,
                    courseTeacher = course.teacher,
                    current = session.id == dayClass.session.id,
                )
            }
        }

        SectionHeading(text = SECTION_OVERRIDES)
        if (overridden.isEmpty()) {
            Text(
                text = "课次均沿用课程与节次表取值",
                style = typography.body,
                color = colors.onSurfaceVariant,
            )
        } else {
            overridden.forEach { session -> OverrideLine(session = session) }
        }

        SectionHeading(text = SECTION_RECORDS)
        if (records.isEmpty()) {
            Text(
                text = "暂无调课或停课记录,可在上方为当前课次添加",
                style = typography.body,
                color = colors.onSurfaceVariant,
            )
        } else {
            records.forEach { record ->
                val session = sessionsById[record.sessionId]
                if (session != null) {
                    RecordRow(
                        timetable = timetable,
                        session = session,
                        record = record,
                        onClick = { onAdjust(session, record.originalEpochDay, record) },
                    )
                }
            }
        }
    }
}

/* 分区标题 */
@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = LocalAppTypography.current.heading,
        color = LocalSemanticColors.current.onSurface,
        modifier = Modifier.padding(top = Spacing.md),
    )
}

/* 属性行,标签与取值左右分栏,值为空时整行不渲染 */
@Composable
private fun AttributeLine(label: String, value: String) {
    if (value.isBlank()) return
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
        Text(
            text = label,
            style = typography.caption,
            color = colors.onSurfaceVariant,
            modifier = Modifier.width(ATTRIBUTE_LABEL_WIDTH),
        )
        Text(
            text = value,
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/* 单条课次: 星期与节次、周次及地点教师 */
@Composable
private fun SessionLine(session: Session, courseTeacher: String, current: Boolean) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val detail = listOf(session.location, session.teacher.ifBlank { courseTeacher })
        .filter { it.isNotBlank() }
        .joinToString(DETAIL_SEPARATOR)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = weekdayName(session.weekday) + " " +
                    sectionsRange(session.startSection, session.endSection),
                style = typography.body.copy(
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (current) {
                Text(
                    text = CURRENT_MARK,
                    style = typography.caption,
                    color = colors.accentToday,
                )
            }
        }
        Text(
            text = session.weeks.describe(),
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        if (detail.isNotEmpty()) {
            Text(text = detail, style = typography.caption, color = colors.onSurfaceVariant)
        }
    }
}

/* 覆盖来源行,时间覆盖取冲突色以便与其它标记区分 */
@Composable
private fun OverrideLine(session: Session) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val parts = buildList {
        session.timeOverride?.let { add("时间 " + TimeFormat.clockRange(it.startMinute, it.endMinute)) }
        if (session.teacher.isNotBlank()) add("教师 " + session.teacher)
        if (session.note.isNotBlank()) add("备注 " + session.note)
    }
    Text(
        text = weekdayName(session.weekday) + " " +
            sectionsRange(session.startSection, session.endSection) + ": " +
            parts.joinToString("、"),
        style = typography.body,
        color = if (session.timeOverride != null) colors.accentConflict else colors.onSurface,
        modifier = Modifier.padding(vertical = Spacing.xxs),
    )
}

/* 日期级调课停课记录行,点击回填到调停课面板修改 */
@Composable
private fun RecordRow(
    timetable: Timetable,
    session: Session,
    record: SessionAdjustment,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val originalLabel = TimeFormat.monthDay(LocalDate.ofEpochDay(record.originalEpochDay)) + " " +
        weekdayName(session.weekday) + " " + sectionsRange(session.startSection, session.endSection)
    val targetLabel = if (record.kind == AdjustmentKind.CANCEL) {
        "停课"
    } else {
        val targetDay = record.targetEpochDay
        val targetSpan = targetDay?.let {
            ScheduleClock.adjustedSpan(timetable, session, it, record)
        }
        if (targetSpan == null) {
            "调课"
        } else {
            "调至 " + TimeFormat.monthDay(LocalDate.ofEpochDay(targetSpan.epochDay)) + " " +
                weekdayName(targetSpan.weekday) + " " +
                sectionsRange(targetSpan.startSection, targetSpan.endSection) + " " +
                TimeFormat.clockRange(targetSpan.startMinute, targetSpan.endMinute)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = EDIT_RECORD_LABEL, role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.sm),
    ) {
        Text(
            text = originalLabel + " · " + targetLabel,
            style = typography.body,
            color = colors.onSurface,
        )
        val subtitle = buildList {
            if (record.note.isNotBlank()) add(record.note)
            add(EDIT_RECORD_HINT)
        }.joinToString(DETAIL_SEPARATOR)
        Text(text = subtitle, style = typography.caption, color = colors.onSurfaceVariant)
    }
}

/* 覆盖标记,描边与文字同色,保证与底色可辨 */
@Composable
private fun MarkerChip(text: String, tone: MarkerTone) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val color = when (tone) {
        MarkerTone.Neutral -> colors.onSurfaceVariant
        MarkerTone.Accent -> colors.accentToday
        MarkerTone.Conflict -> colors.accentConflict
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
private enum class MarkerTone { Neutral, Accent, Conflict }

private fun Session.hasOverride(): Boolean =
    timeOverride != null || teacher.isNotBlank() || note.isNotBlank()

private fun weekdayName(weekday: Int): String =
    weekdayNames.getOrNull(weekday - 1).orEmpty()

private fun sectionsRange(start: Int, end: Int): String =
    if (start == end) {
        "第 " + start + " 节"
    } else {
        "第 " + start + "-" + end + " 节"
    }

/* 颜色圆点与属性标签宽 */
private val DOT_SIZE = 8.dp
private val ATTRIBUTE_LABEL_WIDTH = 56.dp

private const val EDIT_LABEL = "编辑课程"
private const val DELETE_LABEL = "删除课程"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val ADJUST_LABEL = "调课或停课"
private const val EDIT_ADJUST_LABEL = "修改调课或停课"
private const val SECTION_ATTRIBUTES = "课程属性"
private const val SECTION_SESSIONS = "课次"
private const val SECTION_OVERRIDES = "覆盖标记"
private const val SECTION_RECORDS = "调课与停课记录"
private const val CURRENT_MARK = "当前课次"
private const val EDIT_RECORD_LABEL = "编辑调课记录"
private const val EDIT_RECORD_HINT = "点击修改"
private const val DETAIL_SEPARATOR = " · "
