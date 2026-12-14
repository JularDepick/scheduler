package io.github.julardepick.scheduler.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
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
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing

/*
 * 课程管理页: 顶部一行课程计数与 48dp 新增入口,列表行整行进入编辑,行尾只留删除;
 * 空态给出新增与导入两个出口。
 */
@Composable
fun CourseManageScreen(
    repository: SchedulerRepository,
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
    val sessionCount = remember(summaries) { summaries.sumOf { it.sessionCount } }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth)
            .background(colors.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.pageHorizontal, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (summaries.isNotEmpty()) {
                Text(
                    text = "${summaries.size} 门课程 · $sessionCount 个课次",
                    style = typography.body,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }
            AppIconButton(
                icon = Icons.Default.Add,
                contentDescription = ADD_LABEL,
                onClick = { onEditCourse(null) },
            )
        }
        if (summaries.isEmpty()) {
            EmptyHint(
                text = EMPTY_HINT,
                actionLabel = ADD_LABEL,
                onAction = { onEditCourse(null) },
                secondaryLabel = IMPORT_LABEL,
                onSecondary = onImport,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                items(items = summaries, key = { it.course.id }) { summary ->
                    CourseRow(
                        summary = summary,
                        onClick = { onEditCourse(summary.course.id) },
                        onDelete = {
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
                        },
                    )
                    AppDivider()
                }
            }
        }
    }
}

/* 单门课程行,左侧课程色条,右侧只留删除,编辑由整行点击承担 */
@Composable
private fun CourseRow(
    summary: CourseSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalCourseColors.current[summary.course.colorKey]
    val shape = RoundedCornerShape(Radii.control)
    AppListRow(
        title = summary.course.name,
        subtitle = subtitleOf(summary),
        leading = {
            Box(
                modifier = Modifier
                    .width(ACCENT_BAR_WIDTH)
                    .height(ACCENT_BAR_HEIGHT)
                    .clip(shape)
                    .background(palette.border),
            )
        },
        onClick = onClick,
        onClickLabel = EDIT_LABEL,
        minHeight = ROW_MIN_HEIGHT,
        /* 行尾删除是独立动作,不并入整行语义,否则读屏只能聚焦整行 */
        mergeSemantics = false,
        trailing = {
            ConfirmActionButton(
                label = DELETE_LABEL,
                confirmLabel = CONFIRM_DELETE_LABEL,
                onConfirm = onDelete,
                icon = Icons.Default.Delete,
            )
        },
    )
}

/* 课次数、周次、地点与教师合成一行副信息 */
private fun subtitleOf(summary: CourseSummary): String = buildList {
    add("${summary.sessionCount} 个课次")
    add(summary.weeks.describe())
    addAll(summary.locations)
    if (summary.course.teacher.isNotBlank()) add(summary.course.teacher)
}.joinToString(" · ")

/* 行内课程色条宽度与高度 */
private val ACCENT_BAR_WIDTH = 4.dp
private val ACCENT_BAR_HEIGHT = 40.dp

/* 统一行高,容纳课程名与两行次信息 */
private val ROW_MIN_HEIGHT = 64.dp

private const val ADD_LABEL = "添加课程"
private const val IMPORT_LABEL = "从文件导入"
private const val EDIT_LABEL = "编辑课程"
private const val DELETE_LABEL = "删除"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val EMPTY_HINT = "还没有课程"
