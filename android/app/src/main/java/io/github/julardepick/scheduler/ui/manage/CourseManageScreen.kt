package io.github.julardepick.scheduler.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.CourseSummary
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.ChoiceRow
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.SelectableCell
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 课程管理页: 顶部搜索、按星期或配色筛选、按名称或教师排序;
 * 列表为轻量行式,点击整行进入编辑,删除收进行尾更多操作并保留撤销。
 */
@Composable
fun CourseManageScreen(
    repository: SchedulerRepository,
    onBack: () -> Unit,
    onEditCourse: (courseId: String?) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val summaries = remember(data, timetable?.id) {
        timetable?.let { TimetableQuery.summarize(data, it.id) }.orEmpty()
    }
    var query by rememberSaveable { mutableStateOf("") }
    var weekdayFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var colorFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var sortByTeacher by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<CourseSummary?>(null) }

    val visible = remember(summaries, query, weekdayFilter, colorFilter, sortByTeacher) {
        val keyword = query.trim()
        summaries
            .filter { summary ->
                val course = summary.course
                val matchesQuery = keyword.isEmpty() ||
                    course.name.contains(keyword, ignoreCase = true) ||
                    course.shortName.contains(keyword, ignoreCase = true) ||
                    course.teacher.contains(keyword, ignoreCase = true) ||
                    summary.locations.any { it.contains(keyword, ignoreCase = true) }
                val matchesWeekday = weekdayFilter == null || weekdayFilter in summary.weekdays
                val matchesColor = colorFilter == null ||
                    CourseColorKey.normalize(course.colorKey) == colorFilter
                matchesQuery && matchesWeekday && matchesColor
            }
            .sortedWith(
                if (sortByTeacher) {
                    compareBy({ it.course.teacher.ifBlank { it.course.name } }, { it.course.name })
                } else {
                    compareBy({ it.course.name }, { it.course.teacher })
                },
            )
    }
    val filterCount = (if (weekdayFilter != null) 1 else 0) + (if (colorFilter != null) 1 else 0)
    val filtering = query.isNotBlank() || filterCount > 0
    val sessionCount = remember(summaries) { summaries.sumOf { it.sessionCount } }

    fun resetFilters() {
        query = ""
        weekdayFilter = null
        colorFilter = null
    }

    fun deleteCourse(summary: CourseSummary) {
        val deletion = repository.deleteCourseWithUndo(summary.course.id)
        if (deletion == null) {
            message.show("课程已不存在")
        } else {
            message.showUndo(
                text = "已删除课程「" + deletion.course.name + "」与 " +
                    deletion.sessions.size + " 个课次",
                onUndo = { repository.restoreCourse(deletion) },
            )
        }
    }

    Column(
        modifier = modifier.fillMaxHeight(),
    ) {
        AppTopBar(
            title = "课程管理",
            onBack = onBack,
            actions = {
                AppIconButton(
                    icon = AppIcons.Add,
                    contentDescription = ADD_LABEL,
                    onClick = { onEditCourse(null) },
                    tint = colors.accentToday,
                    tonal = true,
                )
            },
        )
        if (summaries.isEmpty()) {
            EmptyHint(
                text = EMPTY_HINT,
                icon = AppIcons.Book,
                actionLabel = ADD_LABEL,
                onAction = { onEditCourse(null) },
                secondaryLabel = IMPORT_LABEL,
                onSecondary = onImport,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextInput(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = SEARCH_HINT,
                )
                if (query.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    AppIconButton(
                        icon = AppIcons.Close,
                        contentDescription = CLEAR_SEARCH_LABEL,
                        onClick = { query = "" },
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                AppButton(
                    label = if (filterCount == 0) FILTER_LABEL else FILTER_LABEL + " · " + filterCount,
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.weight(1f),
                    tone = AppButtonTone.Secondary,
                    fillWidth = true,
                )
                AppButton(
                    label = if (sortByTeacher) SORT_TEACHER_LABEL else SORT_NAME_LABEL,
                    onClick = { showSortSheet = true },
                    modifier = Modifier.weight(1f),
                    tone = AppButtonTone.Secondary,
                    fillWidth = true,
                )
            }
            Text(
                text = when {
                    filtering -> "筛选出 " + visible.size + " / 共 " + summaries.size + " 门课程"
                    else -> "共 " + summaries.size + " 门课程 · " + sessionCount + " 个课次"
                },
                style = typography.caption,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = Spacing.pageHorizontal,
                    end = Spacing.pageHorizontal,
                    top = Spacing.xxs,
                    bottom = Spacing.xs,
                ),
            )
            if (visible.isEmpty()) {
                EmptyHint(
                    text = NO_MATCH_HINT,
                    icon = AppIcons.Search,
                    actionLabel = RESET_FILTER_LABEL,
                    onAction = { resetFilters() },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = Spacing.xxl),
                ) {
                    itemsIndexed(items = visible, key = { _, summary -> summary.course.id }) { index, summary ->
                        if (index > 0) AppDivider()
                        CourseRow(
                            summary = summary,
                            onClick = { onEditCourse(summary.course.id) },
                            onMore = { actionTarget = summary },
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterSheet(
            weekdayFilter = weekdayFilter,
            colorFilter = colorFilter,
            onWeekdayChange = { weekdayFilter = it },
            onColorChange = { colorFilter = it },
            onReset = {
                weekdayFilter = null
                colorFilter = null
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showSortSheet) {
        AppSheet(
            title = "排序方式",
            onDismissRequest = { showSortSheet = false },
        ) {
            ChoiceRow(
                label = SORT_BY_NAME,
                selected = !sortByTeacher,
                onClick = {
                    sortByTeacher = false
                    showSortSheet = false
                },
            )
            AppDivider()
            ChoiceRow(
                label = SORT_BY_TEACHER,
                selected = sortByTeacher,
                onClick = {
                    sortByTeacher = true
                    showSortSheet = false
                },
            )
        }
    }

    val target = actionTarget
    if (target != null) {
        CourseActionSheet(
            summary = target,
            onEdit = {
                actionTarget = null
                onEditCourse(target.course.id)
            },
            onDelete = {
                actionTarget = null
                deleteCourse(target)
            },
            onDismiss = { actionTarget = null },
        )
    }
}

/* 单行课程: 配色头像、课程名与摘要,行尾更多操作收纳编辑与删除 */
@Composable
private fun CourseRow(
    summary: CourseSummary,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val palette = LocalCourseColors.current[CourseColorKey.normalize(summary.course.colorKey)]
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    AppListRow(
        title = summary.course.name,
        subtitle = subtitleOf(summary),
        leading = {
            Box(
                modifier = Modifier
                    .size(AVATAR_SIZE)
                    .background(palette?.container ?: colors.surfaceVariant, shape)
                    .border(StrokeWidth.hairline, palette?.border ?: colors.outlineVariant, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = summary.course.displayName.take(1).ifEmpty { QUESTION_MARK },
                    style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = palette?.content ?: colors.onSurface,
                    maxLines = 1,
                )
            }
        },
        trailing = {
            AppIconButton(
                icon = AppIcons.MoreVert,
                contentDescription = MORE_LABEL,
                onClick = onMore,
                tint = colors.onSurfaceVariant,
            )
        },
        onClick = onClick,
        onClickLabel = EDIT_LABEL,
        minHeight = ROW_MIN_HEIGHT,
        /* 行尾更多操作是独立动作,不并入整行语义 */
        mergeSemantics = false,
    )
}

/* 筛选面板: 按星期与配色过滤,底部提供重置与完成 */
@Composable
private fun FilterSheet(
    weekdayFilter: Int?,
    colorFilter: String?,
    onWeekdayChange: (Int?) -> Unit,
    onColorChange: (String?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val hasFilter = weekdayFilter != null || colorFilter != null
    val weekdayOptions = remember { listOf<Int?>(null) + (1..WEEK_DAYS).toList() }
    AppSheet(
        title = FILTER_TITLE,
        onDismissRequest = onDismiss,
        actions = {
            AppButton(
                label = RESET_FILTER_LABEL,
                onClick = onReset,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                enabled = hasFilter,
                fillWidth = true,
            )
            AppButton(
                label = DONE_LABEL,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
        },
    ) {
        Text(
            text = "星期",
            style = typography.label,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.xs),
        )
        OptionGrid(count = weekdayOptions.size, columns = WEEKDAY_COLUMNS) { index ->
            val weekday = weekdayOptions[index]
            SelectableCell(
                label = weekday?.let { weekdayNameOf(it) } ?: ALL_LABEL,
                selected = weekdayFilter == weekday,
                onClick = { onWeekdayChange(weekday) },
            )
        }
        Text(
            text = "配色",
            style = typography.label,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.xs, top = Spacing.sm),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            ColorFilterChip(
                label = ALL_LABEL,
                swatch = null,
                selected = colorFilter == null,
                onClick = { onColorChange(null) },
            )
            CourseColorKey.all.forEach { key ->
                ColorFilterChip(
                    label = colorNameOf(key),
                    swatch = LocalCourseColors.current[key]?.border,
                    selected = colorFilter == key,
                    onClick = { onColorChange(if (colorFilter == key) null else key) },
                )
            }
        }
    }
}

/* 配色筛选项: 圆形色点配名称,选中态描边取强调色 */
@Composable
private fun ColorFilterChip(
    label: String,
    swatch: Color?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    Column(
        modifier = Modifier
            .heightIn(min = Control.touchTarget)
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(SWATCH_SIZE)
                .background(swatch ?: colors.surfaceVariant, CircleShape)
                .border(
                    width = if (selected) StrokeWidth.accentBar else StrokeWidth.hairline,
                    color = when {
                        selected -> colors.accentToday
                        swatch == null -> colors.outline
                        else -> swatch
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (swatch == null) {
                Icon(
                    imageVector = if (selected) AppIcons.Check else AppIcons.Filter,
                    contentDescription = null,
                    tint = if (selected) colors.accentToday else colors.onSurfaceVariant,
                    modifier = Modifier.size(SWATCH_ICON_SIZE),
                )
            }
        }
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = label,
            style = typography.caption,
            color = if (selected) colors.accentToday else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 课程操作面板: 编辑入口与需二次确认的删除入口 */
@Composable
private fun CourseActionSheet(
    summary: CourseSummary,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val palette = LocalCourseColors.current[CourseColorKey.normalize(summary.course.colorKey)]
    val shape = RoundedCornerShape(Radii.control)
    AppSheet(
        title = ACTION_TITLE,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(AVATAR_SIZE)
                    .background(palette?.container ?: colors.surfaceVariant, shape)
                    .border(StrokeWidth.hairline, palette?.border ?: colors.outlineVariant, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = summary.course.displayName.take(1).ifEmpty { QUESTION_MARK },
                    style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = palette?.content ?: colors.onSurface,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.course.name,
                    style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleOf(summary),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AppDivider()
        ActionRow(
            icon = AppIcons.Edit,
            title = EDIT_LABEL,
            subtitle = EDIT_SUBTITLE,
            onClick = onEdit,
        )
        AppDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConfirmActionButton(
                label = DELETE_LABEL,
                confirmLabel = CONFIRM_DELETE_LABEL,
                onConfirm = onDelete,
                icon = AppIcons.Delete,
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = DELETE_HINT,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/* 面板内动作行: 图标、标题与副标题,48dp 命中区 */
@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.sm),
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
                text = title,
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
    }
}

/* 星期点选网格,固定四列,单元格按等宽分布 */
@Composable
private fun OptionGrid(
    count: Int,
    columns: Int,
    modifier: Modifier = Modifier,
    cell: @Composable (Int) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        (0 until count).chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Control.gridCellGap),
            ) {
                row.forEach { index ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        cell(index)
                    }
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/* 课次数、周次、地点、别名与教师合成一行副信息 */
private fun subtitleOf(summary: CourseSummary): String = buildList {
    add(summary.sessionCount.toString() + " 个课次")
    if (summary.sessionCount > 0) add(summary.weeks.describe())
    addAll(summary.locations)
    if (summary.course.shortName.isNotBlank()) add("别名 " + summary.course.shortName)
    if (summary.course.teacher.isNotBlank()) add(summary.course.teacher)
}.joinToString(" · ")

private fun weekdayNameOf(weekday: Int): String =
    weekdayNames.getOrNull(weekday - 1).orEmpty()

private fun colorNameOf(key: String): String = when (key) {
    CourseColorKey.BLUE -> "蓝"
    CourseColorKey.TEAL -> "青"
    CourseColorKey.GREEN -> "绿"
    CourseColorKey.AMBER -> "琥珀"
    CourseColorKey.ORANGE -> "橙"
    CourseColorKey.RED -> "红"
    CourseColorKey.PINK -> "粉"
    CourseColorKey.PURPLE -> "紫"
    CourseColorKey.INDIGO -> "靛"
    CourseColorKey.BROWN -> "棕"
    else -> "其他"
}

/* 行高、头像与色点尺寸 */
private val ROW_MIN_HEIGHT = 68.dp
private val AVATAR_SIZE = 40.dp
private val SWATCH_SIZE = 28.dp
private val SWATCH_ICON_SIZE = 16.dp

private const val WEEK_DAYS = 7
private const val WEEKDAY_COLUMNS = 4

private const val ADD_LABEL = "添加课程"
private const val IMPORT_LABEL = "从文件导入"
private const val EDIT_LABEL = "编辑课程"
private const val EDIT_SUBTITLE = "修改课程属性与全部课次"
private const val DELETE_LABEL = "删除课程"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val DELETE_HINT = "删除后可在提示条撤销"
private const val MORE_LABEL = "更多操作"
private const val CLEAR_SEARCH_LABEL = "清除搜索"
private const val SEARCH_HINT = "搜索课程名、教师或地点"
private const val FILTER_LABEL = "筛选"
private const val FILTER_TITLE = "筛选课程"
private const val SORT_NAME_LABEL = "排序：名称"
private const val SORT_TEACHER_LABEL = "排序：教师"
private const val SORT_BY_NAME = "按课程名排序"
private const val SORT_BY_TEACHER = "按教师排序"
private const val ALL_LABEL = "全部"
private const val RESET_FILTER_LABEL = "重置"
private const val DONE_LABEL = "完成"
private const val ACTION_TITLE = "课程操作"
private const val EMPTY_HINT = "还没有课程"
private const val NO_MATCH_HINT = "没有匹配的课程"
private const val QUESTION_MARK = "?"
