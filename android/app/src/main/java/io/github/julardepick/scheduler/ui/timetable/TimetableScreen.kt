package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.components.rememberToday
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.delay

/*
 * 课表页: 顶部周次条与新增入口,随后是学期提示与网格,空表时给出唯一主动作。
 * 周次经 rememberSaveable 保存,切换标签与旋转后回到同一周;
 * 横纵滚动位置由网格自身的可保存滚动状态维持。
 */
@Composable
fun TimetableScreen(
    repository: SchedulerRepository,
    onEditCourse: (courseId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    if (timetable == null) {
        EmptyHint(text = "课表尚未就绪", modifier = modifier.fillMaxSize())
        return
    }

    val currentWeek = WeekMath.currentWeek(timetable)
    val todayWeek = WeekMath.weekOf(rememberToday(), timetable.startEpochDay)
    var week by rememberSaveable(timetable.id) { mutableIntStateOf(currentWeek) }
    val shownWeek = week.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
    var selected by remember { mutableStateOf<SessionBlock?>(null) }
    var highlight by remember { mutableStateOf<String?>(null) }
    val hasCourses = data.courses.any { it.timetableId == timetable.id }
    /* 本周是否有可绘制的课次, 用于在网格之上给出提示而不是把网格藏起来 */
    val weekHasBlocks = remember(data.sessions, data.courses, shownWeek, timetable.id) {
        TimetableQuery.weekBlocks(data, timetable.id, shownWeek).isNotEmpty()
    }

    /* 保存课程后跳回该课程首个课次所在周,并短暂强调对应块 */
    LaunchedEffect(timetable.id, data.sessions) {
        val courseId = TimetableReveal.take(timetable.id) ?: return@LaunchedEffect
        val firstWeek = data.sessions
            .filter { it.courseId == courseId }
            .flatMap { it.weeks.weeks() }
            .minOrNull() ?: return@LaunchedEffect
        week = firstWeek.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
        highlight = courseId
        delay(HIGHLIGHT_MILLIS)
        highlight = null
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.pageHorizontal, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekSelector(
                week = shownWeek,
                totalWeeks = timetable.totalWeeks,
                currentWeek = currentWeek,
                onPrevious = { week = shownWeek - 1 },
                onNext = { week = shownWeek + 1 },
                onCurrent = { week = currentWeek },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(Control.actionGap))
            AppIconButton(
                icon = Icons.Default.Add,
                contentDescription = ADD_LABEL,
                onClick = { onEditCourse(null) },
            )
        }
        TermNotice(timetable = timetable, todayWeek = todayWeek)
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            TimetableGrid(
                data = data,
                timetable = timetable,
                week = shownWeek,
                showWeekend = data.settings.showWeekend,
                density = data.settings.density,
                onBlockClick = { selected = it },
                highlightCourseId = highlight,
                modifier = Modifier.fillMaxSize(),
            )
            if (!weekHasBlocks) {
                val semantic = LocalSemanticColors.current
                val typography = LocalAppTypography.current
                Text(
                    text = if (hasCourses) EMPTY_WEEK_HINT else EMPTY_TIMETABLE_HINT,
                    style = typography.caption,
                    color = semantic.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(semantic.surface, RoundedCornerShape(Radii.panel))
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                )
            }
        }
    }

    val block = selected
    val course = block?.let { shown -> data.courses.firstOrNull { it.id == shown.course.id } }
    if (block != null && course != null) {
        CourseDetailSheet(
            course = course,
            block = block,
            sessions = data.sessions.filter { it.courseId == course.id },
            onDismiss = { selected = null },
            onEdit = {
                selected = null
                onEditCourse(course.id)
            },
            onDelete = {
                val deletion = repository.deleteCourseWithUndo(course.id)
                selected = null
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
        )
    }
}

/* 学期未开始或已超出总周数时的状态行 */
@Composable
private fun TermNotice(timetable: Timetable, todayWeek: Int) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    val text = when {
        todayWeek < FIRST_WEEK ->
            "第 1 周从 " + TimeFormat.date(WeekMath.startDate(timetable)) + " 开始"

        todayWeek > timetable.totalWeeks ->
            "已超出学期,本表共 " + timetable.totalWeeks + " 周"

        else -> return
    }
    Text(
        text = text,
        style = typography.caption,
        color = semantic.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(semantic.surfaceVariant)
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
    )
}


/*
 * 保存课程后的定位请求,由课程编辑页写入、课表页消费一次,
 * 使编辑非本周课程返回后仍能看到刚保存的结果。
 */
internal object TimetableReveal {
    private var timetableId: String? = null
    private var courseId: String? = null

    fun request(timetableId: String, courseId: String) {
        this.timetableId = timetableId
        this.courseId = courseId
    }

    fun take(timetableId: String): String? {
        if (this.timetableId != timetableId) return null
        val pending = courseId
        this.timetableId = null
        courseId = null
        return pending
    }
}

/* 学期首周序号 */
private const val FIRST_WEEK = 1


/* 保存定位的高亮时长 */
private const val HIGHLIGHT_MILLIS = 1500L

private const val ADD_LABEL = "添加课程"

private const val EMPTY_TIMETABLE_HINT = "还没有课程,点右上角添加"
private const val EMPTY_WEEK_HINT = "本周没有课"
