package io.github.julardepick.scheduler.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.CourseSummary
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/* 课程管理页,按课程聚合课次数、周次摘要与地点,行内进入编辑,空态给出导入出口 */
@Composable
fun CourseManageScreen(
    repository: SchedulerRepository,
    onEditCourse: (courseId: String) -> Unit,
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "课程", style = typography.title, color = colors.onSurface)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${summaries.size} 门",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
        if (summaries.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyHint(
                    text = "还没有课程,可先添加课程或从文件导入课表",
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onImport,
                    modifier = Modifier.padding(bottom = Spacing.lg),
                ) {
                    Text(text = "导入课表", style = typography.label)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                items(items = summaries, key = { it.course.id }) { summary ->
                    CourseSummaryRow(
                        summary = summary,
                        onClick = { onEditCourse(summary.course.id) },
                        onDelete = {
                            repository.deleteCourse(summary.course.id)
                            message.show("已删除课程")
                        },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg)
                            .height(StrokeWidth.hairline)
                            .background(colors.outlineVariant),
                    )
                }
            }
        }
        AuthorFooter()
    }
}

/* 单门课程的聚合行,点击进入编辑 */
@Composable
private fun CourseSummaryRow(
    summary: CourseSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val courseColors = LocalCourseColors.current
    val metrics = LocalTimetableMetrics.current
    val accent = courseColors[summary.course.colorKey]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(ACCENT_BAR_WIDTH)
                .height(ACCENT_BAR_HEIGHT)
                .clip(RoundedCornerShape(metrics.blockCorner))
                .background(accent.border),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = summary.course.name,
                    style = typography.heading,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary.course.shortName.isNotBlank()) {
                    Text(
                        text = "  " + summary.course.shortName,
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (summary.course.teacher.isNotBlank()) {
                Text(
                    text = summary.course.teacher,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = countAndWeeks(summary),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            if (summary.locations.isNotEmpty()) {
                Text(
                    text = summary.locations.joinToString("、"),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TextButton(onClick = onClick) {
            Text(text = "编辑", style = typography.label)
        }
        ConfirmActionButton(
            label = "删除",
            confirmLabel = "确认删除",
            onConfirm = onDelete,
        )
    }
}

/* 课次数与周次摘要,无课次时只给计数 */
private fun countAndWeeks(summary: CourseSummary): String =
    if (summary.sessionCount == 0) {
        "0 个课次"
    } else {
        "${summary.sessionCount} 个课次 · " + summary.weeks.describe()
    }

private val ACCENT_BAR_WIDTH = 4.dp
private val ACCENT_BAR_HEIGHT = 44.dp
