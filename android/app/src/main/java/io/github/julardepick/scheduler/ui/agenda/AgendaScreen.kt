package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.components.rememberToday
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/*
 * 日程页。按日期分组展示日程,行内只保留完成标记与更多菜单;
 * 顶部以一行状态替代与底部标签同名的标题。
 */
@Composable
fun AgendaScreen(
    repository: SchedulerRepository,
    onOpenTimetable: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val today = rememberToday()
    val todayEpochDay = today.toEpochDay()
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var menuEventId by rememberSaveable { mutableStateOf<String?>(null) }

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

    fun openEditor(event: ScheduleEvent?) {
        editorEventId = event?.id
        editorDay = event?.epochDay ?: todayEpochDay
        editorOpen = true
    }

    /* 删除后保留一条可撤销的提示,撤销走同一写入通路 */
    fun deleteEvent(event: ScheduleEvent) {
        repository.deleteEvent(event.id)
        menuEventId = null
        editorOpen = false
        editorEventId = null
        message.showUndo(
            text = "已删除日程「" + event.title + "」",
            onUndo = { repository.upsertEvent(event) },
        )
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth)
            .background(colors.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = statusTextOf(today, timetable),
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AppIconButton(
                icon = Icons.Default.Add,
                contentDescription = "添加日程",
                onClick = { openEditor(null) },
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (groups.isEmpty()) {
                EmptyHint(
                    text = "还没有日程",
                    actionLabel = "添加日程",
                    onAction = { openEditor(null) },
                    secondaryLabel = "查看课表",
                    onSecondary = onOpenTimetable,
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    groups.entries.forEach { entry ->
                        val epochDay = entry.key
                        val events = entry.value
                        item(key = "day-" + epochDay) {
                            DayHeader(
                                epochDay = epochDay,
                                isToday = epochDay == todayEpochDay,
                            )
                        }
                        items(items = events, key = { it.id }) { event ->
                            EventRow(
                                event = event,
                                courseName = courseNameOf(event),
                                onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                onEdit = { openEditor(event) },
                                onMore = { menuEventId = event.id },
                            )
                        }
                    }
                }
            }
        }
    }

    val menuEvent = menuEventId?.let { id -> data.events.firstOrNull { it.id == id } }
    if (menuEvent != null) {
        AppDialog(
            title = menuEvent.title,
            onDismissRequest = { menuEventId = null },
            confirmLabel = "编辑",
            onConfirm = {
                menuEventId = null
                openEditor(menuEvent)
            },
        ) {
            Text(
                text = secondaryTextOf(menuEvent, courseNameOf(menuEvent)),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            ConfirmActionButton(
                label = "删除日程",
                confirmLabel = "确认删除",
                onConfirm = { deleteEvent(menuEvent) },
            )
        }
    }

    if (editorOpen) {
        val editing = editorEventId?.let { id -> data.events.firstOrNull { it.id == id } }
        val deleteAction: (() -> Unit)? = if (editing == null) {
            null
        } else {
            { deleteEvent(editing) }
        }
        EventEditDialog(
            initial = editing,
            defaultEpochDay = editorDay,
            courses = courses,
            onDismiss = {
                editorOpen = false
                editorEventId = null
            },
            onConfirm = { event ->
                val saved = if (event.id.isEmpty()) {
                    event.copy(id = repository.newId(EVENT_ID_PREFIX))
                } else {
                    event
                }
                repository.upsertEvent(saved)
                editorOpen = false
                editorEventId = null
                message.show(if (editing == null) "已添加日程" else "已保存日程")
            },
            onDelete = deleteAction,
        )
    }
}

/* 顶部状态行,陈述日期、星期与所处周次 */
private fun statusTextOf(today: LocalDate, timetable: Timetable?): String {
    val base = TimeFormat.monthDay(today) + " " + TimeFormat.weekDay(today)
    if (timetable == null) return base
    val week = WeekMath.weekOf(today, timetable.startEpochDay)
    return if (week in 1..timetable.totalWeeks) base + " · 第 " + week + " 周" else base
}

/* 日期分组头,左侧 2dp 强调竖条把分组层级与事件标题拉开 */
@Composable
private fun DayHeader(epochDay: Long, isToday: Boolean) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val date = LocalDate.ofEpochDay(epochDay)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(StrokeWidth.accentBar)
                .height(GROUP_BAR_HEIGHT)
                .background(colors.accentToday),
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = TimeFormat.monthDay(date),
            style = typography.label,
            color = colors.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = TimeFormat.weekDay(date),
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        if (isToday) {
            Spacer(modifier = Modifier.width(Spacing.xs))
            Box(
                modifier = Modifier
                    .size(TODAY_DOT_SIZE)
                    .background(colors.accentToday, CircleShape),
            )
        }
    }
}

/* 单条日程: 行首完成标记,行尾更多菜单,标题整行进入编辑 */
@Composable
private fun EventRow(
    event: ScheduleEvent,
    courseName: String?,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.rowHeight)
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "编辑日程",
                onClick = onEdit,
            )
            .padding(start = Spacing.xs, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DoneMark(done = event.done, onToggle = onToggleDone)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = event.title,
                style = typography.body,
                color = colors.onSurface,
                textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = secondaryTextOf(event, courseName),
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "更多操作",
            onClick = onMore,
        )
    }
}

/* 行首完成标记,命中区 48dp,视觉为 22dp 圆环或实心加对勾 */
@Composable
private fun DoneMark(done: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = LocalSemanticColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Box(
        modifier = Modifier
            .size(Control.touchTarget)
            .toggleable(
                value = done,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onToggle,
            )
            .semantics { stateDescription = if (done) STATE_DONE else STATE_UNDONE },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(MARK_SIZE)
                .background(if (done) colors.accentToday else Color.Transparent, CircleShape)
                .background(pressedColor, CircleShape)
                .border(StrokeWidth.focus, if (done) colors.accentToday else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(CHECK_SIZE),
                )
            }
        }
    }
}

/* 时间、课程与备注合成的次行文本 */
private fun secondaryTextOf(event: ScheduleEvent, courseName: String?): String = buildList {
    add(timeTextOf(event))
    courseName?.takeIf { it.isNotBlank() }?.let { add(it) }
    if (event.note.isNotBlank()) add(event.note)
}.joinToString(" · ")

/* 日程的时间文本,全天事项单独表述 */
private fun timeTextOf(event: ScheduleEvent): String {
    if (event.isAllDay) return TEXT_ALL_DAY
    val start = event.startMinute ?: return TEXT_ALL_DAY
    val end = event.endMinute ?: return TimeFormat.clock(start)
    return TimeFormat.clockRange(start, end)
}

/* 日程标识前缀 */
private const val EVENT_ID_PREFIX = "e"

/* 文案与读屏状态 */
private const val TEXT_ALL_DAY = "全天"
private const val STATE_DONE = "已完成"
private const val STATE_UNDONE = "未完成"

/* 标记与分组竖条尺寸 */
private val MARK_SIZE = 22.dp
private val CHECK_SIZE = 16.dp
private val TODAY_DOT_SIZE = 6.dp
private val GROUP_BAR_HEIGHT = 12.dp
