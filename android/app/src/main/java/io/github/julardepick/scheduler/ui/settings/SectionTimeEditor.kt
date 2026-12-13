package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.julardepick.scheduler.data.model.SectionSlot

/* 编辑单节上下课时间的对话框,校验通过后回调分钟数 */
@Composable
fun SectionTimeEditorDialog(
    slot: SectionSlot,
    onDismiss: () -> Unit,
    onConfirm: (startMinute: Int, endMinute: Int) -> Unit,
) {
    var startHour by remember(slot) { mutableStateOf((slot.startMinute / MINUTES_PER_HOUR).toString()) }
    var startMinute by remember(slot) { mutableStateOf((slot.startMinute % MINUTES_PER_HOUR).toString().padStart(2, '0')) }
    var endHour by remember(slot) { mutableStateOf((slot.endMinute / MINUTES_PER_HOUR).toString()) }
    var endMinute by remember(slot) { mutableStateOf((slot.endMinute % MINUTES_PER_HOUR).toString().padStart(2, '0')) }
    var errorText by remember(slot) { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "编辑第 ${slot.index} 节时间",
                    style = MaterialTheme.typography.titleMedium,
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
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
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
                        Text("确定")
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.width(48.dp),
        )
        OutlinedTextField(
            value = hourText,
            onValueChange = onHourChange,
            label = { Text("时") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(88.dp),
        )
        OutlinedTextField(
            value = minuteText,
            onValueChange = onMinuteChange,
            label = { Text("分") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(88.dp),
        )
    }
}

/* 只保留两位数字,便于直接键入 */
private fun sanitizeClockPart(raw: String): String = raw.filter { it.isDigit() }.take(2)

/* 由时分文本换算当天分钟数,越界返回空 */
private fun parseClock(hourText: String, minuteText: String): Int? {
    val hour = hourText.toIntOrNull() ?: return null
    val minute = minuteText.toIntOrNull() ?: return null
    if (hour !in 0..23) return null
    if (minute !in 0..59) return null
    return hour * MINUTES_PER_HOUR + minute
}

/* 每小时的分钟数 */
private const val MINUTES_PER_HOUR = 60
