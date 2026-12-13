package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.CourseColorAssigner
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 课程编辑页,分课程属性与课次列表两段;课次在对话框内逐条编辑。
 * 保存时属性与课次一起提交,取消不产生任何写入。
 */
@Composable
fun CourseEditScreen(
    repository: SchedulerRepository,
    /* 为空表示新增课程 */
    courseId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timetable = remember(courseId) { repository.activeTimetable() }
    if (timetable == null) {
        EmptyHint(text = "暂无课表,无法编辑课程", modifier = modifier.fillMaxSize())
    } else {
        CourseEditor(
            repository = repository,
            courseId = courseId,
            timetable = timetable,
            onDone = onDone,
            modifier = modifier,
        )
    }
}

/* 编辑表单本体,草稿状态只在打开期间存在 */
@Composable
private fun CourseEditor(
    repository: SchedulerRepository,
    courseId: String?,
    timetable: Timetable,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current

    val initialCourse = remember(courseId) {
        courseId?.let { TimetableQuery.courseOf(repository.snapshot(), it) }
    }
    val targetId = remember(courseId) { courseId ?: repository.newId(COURSE_ID_PREFIX) }
    val sessions = remember(courseId) {
        mutableStateListOf<Session>().apply {
            addAll(repository.snapshot().sessions.filter { it.courseId == targetId })
        }
    }

    var name by remember(courseId) { mutableStateOf(initialCourse?.name.orEmpty()) }
    var shortName by remember(courseId) { mutableStateOf(initialCourse?.shortName.orEmpty()) }
    var teacher by remember(courseId) { mutableStateOf(initialCourse?.teacher.orEmpty()) }
    var note by remember(courseId) { mutableStateOf(initialCourse?.note.orEmpty()) }
    /* 新增课程时由配色分配器给出默认键,编辑时沿用原键 */
    var colorKey by remember(courseId) {
        mutableStateOf(
            initialCourse?.colorKey
                ?: CourseColorAssigner.assign(TimetableQuery.coursesOf(repository.snapshot(), timetable.id)),
        )
    }
    var sessionDraft by remember { mutableStateOf<Session?>(null) }

    val orderedSessions = sessions.sortedWith(
        compareBy({ it.weekday }, { it.startSection }, { it.endSection }),
    )

    /* 课次列表的空白草稿,标识在进入对话框前生成 */
    fun draftSession(): Session {
        val first = timetable.sections.firstOrNull()?.index ?: 1
        return Session(
            id = repository.newId(SESSION_ID_PREFIX),
            courseId = targetId,
            weekday = 1,
            startSection = first,
            endSection = first,
            weeks = WeekSet(1, timetable.totalWeeks.coerceAtLeast(1)),
        )
    }

    /* 属性与课次一次提交,校验不通过时只提示 */
    fun saveCourse() {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            message.show("请填写课程名")
            return
        }
        repository.upsertCourse(
            Course(
                id = targetId,
                timetableId = timetable.id,
                name = trimmedName,
                shortName = shortName.trim(),
                teacher = teacher.trim(),
                note = note.trim(),
                colorKey = CourseColorKey.normalize(colorKey),
            ),
        )
        repository.replaceSessions(targetId, sessions.toList())
        message.show("已保存课程")
        onDone()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDone) {
                Text(text = "取消", style = typography.label, color = colors.onSurfaceVariant)
            }
            Text(
                text = if (courseId == null) "添加课程" else "编辑课程",
                style = typography.title,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { saveCourse() }) {
                Text(text = "保存", style = typography.label, color = colors.accentToday)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StrokeWidth.hairline)
                .background(colors.outlineVariant),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
        ) {
            FieldLabel(text = "课程属性")
            FormTextField(value = name, onValueChange = { name = it }, label = "课程名")
            FormTextField(value = shortName, onValueChange = { shortName = it }, label = "别名")
            FormTextField(value = teacher, onValueChange = { teacher = it }, label = "教师")
            FormTextField(
                value = note,
                onValueChange = { note = it },
                label = "备注",
                singleLine = false,
                minLines = 2,
            )
            FieldLabel(text = "配色")
            ColorKeyField(colorKey = colorKey, onChange = { colorKey = it })
            FieldLabel(text = "课次")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (sessions.isEmpty()) "暂无课次" else "共 ${sessions.size} 个课次",
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { sessionDraft = draftSession() }) {
                    Text(text = "添加课次", style = typography.label, color = colors.accentToday)
                }
            }
            orderedSessions.forEach { session ->
                SessionRow(
                    session = session,
                    onEdit = { sessionDraft = session },
                    onRemove = { sessions.removeAll { it.id == session.id } },
                )
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (courseId != null) {
                ConfirmActionButton(
                    label = "删除课程",
                    confirmLabel = "确认删除",
                    onConfirm = {
                        repository.deleteCourse(targetId)
                        message.show("已删除课程")
                        onDone()
                    },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }
        AuthorFooter()
    }

    val draft = sessionDraft
    if (draft != null) {
        SessionEditDialog(
            initial = draft,
            isNew = sessions.none { it.id == draft.id },
            sections = timetable.sections,
            totalWeeks = timetable.totalWeeks,
            onDismiss = { sessionDraft = null },
            onConfirm = { edited ->
                val index = sessions.indexOfFirst { it.id == edited.id }
                if (index >= 0) {
                    sessions[index] = edited
                } else {
                    sessions.add(edited)
                }
                sessionDraft = null
            },
        )
    }
}

/* 课次摘要行,列出星期、节次、周次、地点与覆盖标记 */
@Composable
private fun SessionRow(
    session: Session,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.panel)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sm)
            .border(StrokeWidth.hairline, colors.outlineVariant, shape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = weekdayText(session.weekday) + " " +
                        sectionsText(session.startSection, session.endSection),
                    style = typography.body,
                    color = colors.onSurface,
                )
                Text(
                    text = sessionSummary(session),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
            TextButton(onClick = onEdit) {
                Text(text = "编辑", style = typography.label, color = colors.onSurfaceVariant)
            }
            TextButton(onClick = onRemove) {
                Text(text = "删除", style = typography.label, color = colors.danger)
            }
        }
        if (session.timeOverride != null || session.teacher.isNotBlank()) {
            Row(
                modifier = Modifier.padding(top = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                if (session.timeOverride != null) {
                    OverrideTag(
                        text = "时间覆盖 " + timeOverrideText(session.timeOverride),
                        color = colors.accentConflict,
                    )
                }
                if (session.teacher.isNotBlank()) {
                    OverrideTag(text = "教师覆盖 " + session.teacher, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/* 覆盖来源标记,只表达覆盖存在,不改课次本身颜色 */
@Composable
private fun OverrideTag(text: String, color: Color) {
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = color,
        modifier = Modifier
            .border(StrokeWidth.hairline, color, RoundedCornerShape(Radii.sm))
            .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
    )
}

/* 周次与地点的合并文本 */
private fun sessionSummary(session: Session): String {
    val weeks = session.weeks.describe()
    return if (session.location.isBlank()) weeks else weeks + " · " + session.location
}

private const val COURSE_ID_PREFIX = "c"
private const val SESSION_ID_PREFIX = "sn"