package io.github.julardepick.scheduler.ui.today

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.DayClass
import io.github.julardepick.scheduler.domain.DaySchedule
import io.github.julardepick.scheduler.domain.DayScheduleQuery
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.agenda.EventEditDialog
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.components.SectionTitle
import io.github.julardepick.scheduler.ui.components.rememberNow
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.timetable.AdjustmentSheet
import io.github.julardepick.scheduler.ui.timetable.CourseDetailSheet
import io.github.julardepick.scheduler.ui.timetable.TimetableBlock
import io.github.julardepick.scheduler.ui.timetable.TimetableReveal
import kotlinx.coroutines.delay
import java.time.LocalDate

/* 今日统一时间线条目,课程与日程按开始时间合并排序 */
private sealed interface TodayEntry {
    val key: String
    val startMinute: Int
    val title: String

    data class CourseEntry(val dayClass: DayClass) : TodayEntry {
        override val key: String = "course-" + dayClass.session.id
        override val startMinute: Int = dayClass.span.startMinute
        override val title: String = dayClass.course.name
    }

    data class EventEntry(val event: ScheduleEvent) : TodayEntry {
        override val key: String = "event-" + event.id
        override val startMinute: Int = event.startMinute ?: ALL_DAY_SORT_MINUTE
        override val title: String = event.title
    }
}

/* 调课编辑目标,携带课次与当天的原日期覆盖 */
private data class AdjustmentTarget(
    val session: Session,
    val originalEpochDay: Long,
    val existing: SessionAdjustment?,
    val courseName: String,
)

/*
 * 今日页: 顶部日期与周次状态、暖橙实色主卡展示当前或下一节课,
 * 下方将今日课程与日程合并为统一时间线;课程进详情与调停课,日程可直接完成或进编辑。
 */
@Composable
fun TodayScreen(
    repository: SchedulerRepository,
    onOpenTimetable: () -> Unit,
    onOpenAgenda: () -> Unit,
    onAddCourse: () -> Unit,
    modifier: Modifier = Modifier,
    onEditCourse: (String) -> Unit = {},
    onOpenTimetables: () -> Unit = {},
) {
    val data by repository.data.collectAsState()
    val colors = LocalSemanticColors.current
    val message = LocalAppMessage.current
    val now = rememberNow()
    val today = now.toLocalDate()
    val todayEpochDay = today.toEpochDay()
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val schedule = remember(data, timetable?.id, todayEpochDay) {
        DayScheduleQuery.of(data, timetable?.id, today)
    }
    val todayEvents = remember(data.events, todayEpochDay) {
        data.events.filter { it.epochDay == todayEpochDay }
    }
    val timeline = remember(schedule.classes, todayEvents) {
        buildList<TodayEntry> {
            schedule.classes.forEach { add(TodayEntry.CourseEntry(it)) }
            todayEvents.forEach { add(TodayEntry.EventEntry(it)) }
        }.sortedWith(
            compareBy<TodayEntry>(
                { it.startMinute },
                { if (it is TodayEntry.CourseEntry) 0 else 1 },
                { it.title },
                { it.key },
            ),
        )
    }
    val coursesById = remember(data.courses) { data.courses.associateBy { it.id } }
    val courses = remember(data.courses) { data.courses.sortedBy { it.name } }
    val minuteOfDay = now.hour * MINUTES_PER_HOUR + now.minute
    val current = schedule.classes.firstOrNull {
        minuteOfDay >= it.span.startMinute && minuteOfDay < it.span.endMinute
    }
    val next = schedule.classes.firstOrNull { it.span.startMinute > minuteOfDay }
    val hasCourses = data.courses.any { it.timetableId == timetable?.id }
    val weekStatus = when {
        timetable == null -> WEEK_NO_TIMETABLE
        schedule.inTerm -> "第 " + schedule.week + " 周"
        (schedule.week ?: 0) < FIRST_WEEK -> WEEK_NOT_STARTED
        else -> WEEK_ENDED
    }

    var detailSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var adjustmentTarget by remember { mutableStateOf<AdjustmentTarget?>(null) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightSessionId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val revealVersion = TodayReveal.version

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

    fun openEventEditor(event: ScheduleEvent?) {
        editingEventId = event?.id
        editorOpen = true
    }

    /* 深链定位到今日课程时滚动并短暂高亮对应行 */
    LaunchedEffect(revealVersion, timeline) {
        val pending = TodayReveal.take() ?: return@LaunchedEffect
        val targetId = pending.sessionId ?: return@LaunchedEffect
        val index = timeline.indexOfFirst {
            it is TodayEntry.CourseEntry && it.dayClass.session.id == targetId
        }
        if (index < 0) return@LaunchedEffect
        highlightSessionId = targetId
        listState.animateScrollToItem(TIMELINE_ITEM_OFFSET + index)
        delay(HIGHLIGHT_MILLIS)
        highlightSessionId = null
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth),
    ) {
        PageHeader(
            title = "今日",
            subtitle = TimeFormat.monthDayLabel(today) + " " + TimeFormat.weekDay(today) + " · " + weekStatus,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = listState,
            contentPadding = PaddingValues(bottom = Spacing.xxl),
        ) {
            item(key = "hero") {
                TodayHero(
                    schedule = schedule,
                    current = current,
                    next = next,
                    minuteOfDay = minuteOfDay,
                    width = Modifier.padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
                )
            }
            item(key = "actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    AppButton(
                        label = "添加日程",
                        onClick = { openEventEditor(null) },
                        modifier = Modifier.weight(1f),
                        fillWidth = true,
                    )
                    AppButton(
                        label = "查看本周",
                        onClick = openTimetable,
                        modifier = Modifier.weight(1f),
                        tone = AppButtonTone.Secondary,
                        fillWidth = true,
                    )
                }
            }
            item(key = "timeline-title") {
                SectionTitle(
                    title = "今日安排",
                    subtitle = if (timeline.isEmpty()) {
                        null
                    } else {
                        schedule.classes.size.toString() + " 节课程 · " + todayEvents.size + " 项日程"
                    },
                    actionLabel = if (data.events.isNotEmpty()) "打开日程" else null,
                    onAction = if (data.events.isNotEmpty()) onOpenAgenda else null,
                )
            }
            if (timeline.isEmpty()) {
                item(key = "timeline-empty") {
                    TodayEmptyState(
                        schedule = schedule,
                        hasCourses = hasCourses,
                        onAddCourse = onAddCourse,
                        onAddEvent = { openEventEditor(null) },
                        onOpenTimetable = openTimetable,
                        onOpenTimetables = onOpenTimetables,
                    )
                }
            } else {
                item(key = "timeline-list") {
                    AppPanel(
                        modifier = Modifier.padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
                        padding = 0.dp,
                    ) {
                        timeline.forEachIndexed { index, entry ->
                            if (index > 0) {
                                AppDivider(
                                    modifier = Modifier.padding(start = TIMELINE_DIVIDER_START),
                                )
                            }
                            when (entry) {
                                is TodayEntry.CourseEntry -> {
                                    val dayClass = entry.dayClass
                                    TimelineRow(
                                        startText = TimeFormat.clock(dayClass.span.startMinute),
                                        endText = TimeFormat.clock(dayClass.span.endMinute),
                                        title = dayClass.course.name,
                                        subtitle = courseSubtitle(dayClass),
                                        accent = LocalCourseColors.current[dayClass.course.colorKey].border,
                                        highlighted = highlightSessionId == dayClass.session.id,
                                        done = null,
                                        onClickLabel = "查看课程详情",
                                        onClick = { detailSessionId = dayClass.session.id },
                                    )
                                }

                                is TodayEntry.EventEntry -> {
                                    val event = entry.event
                                    val timeText = eventTimeTexts(event)
                                    TimelineRow(
                                        startText = timeText.first,
                                        endText = timeText.second,
                                        title = event.title,
                                        subtitle = eventSubtitle(event, coursesById[event.courseId]?.name),
                                        accent = colors.accentToday,
                                        highlighted = false,
                                        done = event.done,
                                        onClickLabel = "编辑日程",
                                        onClick = { openEventEditor(event) },
                                        onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val detailClass = detailSessionId?.let { id ->
        schedule.classes.firstOrNull { it.session.id == id }
    }
    if (detailClass != null && timetable != null) {
        val block = TimetableBlock(
            weekday = today.dayOfWeek.value,
            date = today,
            dayClass = detailClass,
        )
        CourseDetailSheet(
            repository = repository,
            timetable = timetable,
            block = block,
            week = schedule.week ?: 0,
            onDismiss = { detailSessionId = null },
            onEdit = {
                detailSessionId = null
                onEditCourse(detailClass.course.id)
            },
            onAdjust = { session, originalEpochDay, existing ->
                detailSessionId = null
                adjustmentTarget = AdjustmentTarget(
                    session = session,
                    originalEpochDay = originalEpochDay,
                    existing = existing,
                    courseName = detailClass.course.name,
                )
            },
        )
    }

    val target = adjustmentTarget
    if (target != null && timetable != null) {
        AdjustmentSheet(
            repository = repository,
            timetable = timetable,
            session = target.session,
            courseName = target.courseName,
            originalEpochDay = target.originalEpochDay,
            existing = target.existing,
            onDismiss = { adjustmentTarget = null },
        )
    }

    if (editorOpen) {
        val editing = editingEventId?.let { id -> data.events.firstOrNull { it.id == id } }
        EventEditDialog(
            initial = editing,
            defaultEpochDay = todayEpochDay,
            courses = courses,
            onDismiss = {
                editorOpen = false
                editingEventId = null
            },
            onConfirm = { event ->
                val saved = if (event.id.isEmpty()) {
                    event.copy(id = repository.newId(EVENT_ID_PREFIX))
                } else {
                    event
                }
                repository.upsertEvent(saved)
                editorOpen = false
                editingEventId = null
                message.show(if (editing == null) "已添加日程" else "已保存日程")
            },
            onDelete = if (editing == null) {
                null
            } else {
                {
                    repository.deleteEvent(editing.id)
                    editorOpen = false
                    editingEventId = null
                    message.showUndo(
                        text = "已删除日程「" + editing.title + "」",
                        onUndo = { repository.upsertEvent(editing) },
                    )
                }
            },
        )
    }
}

/* 暖橙实色主卡: 展示当前或下一节课、起止时间与进行中进度 */
@Composable
private fun TodayHero(
    schedule: DaySchedule,
    current: DayClass?,
    next: DayClass?,
    minuteOfDay: Int,
    width: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.hero)
    val timetable = schedule.timetable
    Box(
        modifier = width
            .fillMaxWidth()
            .shadow(Shadows.hero, shape, clip = false)
            .clip(shape)
            .background(colors.accentToday),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.xl)) {
            if (schedule.inTerm) {
                val focus = current ?: next
                if (focus != null) {
                    val status = if (current != null) {
                        val remain = (focus.span.endMinute - minuteOfDay).coerceAtLeast(0)
                        "正在上课 · 还剩 " + remain + " 分钟"
                    } else {
                        val wait = (focus.span.startMinute - minuteOfDay).coerceAtLeast(0)
                        "下一节 · 还有 " + wait + " 分钟"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = status,
                                style = typography.label,
                                color = colors.onAccent.copy(alpha = HERO_SECONDARY_ALPHA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                                text = courseSubtitle(focus),
                                style = typography.body,
                                color = colors.onAccent.copy(alpha = HERO_SECONDARY_ALPHA),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.md))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = TimeFormat.clock(focus.span.startMinute),
                                style = typography.numericDisplay,
                                color = colors.onAccent,
                                maxLines = 1,
                            )
                            Text(
                                text = "至 " + TimeFormat.clock(focus.span.endMinute),
                                style = typography.numeric,
                                color = colors.onAccent.copy(alpha = HERO_SECONDARY_ALPHA),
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
                        val trackColor by animateColorAsState(
                            targetValue = colors.onAccent.copy(alpha = HERO_TRACK_ALPHA),
                            animationSpec = tween(durationMillis = PROGRESS_ANIM_MILLIS),
                            label = "classProgressTrack",
                        )
                        Spacer(modifier = Modifier.height(Spacing.lg))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(PROGRESS_HEIGHT)
                                .background(trackColor, RoundedCornerShape(Radii.pill)),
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
                        text = if (schedule.classes.isEmpty()) {
                            "可以添加日程,或查看本周安排。"
                        } else {
                            "今天的课程已经全部结束。"
                        },
                        style = typography.body,
                        color = colors.onAccent.copy(alpha = HERO_SECONDARY_ALPHA),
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
                    timetable == null -> "前往课表管理新建课表,开始安排课程与日程。"
                    (schedule.week ?: 0) < FIRST_WEEK ->
                        "第 1 周从 " + TimeFormat.date(WeekMath.startDate(timetable)) + " 开始。"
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
                    color = colors.onAccent.copy(alpha = HERO_SECONDARY_ALPHA),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* 时间线单行: 左侧时间列与类型色条,中部主信息,日程行尾直接勾选完成 */
@Composable
private fun TimelineRow(
    startText: String,
    endText: String?,
    title: String,
    subtitle: String,
    accent: Color,
    highlighted: Boolean,
    done: Boolean?,
    onClickLabel: String,
    onClick: () -> Unit,
    onToggleDone: ((Boolean) -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val contentColor = when {
        highlighted -> colors.onAccentContainer
        done == true -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val secondaryColor = if (highlighted) {
        colors.onAccentContainer.copy(alpha = SECONDARY_ALPHA)
    } else {
        colors.onSurfaceVariant
    }
    val container = when {
        highlighted -> colors.accentContainer
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TIMELINE_ROW_MIN_HEIGHT)
            .background(container)
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick,
            )
            .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(TIME_COLUMN_WIDTH)) {
            Text(
                text = startText,
                style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
            )
            if (endText != null) {
                Text(
                    text = endText,
                    style = typography.numeric,
                    color = secondaryColor,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.width(Spacing.sm))
        Box(
            modifier = Modifier
                .width(ACCENT_WIDTH)
                .height(ACCENT_HEIGHT)
                .background(accent, RoundedCornerShape(Radii.control)),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = title,
                style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                textDecoration = if (done == true) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = typography.caption,
                color = secondaryColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleDone != null && done != null) {
            Spacer(modifier = Modifier.width(Spacing.xs))
            DoneToggle(done = done, onToggle = onToggleDone)
        } else {
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = secondaryColor,
                modifier = Modifier.padding(horizontal = Spacing.xs).size(CHEVRON_SIZE),
            )
        }
    }
}

/* 日程完成切换,命中区 48dp,圆环或实心对勾双通道 */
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
            .semantics { stateDescription = if (done) STATE_DONE else STATE_UNDONE },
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
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(CHECK_SIZE),
                )
            }
        }
    }
}

/* 今日无课程与日程时的空态,按无课表、学期外、无课程与当日空区分动作 */
@Composable
private fun TodayEmptyState(
    schedule: DaySchedule,
    hasCourses: Boolean,
    onAddCourse: () -> Unit,
    onAddEvent: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenTimetables: () -> Unit,
) {
    val timetable = schedule.timetable
    val week = schedule.week ?: 0
    val noTimetable = timetable == null
    val beforeTerm = !schedule.inTerm && week < FIRST_WEEK
    val afterTerm = !schedule.inTerm && week >= FIRST_WEEK
    val noCourses = schedule.inTerm && !hasCourses
    val title = when {
        noTimetable -> "还没有课表"
        beforeTerm -> "学期尚未开始"
        afterTerm -> "学期已结束"
        noCourses -> "还没有课程"
        else -> "今天没有课程或日程"
    }
    val icon = when {
        noTimetable -> AppIcons.Timetable
        beforeTerm || afterTerm -> AppIcons.Calendar
        noCourses -> AppIcons.Book
        else -> AppIcons.Agenda
    }
    val primaryLabel = when {
        noTimetable -> "去设置"
        beforeTerm || afterTerm -> "查看课表"
        noCourses -> "添加课程"
        else -> "添加日程"
    }
    val primaryAction: () -> Unit = when {
        noTimetable -> onOpenTimetables
        beforeTerm || afterTerm -> onOpenTimetable
        noCourses -> onAddCourse
        else -> onAddEvent
    }
    val secondaryLabel: String?
    val secondaryAction: (() -> Unit)?
    if (noTimetable || beforeTerm || afterTerm || noCourses) {
        secondaryLabel = "添加日程"
        secondaryAction = onAddEvent
    } else {
        secondaryLabel = "查看课表"
        secondaryAction = onOpenTimetable
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(EMPTY_STATE_HEIGHT)
            .padding(horizontal = Spacing.pageHorizontal),
    ) {
        EmptyHint(
            text = title,
            icon = icon,
            actionLabel = primaryLabel,
            onAction = primaryAction,
            secondaryLabel = secondaryLabel,
            onSecondary = secondaryAction,
        )
    }
}

/* 课程副行: 类型、节次、地点、教师与调停课标记 */
private fun courseSubtitle(item: DayClass): String = buildList {
    add("课程")
    add(sectionsLabel(item.session.startSection, item.session.endSection))
    if (item.session.location.isNotBlank()) add(item.session.location)
    val teacher = item.session.teacher.ifBlank { item.course.teacher }
    if (teacher.isNotBlank()) add(teacher)
    if (item.adjusted) add("已调课")
    if (item.movedIn) add("调入本日")
}.joinToString(DETAIL_SEPARATOR)

/* 日程副行: 类型、关联课程与备注 */
private fun eventSubtitle(event: ScheduleEvent, courseName: String?): String = buildList {
    add("日程")
    if (!courseName.isNullOrBlank()) add("关联 " + courseName)
    if (event.note.isNotBlank()) add(event.note)
}.joinToString(DETAIL_SEPARATOR)

/* 日程时间列文本,全天不区分起止 */
private fun eventTimeTexts(event: ScheduleEvent): Pair<String, String?> {
    if (event.isAllDay) return "全天" to null
    val start = event.startMinute ?: return "全天" to null
    val end = event.endMinute
    return TimeFormat.clock(start) to end?.let(TimeFormat::clock)
}

private fun sectionsLabel(start: Int, end: Int): String =
    if (start == end) "第 " + start + " 节" else "第 " + start + "-" + end + " 节"

private const val FIRST_WEEK = 1
private const val MINUTES_PER_HOUR = 60
private const val ALL_DAY_SORT_MINUTE = -1
private const val EVENT_ID_PREFIX = "e"
private const val HIGHLIGHT_MILLIS = 4000L
private const val PROGRESS_ANIM_MILLIS = 300
private const val TIMELINE_ITEM_OFFSET = 3
private const val DETAIL_SEPARATOR = " · "
private const val HERO_SECONDARY_ALPHA = 0.90f
private const val HERO_TRACK_ALPHA = 0.24f
private const val SECONDARY_ALPHA = 0.82f
private const val STATE_DONE = "已完成"
private const val STATE_UNDONE = "未完成"
private const val WEEK_NO_TIMETABLE = "暂无课表"
private const val WEEK_NOT_STARTED = "学期未开始"
private const val WEEK_ENDED = "学期已结束"
private val TIME_COLUMN_WIDTH = 52.dp
private val ACCENT_WIDTH = 4.dp
private val ACCENT_HEIGHT = 40.dp
private val PROGRESS_HEIGHT = 6.dp
private val MARK_SIZE = 24.dp
private val CHECK_SIZE = 16.dp
private val CHEVRON_SIZE = 24.dp
private val TIMELINE_ROW_MIN_HEIGHT = 68.dp
private val EMPTY_STATE_HEIGHT = 280.dp
private val TIMELINE_DIVIDER_START = 72.dp
