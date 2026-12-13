package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.course.CourseEditDialog

/* 课程表主界面,顶部切换周次并进入课程编辑 */
@Composable
fun TimetableScreen(repository: SchedulerRepository, modifier: Modifier = Modifier) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val term = data.term
    val currentWeek = WeekMath.currentWeek(term)
    var week by remember(term.startEpochDay, term.totalWeeks) { mutableIntStateOf(currentWeek) }
    val shownWeek = week.coerceIn(1, term.totalWeeks.coerceAtLeast(1))
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var editorVisible by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekSelector(
                week = shownWeek,
                totalWeeks = term.totalWeeks,
                currentWeek = currentWeek,
                onPrevious = { week = (shownWeek - 1).coerceAtLeast(1) },
                onNext = { week = (shownWeek + 1).coerceAtMost(term.totalWeeks) },
                onCurrent = { week = currentWeek },
            )
            Text(
                text = term.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                editingCourse = null
                editorVisible = true
            }) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "添加课程")
            }
        }
        TimetableGrid(
            term = term,
            courses = data.courses,
            week = shownWeek,
            showWeekend = data.settings.showWeekend,
            onCourseClick = { course ->
                editingCourse = course
                editorVisible = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        AuthorFooter()
    }

    if (editorVisible) {
        CourseEditDialog(
            initial = editingCourse,
            term = term,
            onDismiss = { editorVisible = false },
            onConfirm = { course ->
                val saved = if (course.id.isEmpty()) course.copy(id = repository.newId()) else course
                repository.upsertCourse(saved)
                editorVisible = false
                message.show("已保存课程")
            },
            onDelete = { course ->
                repository.deleteCourse(course.id)
                editorVisible = false
                message.show("已删除课程")
            },
        )
    }
}