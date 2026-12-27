package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.ChoiceRow
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.DatePickerPanel
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.components.TimePickerPanel
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.LocalDate

/* 时间选择的目标,区分开始与结束 */
private enum class TimeTarget { START, END }

/*
 * 日程编辑底部面板。标题、表单与固定动作条组成整张面板,日期与时间使用自绘选择面板;
 * 关联课程在表单内显示一行摘要,点击后打开选择面板;关闭前拦截未保存草稿。
 */
@Composable
fun EventEditDialog(
    initial: ScheduleEvent?,
    defaultEpochDay: Long,
    onDismiss: () -> Unit,
    onConfirm: (ScheduleEvent) -> Unit,
    courses: List<Course> = emptyList(),
    onDelete: (() -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var epochDay by rememberSaveable { mutableLongStateOf(initial?.epochDay ?: defaultEpochDay) }
    var allDay by rememberSaveable { mutableStateOf(initial?.isAllDay ?: false) }
    var startMinute by rememberSaveable {
        mutableIntStateOf(initial?.startMinute ?: DEFAULT_START_MINUTE)
    }
    var endMinute by rememberSaveable {
        mutableIntStateOf(initial?.endMinute ?: DEFAULT_END_MINUTE)
    }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var courseId by rememberSaveable { mutableStateOf(initial?.courseId) }
    var titleTouched by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var timeTarget by rememberSaveable { mutableStateOf<TimeTarget?>(null) }
    var choosingCourse by rememberSaveable { mutableStateOf(false) }
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }

    val selectedCourse = courses.firstOrNull { it.id == courseId }
    val courseName = selectedCourse?.name
    val titleError = if (titleTouched && title.isBlank()) ERROR_TITLE_BLANK else null
    val timeError = if (!allDay && endMinute <= startMinute) ERROR_TIME_ORDER else null
    val canSave = title.isNotBlank() && timeError == null

    /* 校验并提交,必填项为空时不写入 */
    fun submit() {
        if (title.isBlank()) {
            titleTouched = true
            return
        }
        if (!allDay && endMinute <= startMinute) return
        onConfirm(
            ScheduleEvent(
                id = initial?.id.orEmpty(),
                title = title.trim(),
                epochDay = epochDay,
                startMinute = if (allDay) null else startMinute,
                endMinute = if (allDay) null else endMinute,
                note = note.trim(),
                done = initial?.done ?: false,
                courseId = if (courseName == null) null else courseId,
            ),
        )
    }

    /* 草稿与原值不一致即视为脏,关闭前需要确认 */
    val draftDirty = title != initial?.title.orEmpty() ||
        epochDay != (initial?.epochDay ?: defaultEpochDay) ||
        allDay != (initial?.isAllDay ?: false) ||
        startMinute != (initial?.startMinute ?: DEFAULT_START_MINUTE) ||
        endMinute != (initial?.endMinute ?: DEFAULT_END_MINUTE) ||
        note != initial?.note.orEmpty() ||
        courseId != initial?.courseId

    fun requestDismiss() {
        if (draftDirty) confirmingDiscard = true else onDismiss()
    }

    AppSheet(
        title = if (initial == null) "新增日程" else "编辑日程",
        onDismissRequest = { requestDismiss() },
        actions = {
            AppButton(
                label = "取消",
                onClick = { requestDismiss() },
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
            AppButton(
                label = "保存",
                onClick = { submit() },
                modifier = Modifier.weight(1f),
                enabled = canSave,
                fillWidth = true,
            )
        },
    ) {
        TextInput(
            value = title,
            onValueChange = { title = it },
            label = "标题",
            placeholder = PLACEHOLDER_TITLE,
            errorText = titleError,
            required = true,
            onFocusChange = { focused -> if (!focused) titleTouched = true },
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            FieldRow(
                label = "日期",
                value = TimeFormat.date(LocalDate.ofEpochDay(epochDay)) + " " +
                    TimeFormat.weekDay(LocalDate.ofEpochDay(epochDay)),
                onClick = { showDatePicker = true },
            )
            AppDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Control.touchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "全天",
                    style = typography.body,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                AppSwitch(checked = allDay, onCheckedChange = { allDay = it })
            }
            if (!allDay) {
                AppDivider()
                FieldRow(
                    label = "开始时间",
                    value = TimeFormat.clock(startMinute),
                    onClick = { timeTarget = TimeTarget.START },
                )
                AppDivider()
                FieldRow(
                    label = "结束时间",
                    value = TimeFormat.clock(endMinute),
                    onClick = { timeTarget = TimeTarget.END },
                )
                if (timeError != null) {
                    Text(
                        text = timeError,
                        style = typography.caption,
                        color = colors.danger,
                    )
                }
            }
            AppDivider()
            FieldRow(
                label = "关联课程",
                value = courseSummaryOf(selectedCourse),
                onClick = { choosingCourse = true },
            )
        }
        TextInput(
            value = note,
            onValueChange = { note = it },
            label = "备注",
            singleLine = false,
            maxLines = NOTE_MAX_LINES,
        )
        if (onDelete != null) {
            ConfirmActionButton(
                label = "删除日程",
                confirmLabel = "确认删除",
                onConfirm = onDelete,
                modifier = Modifier.padding(top = Spacing.xs),
                icon = AppIcons.Delete,
            )
        }
    }

    if (showDatePicker) {
        DatePickerPanel(
            epochDay = epochDay,
            onDismiss = { showDatePicker = false },
            onSelect = { day ->
                epochDay = day
                showDatePicker = false
            },
        )
    }

    val target = timeTarget
    if (target != null) {
        val isStart = target == TimeTarget.START
        TimePickerPanel(
            title = if (isStart) "选择开始时间" else "选择结束时间",
            minuteOfDay = if (isStart) startMinute else endMinute,
            onDismiss = { timeTarget = null },
            onSelect = { minute ->
                if (isStart) startMinute = minute else endMinute = minute
                timeTarget = null
            },
        )
    }

    if (choosingCourse) {
        AppSheet(
            title = "选择关联课程",
            onDismissRequest = { choosingCourse = false },
        ) {
            ChoiceRow(
                label = VALUE_NO_COURSE,
                selected = selectedCourse == null,
                onClick = {
                    courseId = null
                    choosingCourse = false
                },
            )
            courses.forEach { course ->
                ChoiceRow(
                    label = courseSummaryOf(course),
                    selected = course.id == courseId,
                    onClick = {
                        courseId = course.id
                        choosingCourse = false
                    },
                )
            }
            if (courses.isEmpty()) {
                Text(
                    text = "当前课表还没有课程",
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    /* 关闭前拦截: 草稿与原值不一致时先确认,与课程页、课次页保持同一套行为 */
    if (confirmingDiscard) {
        AppDialog(
            title = "放弃未保存的内容",
            onDismissRequest = { confirmingDiscard = false },
            confirmLabel = "放弃",
            onConfirm = {
                confirmingDiscard = false
                onDismiss()
            },
            dismissLabel = "继续编辑",
            destructive = true,
        ) {
            Text(
                text = "日程还没有保存,离开后填写的内容不会保留。",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 关联课程摘要,名称与教师同行 */
private fun courseSummaryOf(course: Course?): String {
    if (course == null) return VALUE_NO_COURSE
    val teacher = course.teacher.trim()
    return if (teacher.isEmpty()) course.name else course.name + " · " + teacher
}

/* 表单行,标签在左取值在右,整行可点,命中区 48dp */
@Composable
private fun FieldRow(label: String, value: String, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = typography.body,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 新增日程的默认时段,08:00 至 09:00 */
private const val MINUTES_PER_HOUR = 60
private const val DEFAULT_START_MINUTE = 8 * MINUTES_PER_HOUR
private const val DEFAULT_END_MINUTE = 9 * MINUTES_PER_HOUR

/* 备注行数上限 */
private const val NOTE_MAX_LINES = 3

/* 表单文案 */
private const val PLACEHOLDER_TITLE = "例如 交作业"
private const val VALUE_NO_COURSE = "不关联"
private const val ERROR_TITLE_BLANK = "请填写标题"
private const val ERROR_TIME_ORDER = "结束时间需晚于开始时间"
