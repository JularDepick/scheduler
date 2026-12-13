package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.SessionBlock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 课程表页: 课表名与周次切换、固定表头网格、只读详情入口与作者页脚 */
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
    val todayWeek = WeekMath.weekOf(WeekMath.today(), timetable.startEpochDay)
    var week by remember(timetable.id) { mutableIntStateOf(currentWeek) }
    val shownWeek = week.coerceIn(Timetable.MIN_TOTAL_WEEKS, timetable.totalWeeks)
    var selected by remember { mutableStateOf<SessionBlock?>(null) }
    val hasCourses = data.courses.any { it.timetableId == timetable.id }

    Column(modifier = modifier.fillMaxSize()) {
        TimetableHeader(
            timetable = timetable,
            week = shownWeek,
            currentWeek = currentWeek,
            onPrevious = { week = (shownWeek - 1).coerceAtLeast(Timetable.MIN_TOTAL_WEEKS) },
            onNext = { week = (shownWeek + 1).coerceAtMost(timetable.totalWeeks) },
            onCurrent = { week = currentWeek },
            onAdd = { onEditCourse(null) },
        )
        TermNotice(timetable = timetable, todayWeek = todayWeek)
        if (hasCourses) {
            TimetableGrid(
                data = data,
                timetable = timetable,
                week = shownWeek,
                showWeekend = data.settings.showWeekend,
                onBlockClick = { selected = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            EmptyTimetable(
                onAdd = { onEditCourse(null) },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
        AuthorFooter()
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
                repository.deleteCourse(course.id)
                selected = null
                message.show("已删除课程")
            },
        )
    }
}

/* 顶部区,课表名与新增入口同排,周次切换条在下 */
@Composable
private fun TimetableHeader(
    timetable: Timetable,
    week: Int,
    currentWeek: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCurrent: () -> Unit,
    onAdd: () -> Unit,
) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = timetable.name,
                style = typography.heading,
                color = semantic.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onAdd) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "添加课程")
            }
        }
        WeekSelector(
            week = week,
            totalWeeks = timetable.totalWeeks,
            currentWeek = currentWeek,
            onPrevious = onPrevious,
            onNext = onNext,
            onCurrent = onCurrent,
            modifier = Modifier.padding(horizontal = Spacing.xs),
        )
    }
}

/* 学期未开始或已超出总周数时的提示条 */
@Composable
private fun TermNotice(timetable: Timetable, todayWeek: Int) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    val text = when {
        todayWeek < FIRST_WEEK -> "学期尚未开始,第 1 周从 ${TimeFormat.date(WeekMath.startDate(timetable))} 开始"
        todayWeek > timetable.totalWeeks -> "已超出学期周次,本表共 ${timetable.totalWeeks} 周"
        else -> return
    }
    Text(
        text = text,
        style = typography.caption,
        color = semantic.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(semantic.surfaceVariant)
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    )
}

/* 无课程时的空态,保留添加入口 */
@Composable
private fun EmptyTimetable(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    Box(modifier = modifier.fillMaxSize()) {
        EmptyHint(text = EMPTY_COURSE_HINT)
        TextButton(
            onClick = onAdd,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.xl),
        ) {
            Text(text = "添加课程", style = typography.label, color = semantic.onSurface)
        }
    }
}

private const val FIRST_WEEK = 1

private const val EMPTY_COURSE_HINT = "还没有课程,点右上角加号或下方按钮添加"
