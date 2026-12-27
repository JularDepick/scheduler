package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.domain.WeekScheduleQuery
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.rememberNow
import io.github.julardepick.scheduler.ui.components.rememberToday
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime

/*
 * 课表页: 紧凑头部给出课表名与切换入口,周次导航后是今天状态条,
 * 网格直接铺在页面底色上;周次经 rememberSaveable 保存,横纵滚动由网格自身维持。
 * 空白格新建课程,课次块先开只读详情,重叠组先列冲突课程再进详情。
 */
@Composable
fun TimetableScreen(
    repository: SchedulerRepository,
    onEditCourse: (courseId: String?, weekday: Int?, startSection: Int?) -> Unit,
    onOpenCourseManage: () -> Unit,
    onOpenTimetableManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    if (timetable == null) {
        TimetableEmptyCard(
            title = "课表尚未就绪",
            description = "当前没有可用的课表",
            primaryLabel = null,
            onPrimary = null,
            secondaryLabel = null,
            onSecondary = null,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val todayDate = rememberToday()
    val now = rememberNow()
    val currentWeek = WeekMath.currentWeek(timetable)
    val todayWeek = WeekMath.weekOf(todayDate, timetable.startEpochDay)
    var week by rememberSaveable(timetable.id) { mutableIntStateOf(currentWeek) }
    val shownWeek = week.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
    var selectedGroup by remember(timetable.id) { mutableStateOf<List<TimetableBlock>?>(null) }
    var adjustTarget by remember(timetable.id) { mutableStateOf<AdjustTarget?>(null) }
    var highlight by remember(timetable.id) { mutableStateOf<String?>(null) }
    var showJumpSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSwitcher by remember { mutableStateOf(false) }
    val revealVersion = TimetableReveal.version
    val hasCourses = data.courses.any { it.timetableId == timetable.id }
    val dayLimit = if (data.settings.showWeekend) WEEKDAY_COUNT else WORKDAY_COUNT
    val weekClassCount = remember(data, timetable.id, shownWeek, dayLimit) {
        WeekScheduleQuery.daysOf(data, timetable.id, shownWeek)
            .filter { it.weekday <= dayLimit }
            .sumOf { it.schedule.classes.size }
    }

    /* 保存课程或深链进入时定位到目标周次并短暂强调目标课程 */
    LaunchedEffect(timetable.id, revealVersion, data.courses, data.sessions) {
        val reveal = TimetableReveal.take(timetable.id) ?: return@LaunchedEffect
        reveal.week?.let { target ->
            week = target.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
        }
        val courseId = reveal.courseId ?: return@LaunchedEffect
        val firstWeek = data.sessions
            .filter { it.courseId == courseId }
            .flatMap { it.weeks.weeks() }
            .minOrNull()
        if (firstWeek != null) {
            week = firstWeek.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
        }
        highlight = courseId
        delay(HIGHLIGHT_MILLIS)
        highlight = null
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth),
    ) {
        TimetableHeader(
            timetable = timetable,
            onOpenSwitcher = { showSwitcher = true },
            onOpenMore = { showMoreMenu = true },
        )
        WeekSelector(
            week = shownWeek,
            totalWeeks = timetable.totalWeeks,
            currentWeek = currentWeek,
            startEpochDay = timetable.startEpochDay,
            onPrevious = { week = (shownWeek - 1).coerceAtLeast(Timetable.MIN_TOTAL_WEEKS) },
            onNext = { week = (shownWeek + 1).coerceAtMost(timetable.totalWeeks) },
            onCurrent = { week = currentWeek },
            onSelectWeek = { week = it },
        )
        TodayStatusBar(
            timetable = timetable,
            shownWeek = shownWeek,
            todayDate = todayDate,
            now = now,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            TimetableGrid(
                data = data,
                timetable = timetable,
                week = shownWeek,
                showWeekend = data.settings.showWeekend,
                density = data.settings.density,
                onBlockClick = { group -> selectedGroup = group },
                onEmptyCellClick = { weekday, startSection ->
                    onEditCourse(null, weekday, startSection)
                },
                highlightCourseId = highlight,
                onSwipeWeek = { delta ->
                    val target = (shownWeek + delta)
                        .coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
                    if (target != shownWeek) week = target
                },
                modifier = Modifier.fillMaxSize(),
            )
            TimetableEmptyOverlay(
                timetable = timetable,
                hasCourses = hasCourses,
                shownWeek = shownWeek,
                currentWeek = currentWeek,
                todayWeek = todayWeek,
                weekClassCount = weekClassCount,
                hasVisibleSections = timetable.sections.isNotEmpty(),
                onAddCourse = { onEditCourse(null, null, null) },
                onOpenCourseManage = onOpenCourseManage,
                onOpenTimetableManage = onOpenTimetableManage,
                onBackToCurrentWeek = { week = currentWeek },
                onOpenJump = { showJumpSheet = true },
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    val group = selectedGroup
    if (group != null && group.isNotEmpty()) {
        if (group.size > 1) {
            ConflictSheet(
                group = group,
                week = shownWeek,
                onDismiss = { selectedGroup = null },
                onPick = { block -> selectedGroup = listOf(block) },
            )
        } else {
            val block = group.first()
            CourseDetailSheet(
                repository = repository,
                timetable = timetable,
                block = block,
                week = shownWeek,
                onDismiss = { selectedGroup = null },
                onEdit = {
                    selectedGroup = null
                    onEditCourse(block.dayClass.course.id, null, null)
                },
                onAdjust = { session, originalEpochDay, existing ->
                    selectedGroup = null
                    adjustTarget = AdjustTarget(session, originalEpochDay, existing)
                },
            )
        }
    }

    val target = adjustTarget
    if (target != null) {
        val courseName = data.courses.firstOrNull { it.id == target.session.courseId }?.name.orEmpty()
        AdjustmentSheet(
            repository = repository,
            timetable = timetable,
            session = target.session,
            courseName = courseName,
            originalEpochDay = target.originalEpochDay,
            existing = target.existing,
            onDismiss = { adjustTarget = null },
        )
    }

    if (showJumpSheet) {
        WeekJumpSheet(
            week = shownWeek,
            totalWeeks = timetable.totalWeeks,
            currentWeek = currentWeek,
            onDismiss = { showJumpSheet = false },
            onSelect = { picked ->
                showJumpSheet = false
                week = picked.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
            },
        )
    }

    if (showMoreMenu) {
        AppSheet(
            title = MORE_TITLE,
            onDismissRequest = { showMoreMenu = false },
        ) {
            MenuActionRow(
                icon = AppIcons.Today,
                label = "今天",
                subtitle = if (todayWeek in 1..timetable.totalWeeks) {
                    "回到 " + TimeFormat.monthDay(todayDate) + " 所在周"
                } else {
                    "学期外，回到第 " + currentWeek + " 周"
                },
                onClick = {
                    showMoreMenu = false
                    week = currentWeek
                },
            )
            AppDivider()
            MenuActionRow(
                icon = AppIcons.Week,
                label = "周次跳转",
                subtitle = "共 " + timetable.totalWeeks + " 周",
                onClick = {
                    showMoreMenu = false
                    showJumpSheet = true
                },
            )
            AppDivider()
            MenuActionRow(
                icon = AppIcons.Book,
                label = "课程管理",
                subtitle = "搜索、筛选与编辑全部课程",
                onClick = {
                    showMoreMenu = false
                    onOpenCourseManage()
                },
            )
            AppDivider()
            MenuActionRow(
                icon = AppIcons.Timetable,
                label = "课表管理",
                subtitle = "切换课表、开学日期与总周数",
                onClick = {
                    showMoreMenu = false
                    onOpenTimetableManage()
                },
            )
        }
    }

    if (showSwitcher) {
        TimetableSwitchSheet(
            data = data,
            activeId = timetable.id,
            onDismiss = { showSwitcher = false },
            onSelect = { picked ->
                repository.setActiveTimetable(picked.id)
                showSwitcher = false
                message.show("已切换到「" + picked.name + "」")
            },
            onOpenManage = {
                showSwitcher = false
                onOpenTimetableManage()
            },
        )
    }
}

/* 紧凑头部: 课表名作为切换课表的入口,右侧更多菜单收纳页面级动作 */
@Composable
private fun TimetableHeader(
    timetable: Timetable,
    onOpenSwitcher: () -> Unit,
    onOpenMore: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Spacing.pageHorizontal,
                end = Spacing.xs,
                top = Spacing.md,
                bottom = Spacing.xxs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Radii.control))
                .clickable(
                    role = Role.Button,
                    onClickLabel = SWITCH_TIMETABLE_LABEL,
                    onClick = onOpenSwitcher,
                )
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = timetable.name,
                style = typography.heading,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Icon(
                imageVector = AppIcons.ChevronDown,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(Control.iconSize),
            )
        }
        AppIconButton(
            icon = AppIcons.MoreVert,
            contentDescription = MORE_LABEL,
            onClick = onOpenMore,
            tint = colors.onSurface,
        )
    }
}

/* 今天与当前节次状态条常显,学期外或不在当前周时说明今天所处状态 */
@Composable
private fun TodayStatusBar(
    timetable: Timetable,
    shownWeek: Int,
    todayDate: LocalDate,
    now: LocalDateTime,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val todayWeek = WeekMath.weekOf(todayDate, timetable.startEpochDay)
    val inTerm = WeekMath.isWeekInRange(timetable, todayWeek)
    val nowMinute = now.hour * MINUTES_PER_HOUR + now.minute
    val currentSlot = if (inTerm && shownWeek == todayWeek) {
        timetable.sections.firstOrNull { nowMinute >= it.startMinute && nowMinute < it.endMinute }
    } else {
        null
    }
    val weekday = weekdayNames.getOrNull(todayDate.dayOfWeek.value - 1).orEmpty()
    val text = when {
        !inTerm && todayWeek < 1 -> "今天 · 学期尚未开始"
        !inTerm -> "今天 · 学期已结束"
        shownWeek != todayWeek -> "今天 · " + weekday + " · 第 " + todayWeek + " 周"
        currentSlot != null ->
            "今天 · " + weekday + " · 第 " + currentSlot.index + " 节进行中 " +
                TimeFormat.clockRange(currentSlot.startMinute, currentSlot.endMinute)

        else -> "今天 · " + weekday + " · 当前不在节次时间内"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xxs)
            .background(colors.todayTint, RoundedCornerShape(Radii.control))
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(STATUS_DOT_SIZE)
                .background(colors.accentToday, CircleShape),
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = text,
            style = typography.caption,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 三类空态: 无课程、本周无课与学期未开始或已结束,背景网格保持可辨 */
@Composable
private fun TimetableEmptyOverlay(
    timetable: Timetable,
    hasCourses: Boolean,
    shownWeek: Int,
    currentWeek: Int,
    todayWeek: Int,
    weekClassCount: Int,
    hasVisibleSections: Boolean,
    onAddCourse: () -> Unit,
    onOpenCourseManage: () -> Unit,
    onOpenTimetableManage: () -> Unit,
    onBackToCurrentWeek: () -> Unit,
    onOpenJump: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        !hasCourses -> TimetableEmptyCard(
            title = "还没有课程",
            description = "先添加一门课程，课表会自动排好每天的课次",
            primaryLabel = ADD_LABEL,
            onPrimary = onAddCourse,
            secondaryLabel = MANAGE_COURSES_LABEL,
            onSecondary = onOpenCourseManage,
            modifier = modifier,
        )

        !hasVisibleSections -> TimetableEmptyCard(
            title = "还没有节次时间",
            description = "先在课表管理里配置节次时间表",
            primaryLabel = MANAGE_TIMETABLES_LABEL,
            onPrimary = onOpenTimetableManage,
            secondaryLabel = MANAGE_COURSES_LABEL,
            onSecondary = onOpenCourseManage,
            modifier = modifier,
        )

        weekClassCount > 0 -> Unit

        todayWeek < FIRST_WEEK -> TimetableEmptyCard(
            title = "学期尚未开始",
            description = "第 1 周从 " + TimeFormat.date(WeekMath.startDate(timetable)) + " 开始",
            primaryLabel = SET_TERM_LABEL,
            onPrimary = onOpenTimetableManage,
            secondaryLabel = JUMP_LABEL,
            onSecondary = onOpenJump,
            modifier = modifier,
        )

        todayWeek > timetable.totalWeeks -> TimetableEmptyCard(
            title = "学期已结束",
            description = "本学期共 " + timetable.totalWeeks + " 周，已于 " +
                TimeFormat.date(WeekMath.dateOf(timetable, timetable.totalWeeks, LAST_DAY)) + " 结束",
            primaryLabel = SET_TERM_LABEL,
            onPrimary = onOpenTimetableManage,
            secondaryLabel = JUMP_LABEL,
            onSecondary = onOpenJump,
            modifier = modifier,
        )

        shownWeek != currentWeek -> TimetableEmptyCard(
            title = "本周没有课",
            description = "当前是第 " + currentWeek + " 周，可回到本周或为这一周添加课程",
            primaryLabel = BACK_CURRENT_WEEK_LABEL,
            onPrimary = onBackToCurrentWeek,
            secondaryLabel = ADD_LABEL,
            onSecondary = onAddCourse,
            modifier = modifier,
        )

        else -> TimetableEmptyCard(
            title = "本周没有课",
            description = "可以为这一周排一门课程",
            primaryLabel = ADD_LABEL,
            onPrimary = onAddCourse,
            secondaryLabel = JUMP_LABEL,
            onSecondary = onOpenJump,
            modifier = modifier,
        )
    }
}

/* 空态浮层卡片,拦下卡片范围内的点击避免穿透到背后网格的空白格 */
@Composable
private fun TimetableEmptyCard(
    title: String,
    description: String?,
    primaryLabel: String?,
    onPrimary: (() -> Unit)?,
    secondaryLabel: String?,
    onSecondary: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppPanel(
        modifier = modifier
            .padding(horizontal = Spacing.xl)
            .widthIn(max = EMPTY_CARD_MAX_WIDTH)
            .pointerInput(Unit) { detectTapGestures { } },
        padding = Spacing.lg,
        elevation = Shadows.floating,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = title,
                style = typography.heading,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (primaryLabel != null && onPrimary != null) {
                Spacer(modifier = Modifier.height(Spacing.xxs))
                AppButton(
                    label = primaryLabel,
                    onClick = onPrimary,
                    modifier = Modifier.widthIn(min = EMPTY_ACTION_MIN_WIDTH),
                )
            }
            if (secondaryLabel != null && onSecondary != null) {
                AppTextButton(
                    label = secondaryLabel,
                    onClick = onSecondary,
                    tone = AppTextTone.Accent,
                )
            }
        }
    }
}

/* 重叠课程面板: 先列出整组冲突课程,选中一门再进入只读详情 */
@Composable
private fun ConflictSheet(
    group: List<TimetableBlock>,
    week: Int,
    onDismiss: () -> Unit,
    onPick: (TimetableBlock) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppSheet(
        title = "重叠课程（" + group.size + " 门）",
        onDismissRequest = onDismiss,
        actions = {
            AppButton(
                label = CLOSE_LABEL,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
        },
    ) {
        Text(
            text = "这些课程在同一时段重叠，点击查看课程详情",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        group.forEachIndexed { index, block ->
            if (index > 0) AppDivider()
            ConflictRow(block = block, week = week, onClick = { onPick(block) })
        }
    }
}

/* 冲突列表单行,左侧课程色条与名称摘要,右侧箭头提示可点 */
@Composable
private fun ConflictRow(block: TimetableBlock, week: Int, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val dayClass = block.dayClass
    val palette = LocalCourseColors.current[dayClass.course.colorKey]
    val span = dayClass.span
    val detail = buildList {
        add(weekdayNameOf(span.weekday) + " " + sectionsRange(span.startSection, span.endSection))
        add(TimeFormat.clockRange(span.startMinute, span.endMinute))
        if (dayClass.session.location.isNotBlank()) add(dayClass.session.location)
        val teacher = dayClass.session.teacher.ifBlank { dayClass.course.teacher }
        if (teacher.isNotBlank()) add(teacher)
        if (dayClass.adjusted) add("已调课")
        if (!dayClass.session.weeks.contains(week) && !dayClass.adjusted) add("非本周")
    }.joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .clickable(
                role = Role.Button,
                onClickLabel = VIEW_DETAIL_LABEL,
                onClick = onClick,
            )
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(CONFLICT_BAR_WIDTH)
                .height(CONFLICT_BAR_HEIGHT)
                .background(palette.border, RoundedCornerShape(Radii.pill)),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dayClass.course.name,
                style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(Control.iconSize),
        )
    }
}

/* 课表面板内的动作行: 图标、标题、可选副标题与尾部指示 */
@Composable
private fun MenuActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(Control.iconSize),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = typography.body,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(Spacing.sm))
            trailing()
        } else {
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(Control.iconSize),
            )
        }
    }
}

/* 课表切换面板: 列出全部课表与课程数,底部进入课表管理 */
@Composable
private fun TimetableSwitchSheet(
    data: AppData,
    activeId: String,
    onSelect: (Timetable) -> Unit,
    onOpenManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    AppSheet(
        title = SWITCH_TIMETABLE_TITLE,
        onDismissRequest = onDismiss,
        actions = {
            AppButton(
                label = MANAGE_TIMETABLES_LABEL,
                onClick = onOpenManage,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
        },
    ) {
        data.timetables.forEachIndexed { index, timetable ->
            if (index > 0) AppDivider()
            val courseCount = data.courses.count { it.timetableId == timetable.id }
            MenuActionRow(
                icon = AppIcons.Timetable,
                label = timetable.name,
                subtitle = "共 " + timetable.totalWeeks + " 周 · " + courseCount + " 门课程" +
                    if (timetable.id == activeId) " · 当前使用" else "",
                onClick = { onSelect(timetable) },
                trailing = if (timetable.id == activeId) {
                    {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = CURRENT_MARK,
                            tint = colors.accentToday,
                            modifier = Modifier.size(Control.iconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

private data class AdjustTarget(
    val session: Session,
    val originalEpochDay: Long,
    val existing: SessionAdjustment?,
)

private fun weekdayNameOf(weekday: Int): String =
    weekdayNames.getOrNull(weekday - 1).orEmpty()

private fun sectionsRange(start: Int, end: Int): String =
    if (start == end) "第 " + start + " 节" else "第 " + start + "-" + end + " 节"

/* 网格可见天数 */
private const val WEEKDAY_COUNT = 7
private const val WORKDAY_COUNT = 5

private const val FIRST_WEEK = 1
private const val LAST_DAY = 7
private const val MINUTES_PER_HOUR = 60
private const val HIGHLIGHT_MILLIS = 1500L

private val STATUS_DOT_SIZE = 6.dp
private val EMPTY_CARD_MAX_WIDTH = 320.dp
private val EMPTY_ACTION_MIN_WIDTH = 160.dp
private val CONFLICT_BAR_WIDTH = 4.dp
private val CONFLICT_BAR_HEIGHT = 36.dp

private const val ADD_LABEL = "添加课程"
private const val MANAGE_COURSES_LABEL = "课程管理"
private const val MANAGE_TIMETABLES_LABEL = "课表管理"
private const val SET_TERM_LABEL = "设置开学日期"
private const val JUMP_LABEL = "周次跳转"
private const val BACK_CURRENT_WEEK_LABEL = "回到本周"
private const val CLOSE_LABEL = "关闭"
private const val MORE_LABEL = "更多操作"
private const val MORE_TITLE = "课表操作"
private const val SWITCH_TIMETABLE_LABEL = "切换课表"
private const val SWITCH_TIMETABLE_TITLE = "切换课表"
private const val VIEW_DETAIL_LABEL = "查看课程详情"
private const val CURRENT_MARK = "当前课表"

/*
 * 保存课程或深链进入后的定位请求,由课表页消费一次:
 * 指向课程时跳到该课程首个课次所在周并短暂高亮,指向周次时直接切换。
 */
internal data class TimetableRevealRequest(val courseId: String?, val week: Int?)

internal object TimetableReveal {
    private var timetableId: String? = null
    private var request: TimetableRevealRequest? = null
    var version by mutableIntStateOf(0)
        private set

    fun request(timetableId: String, courseId: String) {
        this.timetableId = timetableId
        this.request = TimetableRevealRequest(courseId = courseId, week = null)
        version++
    }

    fun requestWeek(timetableId: String, week: Int) {
        this.timetableId = timetableId
        this.request = TimetableRevealRequest(courseId = null, week = week)
        version++
    }

    fun take(timetableId: String): TimetableRevealRequest? {
        if (this.timetableId != timetableId) return null
        val pending = request
        this.timetableId = null
        request = null
        return pending
    }
}
