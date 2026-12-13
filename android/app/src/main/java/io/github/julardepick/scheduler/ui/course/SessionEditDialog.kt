package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing

/*
 * 单个课次的编辑对话框,覆盖星期、节次、周次、地点、教师、备注与可选时间覆盖。
 * 校验不通过时只提示,不关闭对话框;确认后把整条课次回传给调用方。
 */
@Composable
fun SessionEditDialog(
    initial: Session,
    /* 新增课次与编辑已有课次共用同一套字段 */
    isNew: Boolean,
    sections: List<SectionSlot>,
    totalWeeks: Int,
    onDismiss: () -> Unit,
    onConfirm: (Session) -> Unit,
) {
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val limit = totalWeeks.coerceAtLeast(1)
    val indexes = sections.map { it.index }.ifEmpty { listOf(1) }

    var weekday by remember(initial.id) { mutableIntStateOf(initial.weekday) }
    var startSection by remember(initial.id) { mutableIntStateOf(initial.startSection) }
    var endSection by remember(initial.id) { mutableIntStateOf(initial.endSection) }
    var weeks by remember(initial.id) { mutableStateOf(initial.weeks) }
    var location by remember(initial.id) { mutableStateOf(initial.location) }
    var teacher by remember(initial.id) { mutableStateOf(initial.teacher) }
    var note by remember(initial.id) { mutableStateOf(initial.note) }
    var overrideEnabled by remember(initial.id) { mutableStateOf(initial.timeOverride != null) }
    var overrideStart by remember(initial.id) {
        mutableStateOf(initial.timeOverride?.let { TimeFormat.clock(it.startMinute) }.orEmpty())
    }
    var overrideEnd by remember(initial.id) {
        mutableStateOf(initial.timeOverride?.let { TimeFormat.clock(it.endMinute) }.orEmpty())
    }

    /* 按当前节次取默认覆盖区间,节次缺失时退化为固定时长 */
    fun defaultRange(): Pair<Int, Int> {
        val start = sections.firstOrNull { it.index == startSection }?.startMinute ?: 0
        val end = sections.firstOrNull { it.index == endSection }?.endMinute
            ?: (start + FALLBACK_DURATION_MINUTES)
        return start to maxOf(end, start + 1)
    }

    fun submit() {
        if (endSection < startSection) {
            message.show("结束节次不能早于起始节次")
            return
        }
        if (weeks.isEmpty()) {
            message.show("请至少选择一个周次")
            return
        }
        val override = if (overrideEnabled) {
            val start = TimeFormat.parseClock(overrideStart)
            val end = TimeFormat.parseClock(overrideEnd)
            if (start == null || end == null) {
                message.show("时间覆盖需按 时:分 填写")
                return
            }
            if (end <= start) {
                message.show("时间覆盖的结束需晚于开始")
                return
            }
            ClockRange(start, end)
        } else {
            null
        }
        onConfirm(
            initial.copy(
                weekday = weekday,
                startSection = startSection,
                endSection = endSection,
                weeks = weeks.normalize(limit),
                location = location.trim(),
                teacher = teacher.trim(),
                note = note.trim(),
                timeOverride = override,
            ),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radii.lg),
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Text(text = if (isNew) "添加课次" else "编辑课次", style = typography.title)
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = MAX_FORM_HEIGHT)
                    .verticalScroll(rememberScrollState()),
            ) {
                FieldLabel(text = "星期")
                WeekdayField(weekday = weekday, onChange = { weekday = it })
                FieldLabel(text = "节次")
                SectionRangeField(
                    startSection = startSection,
                    endSection = endSection,
                    sectionIndexes = indexes,
                    onChange = { start, end ->
                        startSection = start
                        endSection = end
                    },
                )
                FieldLabel(text = "周次")
                WeekSetField(weeks = weeks, totalWeeks = limit, onChange = { weeks = it })
                FieldLabel(text = "地点")
                FormTextField(value = location, onValueChange = { location = it }, label = "上课地点")
                FieldLabel(text = "教师")
                FormTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = "留空则沿用课程教师",
                )
                FieldLabel(text = "备注")
                FormTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "课次备注",
                    singleLine = false,
                    minLines = 2,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "时间覆盖", style = typography.body, color = colors.onSurface)
                        Text(
                            text = "开启后以下列时刻替代节次表时间",
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = overrideEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && overrideStart.isBlank() && overrideEnd.isBlank()) {
                                val range = defaultRange()
                                overrideStart = TimeFormat.clock(range.first)
                                overrideEnd = TimeFormat.clock(range.second)
                            }
                            overrideEnabled = enabled
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = colors.accentToday,
                            checkedBorderColor = colors.accentToday,
                            uncheckedThumbColor = colors.outline,
                            uncheckedTrackColor = colors.surfaceVariant,
                            uncheckedBorderColor = colors.outlineVariant,
                        ),
                    )
                }
                if (overrideEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        FormTextField(
                            value = overrideStart,
                            onValueChange = { overrideStart = sanitizeClockText(it) },
                            label = "开始 时:分",
                            modifier = Modifier.weight(1f),
                        )
                        FormTextField(
                            value = overrideEnd,
                            onValueChange = { overrideEnd = sanitizeClockText(it) },
                            label = "结束 时:分",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }) {
                Text(text = "保存", style = typography.label, color = colors.accentToday)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = typography.label, color = colors.onSurfaceVariant)
            }
        },
    )
}

/* 只保留数字与冒号,长度不超过 时:分 */
private fun sanitizeClockText(raw: String): String =
    raw.filter { it.isDigit() || it == ':' }.take(CLOCK_TEXT_LENGTH)

/* 表单最大高度,内容超出时在对话框内滚动 */
private val MAX_FORM_HEIGHT = 440.dp

/* 节次缺失时覆盖区间的兜底时长 */
private const val FALLBACK_DURATION_MINUTES = 60
private const val CLOCK_TEXT_LENGTH = 5