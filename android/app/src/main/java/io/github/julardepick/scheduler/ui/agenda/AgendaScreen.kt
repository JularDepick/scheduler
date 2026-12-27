package io.github.julardepick.scheduler.ui.agenda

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayShortNames
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.DayScheduleQuery
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppCheckToggle
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.components.rememberToday
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/* 日程筛选: 全部与未完成 */
private enum class AgendaFilter { ALL, TODO }

/* 同一天的一组日程 */
private data class DateGroup(val epochDay: Long, val events: List<ScheduleEvent>)

/* 列表分区,全部视图按今天分为未来与历史,日期筛选时不显示分区标题 */
private data class AgendaSection(val title: String?, val groups: List<DateGroup>)

/* 周历条单日标记: 是否排课与是否有日程 */
private data class WeekDayMark(val epochDay: Long, val hasClass: Boolean, val hasEvent: Boolean)

/*
 * 日程页: 顶部周历条标记有课与有日程的日期并支持切换与回到今天,
 * 下方保留全部与未完成筛选;全部视图按未来与历史分区并按日期分组,日期筛选聚焦单日,
 * 行内只保留完成勾选、主点击编辑与更多操作,删除走可撤销提示。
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
    val todayWeekStart = remember(todayEpochDay) {
        WeekMath.startOfWeek(today).toEpochDay()
    }
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    var displayedWeekStart by rememberSaveable { mutableLongStateOf(todayWeekStart) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var dateFilterEnabled by rememberSaveable { mutableStateOf(false) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDay by rememberSaveable { mutableLongStateOf(todayEpochDay) }
    var menuEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var todoOnly by rememberSaveable { mutableStateOf(false) }

    /* 日程可关联任一课表的课程,编辑候选取全部课程 */
    val courses = remember(data.courses) { data.courses.sortedBy { it.name } }
    val revealVersion = AgendaReveal.version

    val weekMarks = remember(data, timetable?.id, displayedWeekStart) {
        (0 until DAYS_PER_WEEK).map { offset ->
            val epochDay = displayedWeekStart + offset
            val date = LocalDate.ofEpochDay(epochDay)
            val hasClass = timetable != null &&
                DayScheduleQuery.of(data, timetable.id, date).classes.isNotEmpty()
            val hasEvent = data.events.any { it.epochDay == epochDay }
            WeekDayMark(
                epochDay = epochDay,
                hasClass = hasClass,
                hasEvent = hasEvent,
            )
        }
    }
    val dateScopedEvents = remember(data.events, dateFilterEnabled, selectedEpochDay) {
        data.events.filter { !dateFilterEnabled || it.epochDay == selectedEpochDay }
    }
    val visibleEvents = remember(dateScopedEvents, todoOnly) {
        dateScopedEvents.filter { !todoOnly || !it.done }
    }
    val eventOrder = remember {
        compareBy<ScheduleEvent>(
            { it.startMinute ?: ALL_DAY_SORT_MINUTE },
            { it.title },
            { it.id },
        )
    }
    val sections = remember(visibleEvents, dateFilterEnabled, selectedEpochDay, todayEpochDay) {
        if (dateFilterEnabled) {
            if (visibleEvents.isEmpty()) {
                emptyList()
            } else {
                listOf(
                    AgendaSection(
                        title = null,
                        groups = listOf(
                            DateGroup(
                                epochDay = selectedEpochDay,
                                events = visibleEvents.sortedWith(eventOrder),
                            ),
                        ),
                    ),
                )
            }
        } else {
            val future = visibleEvents
                .filter { it.epochDay >= todayEpochDay }
                .sortedWith(compareBy<ScheduleEvent> { it.epochDay }.then(eventOrder))
                .groupBy { it.epochDay }
                .map { DateGroup(epochDay = it.key, events = it.value) }
            val history = visibleEvents
                .filter { it.epochDay < todayEpochDay }
                .sortedWith(compareByDescending<ScheduleEvent> { it.epochDay }.then(eventOrder))
                .groupBy { it.epochDay }
                .map { DateGroup(epochDay = it.key, events = it.value) }
            buildList {
                if (future.isNotEmpty()) add(AgendaSection("今天与未来", future))
                if (history.isNotEmpty()) add(AgendaSection("历史日程", history))
            }
        }
    }
    val hasAny = data.events.isNotEmpty()
    val hasScopedAny = dateScopedEvents.isNotEmpty()
    val hasScopedUndone = dateScopedEvents.any { !it.done }
    val undoneCount = remember(data.events) { data.events.count { !it.done } }
    val viewingTodayFilter = dateFilterEnabled && selectedEpochDay == todayEpochDay

    /* 课程名统一由查询层解析,课程被删除后回落为空 */
    fun courseNameOf(event: ScheduleEvent): String? =
        event.courseId?.let { id -> TimetableQuery.courseOf(data, id)?.name }

    fun openEditor(event: ScheduleEvent?) {
        editorEventId = event?.id
        editorDay = event?.epochDay ?: if (dateFilterEnabled) selectedEpochDay else todayEpochDay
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

    /* 深链定位到指定日期时切换周次并筛选该日 */
    LaunchedEffect(revealVersion) {
        val target = AgendaReveal.take() ?: return@LaunchedEffect
        selectedEpochDay = target
        displayedWeekStart = WeekMath.startOfWeek(LocalDate.ofEpochDay(target)).toEpochDay()
        dateFilterEnabled = true
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth),
    ) {
        PageHeader(
            title = "日程",
            subtitle = statusTextOf(today, timetable) + " · 未完成 " + undoneCount,
            actions = {
                AppIconButton(
                    icon = AppIcons.Add,
                    contentDescription = "添加日程",
                    onClick = { openEditor(null) },
                    tint = colors.accentToday,
                    tonal = true,
                )
            },
        )
        AgendaWeekStrip(
            weekStartEpochDay = displayedWeekStart,
            marks = weekMarks,
            selectedEpochDay = selectedEpochDay,
            dateFilterEnabled = dateFilterEnabled,
            todayEpochDay = todayEpochDay,
            showTodayAction = !viewingTodayFilter,
            onSelectDay = { epochDay ->
                selectedEpochDay = epochDay
                dateFilterEnabled = true
            },
            onShiftWeek = { delta ->
                val shift = delta * DAYS_PER_WEEK
                displayedWeekStart += shift
                if (dateFilterEnabled) selectedEpochDay += shift
            },
            onToday = {
                displayedWeekStart = todayWeekStart
                selectedEpochDay = todayEpochDay
                dateFilterEnabled = true
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SegmentedControl(
                options = listOf(
                    Segment(AgendaFilter.ALL, "全部"),
                    Segment(AgendaFilter.TODO, "未完成"),
                ),
                selected = if (todoOnly) AgendaFilter.TODO else AgendaFilter.ALL,
                onSelect = { todoOnly = it == AgendaFilter.TODO },
                modifier = Modifier.weight(1f),
            )
            if (dateFilterEnabled) {
                AppTextButton(
                    label = "全部日期",
                    onClick = { dateFilterEnabled = false },
                    tone = AppTextTone.Accent,
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (sections.isEmpty()) {
                val emptyTitle: String
                val primaryLabel: String
                val primaryAction: () -> Unit
                val secondaryLabel: String?
                val secondaryAction: (() -> Unit)?
                when {
                    !hasAny -> {
                        emptyTitle = "还没有日程"
                        primaryLabel = "添加日程"
                        primaryAction = { openEditor(null) }
                        secondaryLabel = "查看课表"
                        secondaryAction = onOpenTimetable
                    }

                    !hasScopedAny -> {
                        emptyTitle = if (dateFilterEnabled) "这一天没有日程" else "没有日程"
                        primaryLabel = "添加日程"
                        primaryAction = { openEditor(null) }
                        secondaryLabel = if (dateFilterEnabled) "全部日期" else "查看课表"
                        secondaryAction = if (dateFilterEnabled) {
                            { dateFilterEnabled = false }
                        } else {
                            onOpenTimetable
                        }
                    }

                    todoOnly && !hasScopedUndone -> {
                        emptyTitle = if (dateFilterEnabled) {
                            "这一天没有未完成日程"
                        } else {
                            "没有未完成的日程"
                        }
                        primaryLabel = "查看全部"
                        primaryAction = { todoOnly = false }
                        secondaryLabel = if (dateFilterEnabled) "全部日期" else "添加日程"
                        secondaryAction = if (dateFilterEnabled) {
                            { dateFilterEnabled = false }
                        } else {
                            { openEditor(null) }
                        }
                    }

                    else -> {
                        emptyTitle = "没有符合条件的日程"
                        primaryLabel = "添加日程"
                        primaryAction = { openEditor(null) }
                        secondaryLabel = if (dateFilterEnabled) "全部日期" else null
                        secondaryAction = if (dateFilterEnabled) {
                            { dateFilterEnabled = false }
                        } else {
                            null
                        }
                    }
                }
                EmptyHint(
                    text = emptyTitle,
                    icon = AppIcons.Agenda,
                    actionLabel = primaryLabel,
                    onAction = primaryAction,
                    secondaryLabel = secondaryLabel,
                    onSecondary = secondaryAction,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = Spacing.xxl),
                ) {
                    sections.forEach { section ->
                        val sectionTitle = section.title
                        if (sectionTitle != null) {
                            item(key = "section-" + sectionTitle) {
                                AgendaSectionHeader(title = sectionTitle)
                            }
                        }
                        section.groups.forEach { group ->
                            item(key = "date-" + group.epochDay) {
                                DayHeader(
                                    epochDay = group.epochDay,
                                    isToday = group.epochDay == todayEpochDay,
                                    eventCount = group.events.size,
                                )
                            }
                            itemsIndexed(
                                items = group.events,
                                key = { _, event -> event.id },
                            ) { index, event ->
                                Column {
                                    EventRow(
                                        event = event,
                                        courseName = courseNameOf(event),
                                        onToggleDone = { done -> repository.setEventDone(event.id, done) },
                                        onClick = { openEditor(event) },
                                        onMore = { menuEventId = event.id },
                                    )
                                    if (index < group.events.lastIndex) {
                                        AppDivider(
                                            modifier = Modifier.padding(start = ROW_DIVIDER_START),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val menuEvent = menuEventId?.let { id -> data.events.firstOrNull { it.id == id } }
    if (menuEvent != null) {
        EventActionsSheet(
            event = menuEvent,
            courseName = courseNameOf(menuEvent),
            onDismiss = { menuEventId = null },
            onEdit = {
                menuEventId = null
                openEditor(menuEvent)
            },
            onDelete = { deleteEvent(menuEvent) },
        )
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

/* 顶部周历条: 一周七天、有课与有日程标记、切换周与回到今天 */
@Composable
private fun AgendaWeekStrip(
    weekStartEpochDay: Long,
    marks: List<WeekDayMark>,
    selectedEpochDay: Long,
    dateFilterEnabled: Boolean,
    todayEpochDay: Long,
    showTodayAction: Boolean,
    onSelectDay: (Long) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onToday: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val startDate = LocalDate.ofEpochDay(weekStartEpochDay)
    val endDate = LocalDate.ofEpochDay(weekStartEpochDay + DAYS_PER_WEEK - 1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.pageHorizontal, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TimeFormat.monthDay(startDate) + " 至 " + TimeFormat.monthDay(endDate),
            style = typography.label,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showTodayAction) {
            AppTextButton(
                label = "回到今天",
                onClick = onToday,
                tone = AppTextTone.Accent,
            )
        }
        AppIconButton(
            icon = AppIcons.ChevronLeft,
            contentDescription = "上一周",
            onClick = { onShiftWeek(-1) },
        )
        AppIconButton(
            icon = AppIcons.ChevronRight,
            contentDescription = "下一周",
            onClick = { onShiftWeek(1) },
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal),
        horizontalArrangement = Arrangement.spacedBy(DAY_CELL_GAP),
    ) {
        marks.forEach { mark ->
            WeekStripCell(
                mark = mark,
                selected = dateFilterEnabled && mark.epochDay == selectedEpochDay,
                today = mark.epochDay == todayEpochDay,
                onClick = { onSelectDay(mark.epochDay) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/* 周历单日单元: 星期、日期与类型圆点,支持点击筛选该日 */
@Composable
private fun WeekStripCell(
    mark: WeekDayMark,
    selected: Boolean,
    today: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val date = LocalDate.ofEpochDay(mark.epochDay)
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val shape = RoundedCornerShape(Radii.control)
    val container = when {
        selected -> colors.accentToday
        today -> colors.todayTint
        else -> Color.Transparent
    }
    val border = when {
        selected -> colors.accentToday
        today -> colors.accentToday
        else -> Color.Transparent
    }
    val primaryText = when {
        selected -> colors.onAccent
        today -> colors.accentToday
        else -> colors.onSurface
    }
    val weekdayText = if (selected) {
        colors.onAccent.copy(alpha = CELL_SECONDARY_ALPHA)
    } else {
        colors.onSurfaceVariant
    }
    val classDot = if (selected) colors.onAccent else colors.accentToday
    val eventDot = if (selected) {
        colors.onAccent.copy(alpha = CELL_EVENT_DOT_ALPHA)
    } else {
        colors.onSurfaceVariant
    }
    val stateText = buildList {
        if (today) add("今天")
        if (selected) add("已筛选")
        if (mark.hasClass) add("有课")
        if (mark.hasEvent) add("有日程")
        if (isEmpty()) add("无安排")
    }.joinToString("，")
    Box(
        modifier = modifier
            .heightIn(min = DAY_CELL_MIN_HEIGHT)
            .clip(shape)
            .background(container, shape)
            .background(pressedColor, shape)
            .border(StrokeWidth.hairline, border, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "筛选 " + TimeFormat.monthDayLabel(date),
                onClick = onClick,
            )
            .semantics { stateDescription = stateText },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = weekdayShortNames.getOrNull(date.dayOfWeek.value - 1).orEmpty(),
                style = typography.caption,
                color = weekdayText,
                maxLines = 1,
            )
            Text(
                text = date.dayOfMonth.toString(),
                style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = primaryText,
                maxLines = 1,
            )
            Row(
                modifier = Modifier.height(DOT_ROW_HEIGHT),
                horizontalArrangement = Arrangement.spacedBy(DOT_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mark.hasClass) {
                    Box(
                        modifier = Modifier
                            .size(DOT_SIZE)
                            .background(classDot, CircleShape),
                    )
                }
                if (mark.hasEvent) {
                    Box(
                        modifier = Modifier
                            .size(DOT_SIZE)
                            .background(eventDot, CircleShape),
                    )
                }
            }
        }
    }
}

/* 分区标题: 今天与未来 / 历史日程 */
@Composable
private fun AgendaSectionHeader(title: String) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Text(
        text = title,
        style = typography.label.copy(fontWeight = FontWeight.SemiBold),
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(
            start = Spacing.pageHorizontal,
            end = Spacing.pageHorizontal,
            top = Spacing.lg,
            bottom = Spacing.xs,
        ),
    )
}

/* 日期分组头: 中文日期、星期、今天标记与条目数 */
@Composable
private fun DayHeader(epochDay: Long, isToday: Boolean, eventCount: Int) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val date = LocalDate.ofEpochDay(epochDay)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Spacing.pageHorizontal,
                end = Spacing.pageHorizontal,
                top = Spacing.md,
                bottom = Spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TimeFormat.monthDayLabel(date),
            style = typography.heading,
            color = if (isToday) colors.accentToday else colors.onSurface,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = TimeFormat.weekDay(date),
            style = typography.label,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
        if (isToday) {
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = TODAY_LABEL,
                style = typography.caption.copy(fontWeight = FontWeight.Medium),
                color = colors.onAccent,
                modifier = Modifier
                    .background(colors.accentToday, RoundedCornerShape(Radii.pill))
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = eventCount.toString() + " 项",
            style = typography.caption,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/* 单条日程: 行首完成勾选,主区域点击编辑,行尾更多操作 */
@Composable
private fun EventRow(
    event: ScheduleEvent,
    courseName: String?,
    onToggleDone: (Boolean) -> Unit,
    onClick: () -> Unit,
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
                onClick = onClick,
            )
            .padding(start = Spacing.xs, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppCheckToggle(
            checked = event.done,
            onCheckedChange = onToggleDone,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.md),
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
                text = secondaryTextOf(event, courseName),
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppIconButton(
            icon = AppIcons.MoreVert,
            contentDescription = "更多操作",
            onClick = onMore,
        )
    }
}

/* 日程更多操作面板: 展示时间与关联信息,提供编辑与两段确认删除 */
@Composable
private fun EventActionsSheet(
    event: ScheduleEvent,
    courseName: String?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppSheet(
        title = event.title,
        onDismissRequest = onDismiss,
        actions = {
            AppButton(
                label = "编辑日程",
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
            ConfirmActionButton(
                label = "删除日程",
                confirmLabel = "确认删除",
                onConfirm = onDelete,
                icon = AppIcons.Delete,
            )
        },
    ) {
        Text(
            text = secondaryTextOf(event, courseName),
            style = typography.body,
            color = colors.onSurface,
        )
        Text(
            text = if (event.done) "状态：已完成" else "状态：未完成",
            style = typography.caption,
            color = if (event.done) colors.onSurfaceVariant else colors.accentToday,
        )
    }
}

/* 顶部状态行,陈述日期、星期与所处周次 */
private fun statusTextOf(today: LocalDate, timetable: Timetable?): String {
    val base = TimeFormat.monthDayLabel(today) + " " + TimeFormat.weekDay(today)
    if (timetable == null) return base
    val week = WeekMath.weekOf(today, timetable.startEpochDay)
    return if (week in 1..timetable.totalWeeks) base + " · 第 " + week + " 周" else base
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
private const val TODAY_LABEL = "今天"
private const val ALL_DAY_SORT_MINUTE = -1
private const val DAYS_PER_WEEK = 7
private const val CELL_SECONDARY_ALPHA = 0.86f
private const val CELL_EVENT_DOT_ALPHA = 0.55f

/* 周历条与行分隔尺寸 */
private val DAY_CELL_GAP = 4.dp
private val DAY_CELL_MIN_HEIGHT = 68.dp
private val DOT_SIZE = 4.dp
private val DOT_GAP = 2.dp
private val DOT_ROW_HEIGHT = 6.dp
private val ROW_DIVIDER_START = 64.dp
