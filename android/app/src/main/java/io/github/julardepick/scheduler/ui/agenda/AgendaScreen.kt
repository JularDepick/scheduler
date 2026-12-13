package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import java.time.LocalDate

/* 日程主界面,按日期分组展示安排与待办 */
@Composable
fun AgendaScreen(repository: SchedulerRepository, modifier: Modifier = Modifier) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val today = WeekMath.today()
    val todayEpochDay = today.toEpochDay()
    var editor by remember { mutableStateOf<EditorTarget?>(null) }

    val groups = remember(data.events) {
        data.events
            .sortedWith(compareBy<ScheduleEvent>({ it.epochDay }, { it.startMinute ?: 0 }))
            .groupBy { it.epochDay }
    }

    val courseNames = remember(data.courses) {
        data.courses.associate { it.id to it.name }
    }

    Column(modifier = modifier.fillMaxSize()) {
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
                EmptyHint(text = "还没有日程,点击右上角添加")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    groups.forEach { (epochDay, events) ->
                        item(key = "day-" + epochDay) {
                            DayHeader(epochDay = epochDay, isToday = epochDay == todayEpochDay)
                        }
                        items(items = events, key = { it.id }) { event ->
                            EventRow(
                                event = event,
                                courseName = event.courseId?.let { courseNames[it] },
                                onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                onEdit = {
                                    editor = EditorTarget(initial = event, defaultEpochDay = event.epochDay)
                                },
                                onDelete = {
                                    repository.deleteEvent(event.id)
                                    message.show("已删除")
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
        val deleteCurrent: () -> Unit = {
            if (editing != null) {
                repository.deleteEvent(editing.id)
                editor = null
                message.show("已删除")
            }
        }
        val deleteAction: (() -> Unit)? = if (editing == null) null else deleteCurrent
        EventEditDialog(
            initial = editing,
            defaultEpochDay = target.defaultEpochDay,
            courses = data.courses,
            onDismiss = { editor = null },
            onConfirm = { event ->
                val saved = if (event.id.isEmpty()) event.copy(id = repository.newId()) else event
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

/* 顶部工具条,展示标题、当天日期与添加入口 */
@Composable
private fun AgendaHeader(todayText: String, onAdd: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "日程", style = MaterialTheme.typography.titleLarge)
            Text(
                text = todayText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onAdd) {
            Icon(imageVector = Icons.Default.Add, contentDescription = "添加日程")
        }
    }
}

/* 分组头,展示日期与星期,当天使用强调底色 */
@Composable
private fun DayHeader(epochDay: Long, isToday: Boolean) {
    val date = LocalDate.ofEpochDay(epochDay)
    val background = if (isToday) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isToday) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(background)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TimeFormat.date(date),
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = TimeFormat.weekDay(date),
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
        if (isToday) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "今天",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold,
            )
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
    val secondaryText = buildList {
        add(timeTextOf(event))
        courseName?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (event.note.isNotBlank()) add(event.note)
    }.joinToString(" · ")
    val titleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (event.done) 0.45f else 1f)
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (event.done) 0.45f else 1f,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = event.done, onCheckedChange = onToggleDone)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = secondaryText,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryColor,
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
    return TimeFormat.clock(start) + " - " + TimeFormat.clock(end)
}
