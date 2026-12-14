package io.github.julardepick.scheduler.ui.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.DayClass
import io.github.julardepick.scheduler.domain.DaySchedule
import io.github.julardepick.scheduler.domain.DayScheduleQuery
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.components.SectionTitle
import io.github.julardepick.scheduler.ui.components.rememberNow
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.timetable.TimetableReveal
import java.time.LocalDate

/*
 * 今日页: 顶部日期与本周状态、当前或下一节课的渐变主卡,
 * 下方以卡片列表展示今日课程与今日日程;课程与日程均可直达对应标签页。
 */
@Composable
fun TodayScreen(
    repository: SchedulerRepository,
    onOpenTimetable: () -> Unit,
    onOpenAgenda: () -> Unit,
    onAddCourse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val colors = LocalSemanticColors.current
    val now = rememberNow()
    val today = now.toLocalDate()
    val todayEpochDay = today.toEpochDay()
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val schedule = remember(data, timetable?.id, todayEpochDay) {
        DayScheduleQuery.of(data, timetable?.id, today)
    }
    val events = remember(data.events, todayEpochDay) {
        data.events
            .filter { it.epochDay == todayEpochDay }
            .sortedWith(compareBy<ScheduleEvent>({ it.startMinute ?: -1 }, { it.title }))
    }
    val minuteOfDay = now.hour * 60 + now.minute
    val current = schedule.classes.firstOrNull {
        minuteOfDay >= it.span.startMinute && minuteOfDay < it.span.endMinute
    }
    val next = schedule.classes.firstOrNull { it.span.startMinute > minuteOfDay }
    val hasCourses = data.courses.any { it.timetableId == timetable?.id }
    /* 打开课表时定位到当前周,避免停留在之前浏览的周次 */
    val openTimetable: () -> Unit = {
        val target = timetable
        if (target != null) {
            val targetWeek = if (schedule.inTerm) {
                schedule.week ?: WeekMath.currentWeek(target)
            } else {
                WeekMath.currentWeek(target)
            }
            TimetableReveal.requestWeek(target.id, targetWeek)
        }
        onOpenTimetable()
    }
    val weekStatus = when {
        timetable == null -> "暂无课表"
        schedule.inTerm -> "第 " + schedule.week + " 周"
        (schedule.week ?: 0) < FIRST_WEEK -> "学期未开始"
        else -> "学期已结束"
    }

    Column(modifier = modifier.fillMaxHeight().widthIn(max = Control.contentMaxWidth)) {
        PageHeader(
            title = "今日",
            subtitle = TimeFormat.monthDayLabel(today) + " " + TimeFormat.weekDay(today) + " · " + weekStatus,
            actions = {
                AppIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "添加课程",
                    onClick = onAddCourse,
                    tint = colors.accentToday,
                    tonal = true,
                )
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = Spacing.xxl),
        ) {
            item(key = "hero") {
                TodayHero(
                    schedule = schedule,
                    current = current,
                    next = next,
                    minuteOfDay = minuteOfDay,
                )
            }
            item(key = "classes-header") {
                SectionTitle(
                    title = "今日课程",
                    subtitle = if (schedule.classes.isEmpty()) null else schedule.classes.size.toString() + " 节",
                    actionLabel = if (hasCourses) "查看课表" else null,
                    onAction = openTimetable,
                )
            }
            if (schedule.classes.isEmpty()) {
                item(key = "classes-empty") {
                    EmptyCourseCard(
                        schedule = schedule,
                        hasCourses = hasCourses,
                        onAddCourse = onAddCourse,
                        onOpenTimetable = openTimetable,
                    )
                }
            } else {
                items(items = schedule.classes, key = { it.session.id }) { item ->
                    TodayClassCard(item = item, minuteOfDay = minuteOfDay, onClick = openTimetable)
                }
            }
            item(key = "events-header") {
                SectionTitle(
                    title = "今日日程",
                    subtitle = if (events.isEmpty()) null else events.size.toString() + " 项",
                    actionLabel = if (events.isNotEmpty()) "打开日程" else null,
                    onAction = onOpenAgenda,
                )
            }
            item(key = "events-body") {
                if (events.isEmpty()) {
                    AppPanel(
                        modifier = Modifier.padding(horizontal = Spacing.pageHorizontal, vertical = CARD_GAP),
                        padding = Spacing.lg,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "今天没有日程",
                                style = LocalAppTypography.current.body,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            AppTextButton(
                                label = "添加日程",
                                onClick = onOpenAgenda,
                                tone = AppTextTone.Accent,
                            )
                        }
                    }
                } else {
                    AppPanel(
                        modifier = Modifier.padding(horizontal = Spacing.pageHorizontal, vertical = CARD_GAP),
                        padding = 0.dp,
                    ) {
                        events.forEachIndexed { index, event ->
                            if (index > 0) AppDivider()
                            TodayEventRow(
                                event = event,
                                onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                onClick = onOpenAgenda,
                            )
                        }
                    }
                }
            }
        }
    }
}

/* 渐变主卡: 展示当前或下一节课,进行中时附进度条 */
@Composable
private fun TodayHero(
    schedule: DaySchedule,
    current: DayClass?,
    next: DayClass?,
    minuteOfDay: Int,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.hero)
    val brush = Brush.linearGradient(listOf(colors.accentToday, colors.accentCurrent))
    val timetable = schedule.timetable
    Box(
        modifier = Modifier
            .padding(horizontal = Spacing.pageHorizontal, vertical = CARD_GAP)
            .fillMaxWidth()
            .shadow(Shadows.floating, shape, clip = false)
            .clip(shape)
            .background(brush),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.xl)) {
            if (schedule.inTerm) {
                val focus = current ?: next
                if (focus != null) {
                    val status = when {
                        current != null -> {
                            val remain = (focus.span.endMinute - minuteOfDay).coerceAtLeast(0)
                            "正在上课 · 还剩 " + remain + " 分钟"
                        }

                        else -> {
                            val wait = (focus.span.startMinute - minuteOfDay).coerceAtLeast(0)
                            if (wait <= 60) "下一节 · " + wait + " 分钟后" else "下一节"
                        }
                    }
                    val detail = buildString {
                        append(sectionsText(focus))
                        if (focus.session.location.isNotBlank()) {
                            append(" · ")
                            append(focus.session.location)
                        }
                        val teacher = focus.session.teacher.ifBlank { focus.course.teacher }
                        if (teacher.isNotBlank()) {
                            append(" · ")
                            append(teacher)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = status,
                                style = typography.label,
                                color = colors.onAccent.copy(alpha = 0.86f),
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Text(
                                text = focus.course.name,
                                style = typography.title,
                                color = colors.onAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(Spacing.sm))
                            Text(
                                text = detail,
                                style = typography.body,
                                color = colors.onAccent.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.md))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = TimeFormat.clock(focus.span.startMinute),
                                style = typography.title,
                                color = colors.onAccent,
                                maxLines = 1,
                            )
                            Text(
                                text = "至 " + TimeFormat.clock(focus.span.endMinute),
                                style = typography.caption,
                                color = colors.onAccent.copy(alpha = 0.86f),
                                maxLines = 1,
                            )
                        }
                    }
                    if (current != null) {
                        val total = (current.span.endMinute - current.span.startMinute).coerceAtLeast(1)
                        val progress = ((minuteOfDay - current.span.startMinute).toFloat() / total)
                            .coerceIn(0f, 1f)
                        val animated by animateFloatAsState(
                            targetValue = progress,
                            animationSpec = tween(durationMillis = PROGRESS_ANIM_MILLIS),
                            label = "classProgress",
                        )
                        Spacer(modifier = Modifier.height(Spacing.lg))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(PROGRESS_HEIGHT)
                                .background(
                                    colors.onAccent.copy(alpha = 0.24f),
                                    RoundedCornerShape(Radii.pill),
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animated)
                                    .fillMaxHeight()
                                    .background(colors.onAccent, RoundedCornerShape(Radii.pill)),
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (schedule.classes.isEmpty()) "今天没有课" else "今日课程已结束",
                        style = typography.title,
                        color = colors.onAccent,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Text(
                        text = if (schedule.classes.isEmpty()) "好好休息,或去课表看看本周安排。" else "今天的课程已经全部结束。",
                        style = typography.body,
                        color = colors.onAccent.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                val title = when {
                    timetable == null -> "还没有课表"
                    (schedule.week ?: 0) < FIRST_WEEK -> "学期尚未开始"
                    else -> "学期已结束"
                }
                val detail = when {
                    timetable == null -> "去设置里新建课表,开始安排你的课程。"
                    (schedule.week ?: 0) < FIRST_WEEK ->
                        "第 1 周从 " + TimeFormat.date(WeekMath.startDate(timetable)) + " 开始"

                    else -> "本课表共 " + timetable.totalWeeks + " 周,当前不在学期内。"
                }
                Text(
                    text = title,
                    style = typography.title,
                    color = colors.onAccent,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    text = detail,
                    style = typography.body,
                    color = colors.onAccent.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* 今日课程卡: 左侧时间与课程色条,中部课程名与明细,右侧状态胶囊 */
@Composable
private fun TodayClassCard(item: DayClass, minuteOfDay: Int, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val palette = LocalCourseColors.current[item.course.colorKey]
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val shape = RoundedCornerShape(Radii.panel)
    val ongoing = minuteOfDay >= item.span.startMinute && minuteOfDay < item.span.endMinute
    val ended = minuteOfDay >= item.span.endMinute
    val container = if (ongoing) colors.accentContainer else colors.panel
    val teacher = item.session.teacher.ifBlank { item.course.teacher }
    val detail = buildList {
        add(sectionsText(item))
        if (item.session.location.isNotBlank()) add(item.session.location)
        if (teacher.isNotBlank()) add(teacher)
    }.joinToString(" · ")
    val state = when {
        ongoing -> "进行中"
        ended -> "已结束"
        else -> {
            val wait = item.span.startMinute - minuteOfDay
            if (wait <= 60) wait.toString() + " 分钟后" else null
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = CARD_GAP)
            .shadow(Shadows.card, shape, clip = false)
            .clip(shape)
            .background(container)
            .background(pressedColor)
            .border(
                StrokeWidth.hairline,
                if (ongoing) colors.accentToday.copy(alpha = 0.5f) else colors.outlineVariant,
                shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "查看课表",
                onClick = onClick,
            )
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(TIME_COLUMN_WIDTH)) {
            Text(
                text = TimeFormat.clock(item.span.startMinute),
                style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = if (ongoing) colors.accentToday else colors.onSurface,
                maxLines = 1,
            )
            Text(
                text = TimeFormat.clock(item.span.endMinute),
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Box(
            modifier = Modifier
                .width(ACCENT_WIDTH)
                .height(ACCENT_HEIGHT)
                .background(palette.border, RoundedCornerShape(Radii.control)),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.course.name,
                style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(Spacing.xxs))
            Text(
                text = detail,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state != null) {
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = state,
                style = typography.caption.copy(fontWeight = FontWeight.Medium),
                color = if (ongoing) colors.accentToday else colors.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .background(
                        if (ongoing) colors.accentToday.copy(alpha = 0.14f) else colors.surfaceVariant,
                        RoundedCornerShape(Radii.pill),
                    )
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        }
    }
}

/* 今日无课时的卡片,按是否已有课程给出添加入口或查看课表入口 */
@Composable
private fun EmptyCourseCard(
    schedule: DaySchedule,
    hasCourses: Boolean,
    onAddCourse: () -> Unit,
    onOpenTimetable: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val title = when {
        schedule.timetable == null -> "还没有课表"
        !schedule.inTerm && (schedule.week ?: 0) < FIRST_WEEK -> "学期尚未开始"
        !schedule.inTerm -> "学期已结束"
        else -> "今天没有课"
    }
    AppPanel(
        modifier = Modifier.padding(horizontal = Spacing.pageHorizontal, vertical = CARD_GAP),
        padding = Spacing.lg,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                if (hasCourses && schedule.inTerm) {
                    Spacer(modifier = Modifier.height(Spacing.xxs))
                    Text(
                        text = "好好休息,或去课表看看本周安排。",
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            when {
                schedule.timetable != null && !hasCourses ->
                    AppButton(label = "添加课程", onClick = onAddCourse)

                hasCourses -> AppTextButton(
                    label = "查看课表",
                    onClick = onOpenTimetable,
                    tone = AppTextTone.Accent,
                )
            }
        }
    }
}

/* 今日日程行,行首可切换完成状态,整行进入日程页 */
@Composable
private fun TodayEventRow(event: ScheduleEvent, onToggleDone: (Boolean) -> Unit, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val subtitle = buildString {
        append(eventTimeText(event))
        if (event.note.isNotBlank()) {
            append(" · ")
            append(event.note)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EVENT_ROW_MIN_HEIGHT)
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "打开日程",
                onClick = onClick,
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DoneToggle(done = event.done, onToggle = onToggleDone)
        Column(
            modifier = Modifier.weight(1f).padding(vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = event.title,
                style = typography.body.copy(fontWeight = FontWeight.Medium),
                color = if (event.done) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* 完成切换按钮,命中区 48dp */
@Composable
private fun DoneToggle(done: Boolean, onToggle: (Boolean) -> Unit) {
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
            .semantics { stateDescription = if (done) DONE_STATE else UNDONE_STATE },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(MARK_SIZE)
                .background(if (done) colors.accentToday else Color.Transparent, CircleShape)
                .background(pressedColor, CircleShape)
                .border(
                    StrokeWidth.focus,
                    if (done) colors.accentToday else colors.outline,
                    CircleShape,
                ),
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

private fun sectionsText(item: DayClass): String =
    if (item.session.startSection == item.session.endSection) {
        "第 " + item.session.startSection + " 节"
    } else {
        "第 " + item.session.startSection + "-" + item.session.endSection + " 节"
    }

private fun eventTimeText(event: ScheduleEvent): String {
    if (event.isAllDay) return "全天"
    val start = event.startMinute ?: return "全天"
    val end = event.endMinute ?: return TimeFormat.clock(start)
    return TimeFormat.clockRange(start, end)
}

private const val FIRST_WEEK = 1

private const val DONE_STATE = "已完成"
private const val UNDONE_STATE = "未完成"

private val TIME_COLUMN_WIDTH = 56.dp
private val ACCENT_WIDTH = 4.dp
private val ACCENT_HEIGHT = 40.dp
private val CARD_GAP = 4.dp
private val PROGRESS_HEIGHT = 6.dp
private val EVENT_ROW_MIN_HEIGHT = 56.dp
private val MARK_SIZE = 22.dp
private val CHECK_SIZE = 16.dp
private const val PROGRESS_ANIM_MILLIS = 300
