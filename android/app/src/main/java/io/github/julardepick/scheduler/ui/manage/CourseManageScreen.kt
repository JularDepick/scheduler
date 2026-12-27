package io.github.julardepick.scheduler.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.R
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.CourseSummary
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 课程管理页: 顶部标题与新增入口,课程以卡片列表呈现;
 * 卡片左侧为课程色头像,中部为课程摘要,行尾删除,整张卡片进入编辑。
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
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val summaries = remember(data, timetable?.id) {
        timetable?.let { TimetableQuery.summarize(data, it.id) }.orEmpty()
    }
    val sessionCount = remember(summaries) { summaries.sumOf { it.sessionCount } }
    val subtitle = if (summaries.isEmpty()) {
        "暂无课程"
    } else {
        summaries.size.toString() + " 门课程 · " + sessionCount + " 个课次"
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth),
    ) {
        PageHeader(
            title = "课程",
            subtitle = subtitle,
            actions = {
                AppIconButton(
                    icon = io.github.julardepick.scheduler.ui.icons.AppIcons.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    tint = colors.onSurface,
                )
                AppIconButton(
                    icon = io.github.julardepick.scheduler.ui.icons.AppIcons.Add,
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
                icon = ImageVector.vectorResource(R.drawable.ic_tab_courses),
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
                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl),
            ) {
                items(items = summaries, key = { it.course.id }) { summary ->
                    CourseCard(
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
                }
            }
        }
    }
}

/* 单门课程卡片: 色块头像、课程摘要与行尾删除 */
@Composable
private fun CourseCard(
    summary: CourseSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalCourseColors.current[summary.course.colorKey]
    val shape = RoundedCornerShape(Radii.control)
    AppPanel(
        modifier = Modifier.padding(
            start = Spacing.pageHorizontal,
            end = Spacing.pageHorizontal,
            top = CARD_GAP,
            bottom = CARD_GAP,
        ),
        padding = 0.dp,
    ) {
        AppListRow(
            title = summary.course.name,
            subtitle = subtitleOf(summary),
            leading = {
                Box(
                    modifier = Modifier
                        .size(AVATAR_SIZE)
                        .background(palette.container, shape)
                        .border(StrokeWidth.hairline, palette.border, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = summary.course.displayName.take(1).ifEmpty { QUESTION_MARK },
                        style = LocalAppTypography.current.heading.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.content,
                        maxLines = 1,
                    )
                }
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
                    icon = io.github.julardepick.scheduler.ui.icons.AppIcons.Delete,
                )
            },
        )
    }
}

/* 课次数、周次、地点与教师合成一行副信息 */
private fun subtitleOf(summary: CourseSummary): String = buildList {
    add(summary.sessionCount.toString() + " 个课次")
    if (summary.sessionCount > 0) add(summary.weeks.describe())
    addAll(summary.locations)
    if (summary.course.teacher.isNotBlank()) add(summary.course.teacher)
}.joinToString(" · ")

/* 行高与头像尺寸 */
private val ROW_MIN_HEIGHT = 76.dp
private val AVATAR_SIZE = 46.dp
private val CARD_GAP = 3.dp

private const val ADD_LABEL = "添加课程"
private const val IMPORT_LABEL = "从文件导入"
private const val EDIT_LABEL = "编辑课程"
private const val DELETE_LABEL = "删除"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val EMPTY_HINT = "还没有课程"
private const val QUESTION_MARK = "?"
