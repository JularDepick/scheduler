package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/*
 * 单节上下课时间编辑。容器取自绘对话框,时分各用一个文本输入,
 * 校验就地内联显示,输入不合法时保存不可用。
 */
@Composable
fun SectionTimeEditorDialog(
    slot: SectionSlot,
    onDismiss: () -> Unit,
    onConfirm: (startMinute: Int, endMinute: Int) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var startHour by rememberSaveable(slot.index) {
        mutableStateOf((slot.startMinute / MINUTES_PER_HOUR).toString())
    }
    var startMinute by rememberSaveable(slot.index) {
        mutableStateOf(twoDigits(slot.startMinute % MINUTES_PER_HOUR))
    }
    var endHour by rememberSaveable(slot.index) {
        mutableStateOf((slot.endMinute / MINUTES_PER_HOUR).toString())
    }
    var endMinute by rememberSaveable(slot.index) {
        mutableStateOf(twoDigits(slot.endMinute % MINUTES_PER_HOUR))
    }
    var showErrors by rememberSaveable(slot.index) { mutableStateOf(false) }

    val start = minuteOf(startHour, startMinute)
    val end = minuteOf(endHour, endMinute)
    val orderError = if (start != null && end != null && end <= start) ERROR_ORDER else null
    val valid = start != null && end != null && orderError == null

    AppDialog(
        title = "第 " + slot.index + " 节时间",
        onDismissRequest = onDismiss,
        confirmLabel = "保存",
        onConfirm = {
            if (start != null && end != null && end > start) onConfirm(start, end)
        },
        confirmEnabled = valid,
    ) {
        Text(
            text = "当前 " + TimeFormat.clockRange(slot.startMinute, slot.endMinute),
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        ClockRow(
            label = "开始",
            hourText = startHour,
            minuteText = startMinute,
            hourError = if (showErrors) hourErrorOf(startHour) else null,
            minuteError = if (showErrors) minuteErrorOf(startMinute) else null,
            onHourChange = { startHour = sanitize(it) },
            onMinuteChange = { startMinute = sanitize(it) },
            onBlur = { showErrors = true },
        )
        ClockRow(
            label = "结束",
            hourText = endHour,
            minuteText = endMinute,
            hourError = if (showErrors) hourErrorOf(endHour) else null,
            minuteError = if (showErrors) minuteErrorOf(endMinute) else null,
            onHourChange = { endHour = sanitize(it) },
            onMinuteChange = { endMinute = sanitize(it) },
            onBlur = { showErrors = true },
        )
        if (orderError != null) {
            Text(text = orderError, style = typography.caption, color = colors.danger)
        }
    }
}

/* 一组时分输入,标签在左,输入框等分剩余宽度 */
@Composable
private fun ClockRow(
    label: String,
    hourText: String,
    minuteText: String,
    hourError: String?,
    minuteError: String?,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
    onBlur: () -> Unit,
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
            modifier = Modifier.width(LABEL_WIDTH),
        )
        TextInput(
            value = hourText,
            onValueChange = onHourChange,
            label = "时",
            errorText = hourError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            onFocusChange = { focused -> if (!focused) onBlur() },
            modifier = Modifier.weight(1f),
        )
        TextInput(
            value = minuteText,
            onValueChange = onMinuteChange,
            label = "分",
            errorText = minuteError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            onFocusChange = { focused -> if (!focused) onBlur() },
            modifier = Modifier.weight(1f),
        )
    }
}

/* 只保留两位数字,便于直接键入 */
private fun sanitize(raw: String): String = raw.filter { it.isDigit() }.take(2)

/* 时与分的取值校验,越界返回错误文案 */
private fun hourErrorOf(text: String): String? {
    val value = text.toIntOrNull() ?: return ERROR_HOUR
    return if (value in 0..MAX_HOUR) null else ERROR_HOUR
}

private fun minuteErrorOf(text: String): String? {
    val value = text.toIntOrNull() ?: return ERROR_MINUTE
    return if (value in 0..MAX_MINUTE) null else ERROR_MINUTE
}

/* 由时分文本换算当天分钟数,越界返回空 */
private fun minuteOf(hourText: String, minuteText: String): Int? {
    val hour = hourText.toIntOrNull() ?: return null
    val minute = minuteText.toIntOrNull() ?: return null
    if (hour !in 0..MAX_HOUR) return null
    if (minute !in 0..MAX_MINUTE) return null
    return hour * MINUTES_PER_HOUR + minute
}

/* 两位数字,用于分钟初值 */
private fun twoDigits(value: Int): String = if (value < DIGIT_BASE) "0" + value else value.toString()

/* 每小时的分钟数、时分上界与位数基数 */
private const val MINUTES_PER_HOUR = 60
private const val MAX_HOUR = 23
private const val MAX_MINUTE = 59
private const val DIGIT_BASE = 10

/* 校验文案 */
private const val ERROR_HOUR = "时取 0-23"
private const val ERROR_MINUTE = "分取 0-59"
private const val ERROR_ORDER = "结束时间需晚于开始时间"

/* 行首标签宽度 */
private val LABEL_WIDTH = Spacing.xxl