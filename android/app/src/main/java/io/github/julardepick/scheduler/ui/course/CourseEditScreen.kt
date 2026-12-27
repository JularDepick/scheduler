package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.CourseColorAssigner
import io.github.julardepick.scheduler.domain.TimetableQuery
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.LocalExitGuard
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.timetable.TimetableReveal

/*
 * 课程编辑页: 顶部栏带返回与保存,底部固定动作条,内容区独立滚动;
 * 课次改在独立的课次编辑页内完成,课程属性与课次在保存时一起提交。
 */
@Composable
fun CourseEditScreen(
    repository: SchedulerRepository,
    /* 为空表示新增课程 */
    courseId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /* 新增课程时从空白格带入的星期与起始节预填 */
    weekday: Int? = null,
    startSection: Int? = null,
) {
    val data by repository.data.collectAsState()
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    if (timetable == null) {
        EmptyHint(text = "暂无课表", modifier = modifier.fillMaxSize())
    } else {
        CourseEditor(
            repository = repository,
            courseId = courseId,
            timetable = timetable,
            onDone = onDone,
            modifier = modifier,
            weekday = weekday,
            startSection = startSection,
        )
    }
}

/* 编辑表单本体,草稿经 rememberSaveable 保存,重建后不丢输入 */
@Composable
private fun CourseEditor(
    repository: SchedulerRepository,
    courseId: String?,
    timetable: Timetable,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    weekday: Int? = null,
    startSection: Int? = null,
) {
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current

    val initialCourse = remember(courseId) {
        courseId?.let { TimetableQuery.courseOf(repository.snapshot(), it) }
    }
    /* 新增课程的标识也要跨重建保持,否则旋转后草稿与基准对不上 */
    val targetId = rememberSaveable(courseId) { courseId ?: repository.newId(COURSE_ID_PREFIX) }
    /* 新增课程时先给一个默认课次,从空白格进入则带入星期与起始节 */
    val initialSessions = remember(courseId, timetable.id, weekday, startSection) {
        if (courseId == null) {
            val start = resolveStartSection(timetable, startSection)
            listOf(
                Session(
                    id = repository.newId("sn"),
                    courseId = targetId,
                    weekday = (weekday ?: 1).coerceIn(1, 7),
                    startSection = start,
                    endSection = endSectionFor(timetable, start),
                    weeks = WeekSet(1, timetable.totalWeeks, WeekParity.ALL),
                ),
            )
        } else {
            repository.snapshot().sessions.filter { it.courseId == targetId }
        }
    }
    val sessions = rememberSaveable(courseId, saver = FormDraft.sessionListSaver) {
        mutableStateListOf<Session>().apply { addAll(initialSessions) }
    }

    /* 初始课次同样跨重建保持,作为脏判定的基准,避免旋转后被误判为有未保存修改 */
    val baselineSessions = rememberSaveable(courseId, saver = FormDraft.sessionListSaver) {
        mutableStateListOf<Session>().apply { addAll(initialSessions) }
    }

    var name by rememberSaveable(courseId) { mutableStateOf(initialCourse?.name.orEmpty()) }
    var shortName by rememberSaveable(courseId) { mutableStateOf(initialCourse?.shortName.orEmpty()) }
    var teacher by rememberSaveable(courseId) { mutableStateOf(initialCourse?.teacher.orEmpty()) }
    var note by rememberSaveable(courseId) { mutableStateOf(initialCourse?.note.orEmpty()) }
    /* 新增课程时由配色分配器给出默认键,编辑时沿用原键 */
    var colorKey by rememberSaveable(courseId) {
        mutableStateOf(
            initialCourse?.colorKey
                ?: CourseColorAssigner.assign(
                    TimetableQuery.coursesOf(repository.snapshot(), timetable.id),
                ),
        )
    }
    var sessionDraft by rememberSaveable(courseId, stateSaver = FormDraft.sessionDraftSaver) {
        mutableStateOf<Session?>(null)
    }
    var nameTouched by remember { mutableStateOf(false) }
    /* 只有真正聚焦过再失焦才提示必填, 避免打开页面就飘红 */
    var nameFocused by remember { mutableStateOf(false) }

    val baseline = remember(courseId) {
        listOf(
            initialCourse?.name.orEmpty(),
            initialCourse?.shortName.orEmpty(),
            initialCourse?.teacher.orEmpty(),
            initialCourse?.note.orEmpty(),
        )
    }
    val dirty = listOf(name, shortName, teacher, note) != baseline ||
        sessions.toList() != baselineSessions.toList()
    val nameError = if (nameTouched && name.isBlank()) "课程名不能为空" else null
    val canSave = name.isNotBlank()
    val orderedSessions = sessions.sortedWith(
        compareBy({ it.weekday }, { it.startSection }, { it.endSection }),
    )

    /* 未保存标记上报给宿主,返回与取消都经宿主的确认通道 */
    val guard = LocalExitGuard.current
    val sessionOpen = sessionDraft != null
    SideEffect { guard.setDirty(dirty || sessionOpen) }
    DisposableEffect(Unit) { onDispose { guard.setDirty(false) } }


    /* 课次列表的空白草稿,标识在进入编辑页前生成 */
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

    /* 属性与课次一次提交,课程名缺失时只标记字段,不产生写入 */
    fun saveCourse() {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            nameTouched = true
            return
        }
        repository.saveCourse(
            Course(
                id = targetId,
                timetableId = timetable.id,
                name = trimmedName,
                shortName = shortName.trim(),
                teacher = teacher.trim(),
                note = note.trim(),
                colorKey = CourseColorKey.normalize(colorKey),
            ),
            sessions.toList(),
        )
        TimetableReveal.request(timetable.id, targetId)
        message.show("已保存课程")
        onDone()
    }

    val draft = sessionDraft
    if (draft != null) {
        val draftIsNew = sessions.none { it.id == draft.id }
        val deleteDraft: (() -> Unit)? = if (draftIsNew) {
            null
        } else {
            {
                sessions.removeAll { it.id == draft.id }
                sessionDraft = null
            }
        }
        SessionEditScreen(
            initial = draft,
            isNew = draftIsNew,
            sections = timetable.sections,
            totalWeeks = timetable.totalWeeks,
            startEpochDay = timetable.startEpochDay,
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
            onDelete = deleteDraft,
            onDuplicate = { copied ->
                sessionDraft = copied.copy(id = repository.newId(SESSION_ID_PREFIX))
            },
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.surface)
                .imePadding(),
        ) {
            AppTopBar(
                title = if (courseId == null) "添加课程" else "编辑课程",
                onBack = { guard.requestExit { onDone() } },
                actions = {
                    AppTextButton(
                        label = SAVE_LABEL,
                        onClick = { saveCourse() },
                        tone = AppTextTone.Accent,
                        enabled = canSave,
                    )
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.pageHorizontal),
            ) {
                AppPanel(padding = Spacing.lg) {
                    FormTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "课程名",
                        required = true,
                        errorText = nameError,
                        onFocusChange = { focused ->
                            if (focused) {
                                nameFocused = true
                            } else if (nameFocused) {
                                nameTouched = true
                            }
                        },
                    )
                    FormTextField(value = shortName, onValueChange = { shortName = it }, label = "别名")
                    FormTextField(value = teacher, onValueChange = { teacher = it }, label = "教师")
                    FormTextField(value = note, onValueChange = { note = it }, label = "备注")
                }
                Spacer(modifier = Modifier.height(Spacing.md))
                AppPanel(padding = Spacing.lg) {
                    Text(
                        text = "配色",
                        style = typography.label,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.sm),
                    )
                    ColorKeyField(colorKey = colorKey, onChange = { colorKey = it })
                }
                Spacer(modifier = Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "课次",
                            style = typography.heading,
                            color = colors.onSurface,
                        )
                        Text(
                            text = if (sessions.isEmpty()) "暂无课次" else "共 ${sessions.size} 个课次",
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    AppTextButton(
                        label = ADD_SESSION_LABEL,
                        onClick = { sessionDraft = draftSession() },
                        tone = AppTextTone.Accent,
                    )
                }
                if (sessions.isEmpty()) {
                    AppPanel(padding = Spacing.lg) {
                        Text(
                            text = "还没有课次,点右上角添加",
                            style = typography.body,
                            color = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    AppPanel(padding = 0.dp) {
                        orderedSessions.forEachIndexed { index, session ->
                            if (index > 0) AppDivider()
                            AppListRow(
                                title = weekdayText(session.weekday) + " " +
                                    sectionsText(session.startSection, session.endSection),
                                subtitle = sessionSubtitle(session),
                                onClick = { sessionDraft = session },
                                onClickLabel = EDIT_SESSION_LABEL,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.xl))
            }
            AppDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (courseId != null) {
                    ConfirmActionButton(
                        label = DELETE_COURSE_LABEL,
                        confirmLabel = CONFIRM_DELETE_LABEL,
                        onConfirm = {
                            val deletion = repository.deleteCourseWithUndo(targetId)
                            onDone()
                            if (deletion != null) {
                                message.showUndo(
                                    text = "已删除课程「" + deletion.course.name + "」与 " +
                                        deletion.sessions.size + " 个课次",
                                    onUndo = { repository.restoreCourse(deletion) },
                                )
                            }
                        },
                        icon = AppIcons.Delete,
                    )
                    Spacer(modifier = Modifier.width(Control.destructiveGap))
                }
                AppButton(
                    label = SAVE_LABEL,
                    onClick = { saveCourse() },
                    enabled = canSave,
                    fillWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* 课次副行: 周次、地点与覆盖信息合成一行 */
private fun sessionSubtitle(session: Session): String = buildList {
    add(session.weeks.describe())
    if (session.location.isNotBlank()) add(session.location)
    if (session.timeOverride != null) add("时间覆盖 " + timeOverrideText(session.timeOverride))
    if (session.teacher.isNotBlank()) add("教师覆盖 " + session.teacher)
}.joinToString(" · ")

/* 解析预填起始节,缺失或不在节次表时回落到首节 */
private fun resolveStartSection(timetable: Timetable, requested: Int?): Int {
    val sections = timetable.sections
    if (sections.isEmpty()) return 1
    val matched = requested?.let { wanted -> sections.firstOrNull { it.index == wanted }?.index }
    return matched ?: sections.first().index
}

/* 默认课次止于起始节的下一节,已是末节或缺失时与起始节相同 */
private fun endSectionFor(timetable: Timetable, start: Int): Int {
    val sections = timetable.sections
    val position = sections.indexOfFirst { it.index == start }
    if (position < 0 || position + 1 >= sections.size) return start
    return sections[position + 1].index
}

private const val COURSE_ID_PREFIX = "c"
private const val SESSION_ID_PREFIX = "sn"
private const val SAVE_LABEL = "保存"
private const val ADD_SESSION_LABEL = "添加课次"
private const val EDIT_SESSION_LABEL = "编辑课次"
private const val DELETE_COURSE_LABEL = "删除课程"
private const val CONFIRM_DELETE_LABEL = "确认删除"
