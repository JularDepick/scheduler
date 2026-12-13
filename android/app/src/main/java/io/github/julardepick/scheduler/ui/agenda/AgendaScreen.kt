package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StateOpacity
import java.time.LocalDate

/* 日程主界面,按日期分组展示安排与待办 */
@Composable
fun AgendaScreen(repository: SchedulerRepository, modifier: Modifier = Modifier) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val today = WeekMath.today()
    val todayEpochDay = today.toEpochDay()
    var editor by remember { mutableStateOf<EditorTarget?>(null) }

    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val courses = remember(data.courses, timetable?.id) {
        if (timetable == null) emptyList() else TimetableQuery.coursesOf(data, timetable.id)
    }
    val groups = remember(data.events) {
        data.events
            .sortedWith(compareBy<ScheduleEvent>({ it.epochDay }, { it.startMinute ?: 0 }))
            .groupBy { it.epochDay }
    }

    /* 课程名统一由查询层解析,课程被删除后回落为空 */
    fun courseNameOf(event: ScheduleEvent): String? =
        event.courseId?.let { id -> TimetableQuery.courseOf(data, id)?.name }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        AgendaHeader(
            todayText = TimeFormat.date(today) + " " + TimeFormat.weekDay(today),
            onAdd = { editor = EditorTarget(initial = null, defaultEpochDay = todayEpochDay) },
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (groups.isEmpty()) {
                EmptyHint(
                    text = "还没有日程,可先添加一条",
                    actionLabel = "添加日程",
                    onAction = { editor = EditorTarget(initial = null, defaultEpochDay = todayEpochDay) },
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    groups.entries.forEachIndexed { index, entry ->
                        val epochDay = entry.key
                        val events = entry.value
                        item(key = "day-" + epochDay) {
                            DayHeader(
                                epochDay = epochDay,
                                isToday = epochDay == todayEpochDay,
                                showDivider = index > 0,
                            )
                        }
                        items(items = events, key = { it.id }) { event ->
                            EventRow(
                                event = event,
                                courseName = courseNameOf(event),
                                onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                onEdit = {
                                    editor = EditorTarget(initial = event, defaultEpochDay = event.epochDay)
                                },
                                onDelete = {
                                    repository.deleteEvent(event.id)
                                    message.show("已删除日程")
                                },
                            )
                        }
                    }
                }
            }
        }
        AuthorFooter()
    }

    val target = editor
    if (target != null) {
        val editing = target.initial
        val deleteAction: (() -> Unit)? = if (editing == null) {
            null
        } else {
            {
                repository.deleteEvent(editing.id)
                editor = null
                message.show("已删除日程")
            }
        }
        EventEditDialog(
            initial = editing,
            defaultEpochDay = target.defaultEpochDay,
            courses = courses,
            onDismiss = { editor = null },
            onConfirm = { event ->
                val saved = if (event.id.isEmpty()) event.copy(id = repository.newId(EVENT_ID_PREFIX)) else event
                repository.upsertEvent(saved)
                editor = null
                message.show(if (editing == null) "已添加日程" else "已保存日程")
            },
            onDelete = deleteAction,
        )
    }
}

/* 编辑中的日程目标,初始事项为空表示新增 */
private data class EditorTarget(
    val initial: ScheduleEvent?,
    val defaultEpochDay: Long,
)

/* 顶部工具条,标题与当天日期在左,圆形主色按钮在右 */
@Composable
private fun AgendaHeader(todayText: String, onAdd: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(text = "日程", style = typography.title, color = colors.onSurface)
            Text(text = todayText, style = typography.caption, color = colors.onSurfaceVariant)
        }
        FilledIconButton(
            onClick = onAdd,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.accentToday,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = "添加日程")
        }
    }
}

/* 日期分组头,日期、星期与今天标签压缩在一行 */
@Composable
private fun DayHeader(epochDay: Long, isToday: Boolean, showDivider: Boolean) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val date = LocalDate.ofEpochDay(epochDay)
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDivider) {
            HorizontalDivider(
                color = colors.outlineVariant,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        } else {
            Spacer(modifier = Modifier.height(Spacing.sm))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = TimeFormat.date(date), style = typography.label, color = colors.onSurface)
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = TimeFormat.weekDay(date),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            if (isToday) {
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = "今天",
                    style = typography.micro,
                    color = colors.accentToday,
                    modifier = Modifier
                        .background(colors.todayTint, RoundedCornerShape(Radii.xs))
                        .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
                )
            }
        }
    }
}

/* 单条日程,左侧切换完成状态,右侧提供编辑与删除 */
@Composable
private fun EventRow(
    event: ScheduleEvent,
    courseName: String?,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val secondaryText = buildList {
        add(timeTextOf(event))
        courseName?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (event.note.isNotBlank()) add(event.note)
    }.joinToString(" · ")
    val alpha = if (event.done) StateOpacity.ENDED else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.xs, end = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = event.done, onCheckedChange = onToggleDone)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = event.title,
                style = typography.body,
                color = colors.onSurface.copy(alpha = alpha),
                textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = secondaryText,
                style = typography.caption,
                color = colors.onSurfaceVariant.copy(alpha = alpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Default.Edit, contentDescription = "编辑日程")
        }
        ConfirmActionButton(label = "删除", confirmLabel = "确认删除", onConfirm = onDelete)
    }
}

/* 日程的时间文本,全天事项单独表述 */
private fun timeTextOf(event: ScheduleEvent): String {
    if (event.isAllDay) return "全天"
    val start = event.startMinute ?: return "全天"
    val end = event.endMinute ?: return TimeFormat.clock(start)
    return TimeFormat.clockRange(start, end)
}

/* 日程标识前缀 */
private const val EVENT_ID_PREFIX = "e"
