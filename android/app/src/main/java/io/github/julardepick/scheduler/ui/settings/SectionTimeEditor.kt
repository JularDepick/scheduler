package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/* 编辑课表某一节上下课时间的对话框,校验通过后回调当天分钟数 */
@Composable
fun SectionTimeEditorDialog(
    slot: SectionSlot,
    onDismiss: () -> Unit,
    onConfirm: (startMinute: Int, endMinute: Int) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var startHour by remember(slot) { mutableStateOf((slot.startMinute / MINUTES_PER_HOUR).toString()) }
    var startMinute by remember(slot) { mutableStateOf((slot.startMinute % MINUTES_PER_HOUR).toString().padStart(2, '0')) }
    var endHour by remember(slot) { mutableStateOf((slot.endMinute / MINUTES_PER_HOUR).toString()) }
    var endMinute by remember(slot) { mutableStateOf((slot.endMinute % MINUTES_PER_HOUR).toString().padStart(2, '0')) }
    var errorText by remember(slot) { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(Radii.lg),
            color = colors.surface,
            border = BorderStroke(StrokeWidth.hairline, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    text = "编辑第 " + slot.index + " 节时间",
                    style = typography.heading,
                    color = colors.onSurface,
                )
                Text(
                    text = "当前 " + TimeFormat.clockRange(slot.startMinute, slot.endMinute),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
                ClockInputRow(
                    label = "开始",
                    hourText = startHour,
                    minuteText = startMinute,
                    onHourChange = { startHour = sanitizeClockPart(it) },
                    onMinuteChange = { startMinute = sanitizeClockPart(it) },
                )
                ClockInputRow(
                    label = "结束",
                    hourText = endHour,
                    minuteText = endMinute,
                    onHourChange = { endHour = sanitizeClockPart(it) },
                    onMinuteChange = { endMinute = sanitizeClockPart(it) },
                )
                Text(
                    text = if (errorText.isEmpty()) "时取 0-23,分取 0-59" else errorText,
                    style = typography.caption,
                    color = if (errorText.isEmpty()) colors.onSurfaceVariant else colors.danger,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "取消", style = typography.label)
                    }
                    TextButton(
                        onClick = {
                            val start = parseClock(startHour, startMinute)
                            val end = parseClock(endHour, endMinute)
                            when {
                                start == null || end == null -> errorText = "时间不合法,请检查时与分"
                                end <= start -> errorText = "结束时间需晚于开始时间"
                                else -> {
                                    errorText = ""
                                    onConfirm(start, end)
                                }
                            }
                        },
                    ) {
                        Text(text = "确定", style = typography.label)
                    }
                }
            }
        }
    }
}

/* 单个时间的时分输入行 */
@Composable
private fun ClockInputRow(
    label: String,
    hourText: String,
    minuteText: String,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = label,
            style = typography.caption,
            color = colors.onSurfaceVariant,
            modifier = Modifier.width(INPUT_LABEL_WIDTH),
        )
        OutlinedTextField(
            value = hourText,
            onValueChange = onHourChange,
            label = { Text(text = "时") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(INPUT_FIELD_WIDTH),
        )
        OutlinedTextField(
            value = minuteText,
            onValueChange = onMinuteChange,
            label = { Text(text = "分") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(INPUT_FIELD_WIDTH),
        )
    }
}

/* 只保留两位数字,便于直接键入 */
private fun sanitizeClockPart(raw: String): String = raw.filter { it.isDigit() }.take(2)

/* 由时分文本换算当天分钟数,越界返回空 */
private fun parseClock(hourText: String, minuteText: String): Int? {
    val hour = hourText.toIntOrNull() ?: return null
    val minute = minuteText.toIntOrNull() ?: return null
    if (hour !in 0..MAX_HOUR) return null
    if (minute !in 0..MAX_MINUTE) return null
    return hour * MINUTES_PER_HOUR + minute
}

/* 每小时的分钟数 */
private const val MINUTES_PER_HOUR = 60

/* 时分输入的上界 */
private const val MAX_HOUR = 23
private const val MAX_MINUTE = 59

/* 输入行标签与输入框宽度,由间距刻度累加 */
private val INPUT_LABEL_WIDTH = Spacing.xxl + Spacing.lg
private val INPUT_FIELD_WIDTH = Spacing.xxl * 2 + Spacing.xl
