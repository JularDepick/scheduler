package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.LocalDate

/* 课表管理页: 切换当前课表、重命名、复制与删除 */
@Composable
fun TimetableManageScreen(
    repository: SchedulerRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val readOnly by repository.readOnly.collectAsState()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var menuId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    val courseCounts = remember(data.courses) { data.courses.groupingBy { it.timetableId }.eachCount() }
    val sessionCounts = remember(data.courses, data.sessions) {
        val owner = data.courses.associate { it.id to it.timetableId }
        data.sessions.groupingBy { owner[it.courseId] ?: "" }.eachCount()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(
            title = "课表管理",
            onBack = onBack,
            actions = {
                AppIconButton(
                    icon = AppIcons.Add,
                    contentDescription = "新建课表",
                    enabled = !readOnly,
                    tint = colors.accentToday,
                    onClick = {
                        newName = ""
                        creating = true
                    },
                )
            },
        )
        if (data.timetables.isEmpty()) {
            SettingsHint(text = "还没有课表")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = Spacing.xxl),
            ) {
                items(data.timetables, key = { it.id }) { timetable ->
                    val active = timetable.id == data.activeTimetableId
                    val week = WeekMath.weekOf(LocalDate.now(), timetable.startEpochDay)
                    val status = when {
                        week < 1 -> "未开始"
                        week > timetable.totalWeeks -> "已结束"
                else -> "第 " + week + " 周"
                    }
                    val summary = buildString {
                        if (active) append("当前 · ")
                        append(status)
                        append(" · ")
                        append(courseCounts[timetable.id] ?: 0)
                        append(" 门课程 · ")
                        append(sessionCounts[timetable.id] ?: 0)
                        append(" 个课次")
                    }
                    AppListRow(
                        title = timetable.name,
                        subtitle = summary,
                        leading = {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(40.dp)
                                    .background(
                                        if (active) colors.accentToday else colors.outlineVariant,
                                        RoundedCornerShape(Radii.control),
                                    ),
                            )
                        },
                        trailing = {
                            AppIconButton(
                                icon = AppIcons.MoreVert,
                                contentDescription = "课表操作",
                                onClick = { menuId = timetable.id },
                            )
                        },
                        onClick = { if (!active) repository.setActiveTimetable(timetable.id) },
                        onClickLabel = if (active) null else "切换为当前课表",
                        mergeSemantics = false,
                    )
                    AppDivider()
                }
            }
        }
    }

    val menuTimetable = menuId?.let { id -> data.timetables.firstOrNull { it.id == id } }
    if (menuTimetable != null) {
        val active = menuTimetable.id == data.activeTimetableId
        AppDialog(
            title = menuTimetable.name,
            onDismissRequest = { menuId = null },
            dismissLabel = "关闭",
        ) {
            Text(
                text = "学期开始 " + TimeFormat.date(LocalDate.ofEpochDay(menuTimetable.startEpochDay)) +
                    " · 共 " + menuTimetable.totalWeeks + " 周",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            if (!active) {
                AppListRow(
                    title = "设为当前课表",
                    onClick = {
                        repository.setActiveTimetable(menuTimetable.id)
                        menuId = null
                    },
                )
            }
            AppListRow(
                title = "重命名",
                enabled = !readOnly,
                onClick = {
                    menuId = null
                    newName = menuTimetable.name
                    renamingId = menuTimetable.id
                },
            )
            AppListRow(
                title = "复制这张课表",
                subtitle = "连同课程、课次与调课记录",
                enabled = !readOnly,
                onClick = {
                    menuId = null
                    val id = repository.addTimetable(duplicateOf = menuTimetable.id)
                    if (id != null) {
                        message.show("已复制并切换到「" + menuTimetable.name + COPY_SUFFIX + "」")
                    }
                },
            )
            if (data.timetables.size > 1) {
                AppListRow(
                    title = "删除课表",
                    enabled = !readOnly,
                    onClick = {
                        menuId = null
                        deletingId = menuTimetable.id
                    },
                    trailing = {
                        Text(
                            text = "删除",
                            style = typography.label,
                            color = colors.danger,
                        )
                    },
                )
            }
        }
    }

    if (creating) {
        var error by remember { mutableStateOf<String?>(null) }
        AppDialog(
            title = "新建课表",
            onDismissRequest = { creating = false },
            confirmLabel = "创建",
            onConfirm = {
                val id = repository.addTimetable(name = newName.trim())
                if (id == null) {
                    error = "当前为只读状态,无法新建"
                } else {
                    creating = false
                    message.show("已新建并切换到新课程表")
                }
            },
            confirmEnabled = newName.isNotBlank(),
        ) {
            TextInput(
                value = newName,
                onValueChange = {
                    newName = it
                    error = null
                },
                label = "课表名",
                placeholder = "例如 2026 春季学期",
                errorText = error,
                required = true,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { }),
            )
        }
    }

    val renaming = renamingId?.let { id -> data.timetables.firstOrNull { it.id == id } }
    if (renaming != null) {
        var draft by remember(renaming.id) { mutableStateOf(renaming.name) }
        val trimmed = draft.trim()
        AppDialog(
            title = "重命名课表",
            onDismissRequest = { renamingId = null },
            confirmLabel = "保存",
            onConfirm = {
                repository.updateTimetableById(renaming.id) { it.copy(name = trimmed) }
                renamingId = null
            },
            confirmEnabled = trimmed.isNotEmpty() && trimmed != renaming.name,
        ) {
            TextInput(
                value = draft,
                onValueChange = { draft = it },
                label = "课表名",
                required = true,
                singleLine = true,
            )
        }
    }

    val deleting = deletingId?.let { id -> data.timetables.firstOrNull { it.id == id } }
    if (deleting != null) {
        val courses = data.courses.count { it.timetableId == deleting.id }
        AppDialog(
            title = "删除课表",
            onDismissRequest = { deletingId = null },
            confirmLabel = "删除",
            onConfirm = {
                deletingId = null
                val deletion = repository.deleteTimetableWithUndo(deleting.id)
                if (deletion == null) {
                    message.show("课表已不存在")
                } else {
                    message.showUndo(
                        text = "已删除课表「" + deletion.timetable.name + "」与 " + deletion.courses.size + " 门课程",
                        onUndo = { repository.restoreTimetable(deletion) },
                    )
                }
            },
            destructive = true,
        ) {
            Text(
                text = "将删除「" + deleting.name + "」及其 " + courses +
                    " 门课程、全部课次与调课记录,相关日程会解除课程关联。",
                style = typography.caption,
                color = colors.onSurface,
            )
        }
    }
}

private const val COPY_SUFFIX = "(副本)"
