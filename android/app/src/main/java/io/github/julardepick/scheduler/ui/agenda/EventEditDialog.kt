package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/* 新增或编辑单条日程的表单对话框,课程选择取当前课表的课程列表 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val message = LocalAppMessage.current
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var epochDay by remember { mutableLongStateOf(initial?.epochDay ?: defaultEpochDay) }
    var allDay by remember { mutableStateOf(initial?.isAllDay ?: false) }
    var startMinute by remember { mutableIntStateOf(initial?.startMinute ?: DEFAULT_START_MINUTE) }
    var endMinute by remember { mutableIntStateOf(initial?.endMinute ?: DEFAULT_END_MINUTE) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var courseId by remember { mutableStateOf(initial?.courseId) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    /* 校验并提交表单 */
    fun submit() {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            message.show("请填写日程标题")
            return
        }
        if (!allDay && endMinute <= startMinute) {
            message.show("结束时间需晚于开始时间")
            return
        }
        onConfirm(
            ScheduleEvent(
                id = initial?.id.orEmpty(),
                title = trimmed,
                epochDay = epochDay,
                startMinute = if (allDay) null else startMinute,
                endMinute = if (allDay) null else endMinute,
                note = note.trim(),
                done = initial?.done ?: false,
                courseId = courseId,
            ),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radii.lg),
        containerColor = colors.surface,
        title = {
            Text(
                text = if (initial == null) "新增日程" else "编辑日程",
                style = typography.heading,
                color = colors.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = MAX_FORM_HEIGHT)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(text = "标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DateSelector(
                    epochDay = epochDay,
                    onPrevious = { epochDay -= 1 },
                    onNext = { epochDay += 1 },
                    onPick = { showDatePicker = true },
                )
                TimeSection(
                    allDay = allDay,
                    startMinute = startMinute,
                    endMinute = endMinute,
                    onAllDayChange = { allDay = it },
                    onPickStart = { showStartPicker = true },
                    onPickEnd = { showEndPicker = true },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(text = "备注") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                CourseSelector(
                    courses = courses,
                    selectedId = courseId,
                    onSelect = { courseId = it },
                )
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    ConfirmActionButton(
                        label = "删除",
                        confirmLabel = "确认删除",
                        onConfirm = onDelete,
                    )
                }
                TextButton(onClick = { submit() }) {
                    Text(text = "保存", style = typography.label)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = typography.label)
            }
        },
    )

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = epochDay * MILLIS_PER_DAY)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = dateState.selectedDateMillis
                        if (millis != null) epochDay = Math.floorDiv(millis, MILLIS_PER_DAY)
                        showDatePicker = false
                    },
                ) {
                    Text(text = "确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(text = "取消")
                }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showStartPicker) {
        val pickerState = rememberTimePickerState(
            initialHour = startMinute / MINUTES_PER_HOUR,
            initialMinute = startMinute % MINUTES_PER_HOUR,
            is24Hour = true,
        )
        AgendaTimePickerDialog(
            title = "选择开始时间",
            onDismiss = { showStartPicker = false },
            onConfirm = {
                startMinute = pickerState.hour * MINUTES_PER_HOUR + pickerState.minute
                showStartPicker = false
            },
        ) {
            TimePicker(state = pickerState)
        }
    }

    if (showEndPicker) {
        val pickerState = rememberTimePickerState(
            initialHour = endMinute / MINUTES_PER_HOUR,
            initialMinute = endMinute % MINUTES_PER_HOUR,
            is24Hour = true,
        )
        AgendaTimePickerDialog(
            title = "选择结束时间",
            onDismiss = { showEndPicker = false },
            onConfirm = {
                endMinute = pickerState.hour * MINUTES_PER_HOUR + pickerState.minute
                showEndPicker = false
            },
        ) {
            TimePicker(state = pickerState)
        }
    }
}

/* 承载时间选择器的对话框 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgendaTimePickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radii.lg),
        containerColor = colors.surface,
        title = { Text(text = title, style = typography.heading, color = colors.onSurface) },
        text = {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = "确定", style = typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = typography.label)
            }
        },
    )
}

/* 日期选择行,日期与星期在上,微调与日历入口在下 */
@Composable
private fun DateSelector(
    epochDay: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val date = LocalDate.ofEpochDay(epochDay)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(StrokeWidth.hairline, colors.outlineVariant, RoundedCornerShape(Radii.panel))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "日期",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = TimeFormat.date(date) + " " + TimeFormat.weekDay(date),
                style = typography.body,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPick) {
                Text(text = "选择日期", style = typography.label, color = colors.accentToday)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "前一天",
                    tint = colors.onSurfaceVariant,
                )
                Text(text = "前一天", style = typography.label, color = colors.onSurfaceVariant)
            }
            TextButton(onClick = onNext) {
                Text(text = "后一天", style = typography.label, color = colors.onSurfaceVariant)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "后一天",
                    tint = colors.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/* 全天开关与起止时间同属一个面板,关闭全天后时间行隐藏 */
@Composable
private fun TimeSection(
    allDay: Boolean,
    startMinute: Int,
    endMinute: Int,
    onAllDayChange: (Boolean) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(StrokeWidth.hairline, colors.outlineVariant, RoundedCornerShape(Radii.panel)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "全天",
                style = typography.body,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = allDay, onCheckedChange = onAllDayChange)
        }
        if (!allDay) {
            HorizontalDivider(color = colors.outlineVariant)
            TimeField(label = "开始时间", minuteOfDay = startMinute, onClick = onPickStart)
            HorizontalDivider(color = colors.outlineVariant)
            TimeField(label = "结束时间", minuteOfDay = endMinute, onClick = onPickEnd)
        }
    }
}

/* 时间行,点击后弹出时间选择器 */
@Composable
private fun TimeField(label: String, minuteOfDay: Int, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = TimeFormat.clock(minuteOfDay),
            style = typography.body,
            color = colors.onSurface,
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(text = "修改", style = typography.caption, color = colors.accentToday)
    }
}

/* 关联课程选择,可留空;候选为当前课表的课程 */
@Composable
private fun CourseSelector(
    courses: List<Course>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = "关联课程",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(StrokeWidth.hairline, colors.outlineVariant, RoundedCornerShape(Radii.panel))
                .padding(Spacing.xs),
        ) {
            CourseOption(
                label = "不关联",
                selected = selectedId == null,
                onClick = { onSelect(null) },
            )
            courses.forEach { course ->
                CourseOption(
                    label = course.name,
                    selected = selectedId == course.id,
                    onClick = { onSelect(course.id) },
                )
            }
        }
        if (courses.isEmpty()) {
            Text(
                text = "暂无课程可关联",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 单个课程选项,选中项以今天浅底标出 */
@Composable
private fun CourseOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (selected) colors.todayTint else colors.surface,
                shape = RoundedCornerShape(Radii.xs),
            )
            .clickable(onClick = onClick)
            .padding(end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = typography.body,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 表单最大高度按间距刻度累加,内容超出时在对话框内滚动 */
private val MAX_FORM_HEIGHT = Spacing.xxl * 14

/* 一天的毫秒数,用于日期选择器与天数互转 */
private const val MILLIS_PER_DAY = 86_400_000L

/* 一小时的分钟数 */
private const val MINUTES_PER_HOUR = 60

/* 新增日程的默认时段,08:00 至 09:00 */
private const val DEFAULT_START_MINUTE = 8 * MINUTES_PER_HOUR
private const val DEFAULT_END_MINUTE = 9 * MINUTES_PER_HOUR
