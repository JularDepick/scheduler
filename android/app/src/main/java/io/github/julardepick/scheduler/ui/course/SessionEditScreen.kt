package io.github.julardepick.scheduler.ui.course

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/*
 * 单个课次的编辑页: 顶部栏带返回与保存,底部动作条固定,键盘弹出时仍可见。
 * 星期、节次与周次改用 48dp 命中的自适应点选网格,360dp 宽内不出现横向溢出。
 */
@Composable
fun SessionEditScreen(
    initial: Session,
    /* 新增课次与编辑已有课次共用同一套字段 */
    isNew: Boolean,
    sections: List<SectionSlot>,
    totalWeeks: Int,
    onDismiss: () -> Unit,
    onConfirm: (Session) -> Unit,
    /* 已有课次可从本页删除,新增课次时为空 */
    onDelete: (() -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val limit = totalWeeks.coerceAtLeast(1)
    val indexes = sections.map { it.index }.ifEmpty { listOf(1) }

    var weekday by rememberSaveable(initial.id) { mutableIntStateOf(initial.weekday) }
    var startSection by rememberSaveable(initial.id) { mutableIntStateOf(initial.startSection) }
    var endSection by rememberSaveable(initial.id) { mutableIntStateOf(initial.endSection) }
    var weeks by rememberSaveable(initial.id, stateSaver = FormDraft.weekSetSaver) {
        mutableStateOf(initial.weeks)
    }
    var location by rememberSaveable(initial.id) { mutableStateOf(initial.location) }
    var teacher by rememberSaveable(initial.id) { mutableStateOf(initial.teacher) }
    var note by rememberSaveable(initial.id) { mutableStateOf(initial.note) }
    var overrideEnabled by rememberSaveable(initial.id) {
        mutableStateOf(initial.timeOverride != null)
    }
    var overrideStart by rememberSaveable(initial.id) {
        mutableStateOf(initial.timeOverride?.let { TimeFormat.clock(it.startMinute) }.orEmpty())
    }
    var overrideEnd by rememberSaveable(initial.id) {
        mutableStateOf(initial.timeOverride?.let { TimeFormat.clock(it.endMinute) }.orEmpty())
    }

    val sectionError = if (endSection < startSection) "结束节次不能早于起始节次" else null
    val weeksError = if (weeks.isEmpty()) "至少选择一个周次" else null
    val overrideRange = if (overrideEnabled) {
        val start = TimeFormat.parseClock(overrideStart)
        val end = TimeFormat.parseClock(overrideEnd)
        if (start != null && end != null && end > start) ClockRange(start, end) else null
    } else {
        null
    }
    val overrideError = when {
        !overrideEnabled -> null
        overrideRange != null -> null
        TimeFormat.parseClock(overrideStart) == null || TimeFormat.parseClock(overrideEnd) == null ->
            "按 时:分 填写"

        else -> "结束需晚于开始"
    }
    val valid = sectionError == null && weeksError == null && overrideError == null

    /* 按当前节次取默认覆盖区间,节次缺失时退化为固定时长 */
    fun defaultRange(): ClockRange {
        val start = sections.firstOrNull { it.index == startSection }?.startMinute ?: 0
        val end = sections.firstOrNull { it.index == endSection }?.endMinute
            ?: (start + FALLBACK_DURATION_MINUTES)
        return ClockRange(start, maxOf(end, start + 1))
    }

    /* 由当前字段拼出课次,保存与未保存判定共用同一份结果 */
    fun buildSession(): Session = initial.copy(
        weekday = weekday,
        startSection = startSection,
        endSection = endSection,
        weeks = weeks.normalize(limit),
        location = location.trim(),
        teacher = teacher.trim(),
        note = note.trim(),
        timeOverride = overrideRange,
    )

    /* 开关打开后即使时间覆盖尚不合法,也要把草稿视为已修改 */
    val dirty = buildSession() != initial || overrideEnabled != (initial.timeOverride != null)
    var discardRequested by remember { mutableStateOf(false) }

    fun submit() {
        if (!valid) return
        onConfirm(buildSession())
    }

    fun attemptLeave() {
        if (dirty) discardRequested = true else onDismiss()
    }

    BackHandler(enabled = dirty) { discardRequested = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .imePadding(),
    ) {
        AppTopBar(
            title = if (isNew) "添加课次" else "编辑课次",
            onBack = { attemptLeave() },
            actions = {
                AppTextButton(
                    label = SAVE_LABEL,
                    onClick = { submit() },
                    tone = AppTextTone.Accent,
                    enabled = valid,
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
                InlineError(text = sectionError)
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            AppPanel(padding = Spacing.lg) {
                FieldLabel(text = "周次")
                WeekSetField(weeks = weeks, totalWeeks = limit, onChange = { weeks = it })
                InlineError(text = weeksError)
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            AppPanel(padding = Spacing.lg) {
                FormTextField(value = location, onValueChange = { location = it }, label = "上课地点")
                FormTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = "教师(留空沿用课程)",
                )
                FormTextField(value = note, onValueChange = { note = it }, label = "课次备注")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "时间覆盖",
                            style = LocalAppTypography.current.body,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "替代节次表时间",
                            style = LocalAppTypography.current.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = overrideEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && overrideStart.isBlank() && overrideEnd.isBlank()) {
                                val range = defaultRange()
                                overrideStart = TimeFormat.clock(range.startMinute)
                                overrideEnd = TimeFormat.clock(range.endMinute)
                            }
                            overrideEnabled = enabled
                        },
                    )
                }
                if (overrideEnabled) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        FormTextField(
                            value = overrideStart,
                            onValueChange = { overrideStart = sanitizeClockText(it) },
                            label = "开始 时:分",
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        FormTextField(
                            value = overrideEnd,
                            onValueChange = { overrideEnd = sanitizeClockText(it) },
                            label = "结束 时:分",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    InlineError(text = overrideError)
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
            if (onDelete != null) {
                ConfirmActionButton(
                    label = DELETE_LABEL,
                    confirmLabel = CONFIRM_DELETE_LABEL,
                    onConfirm = onDelete,
                    icon = Icons.Default.Delete,
                )
                Spacer(modifier = Modifier.width(Control.destructiveGap))
            }
            AppButton(
                label = SAVE_LABEL,
                onClick = { submit() },
                enabled = valid,
                fillWidth = true,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (discardRequested) {
        AppDialog(
            title = DISCARD_TITLE,
            onDismissRequest = { discardRequested = false },
            confirmLabel = DISCARD_CONFIRM,
            onConfirm = {
                discardRequested = false
                onDismiss()
            },
            dismissLabel = DISCARD_KEEP,
            destructive = true,
        ) {
            Text(
                text = DISCARD_DETAIL,
                style = LocalAppTypography.current.caption,
                color = LocalSemanticColors.current.onSurfaceVariant,
            )
        }
    }
}

/* 字段级错误,取危险色并紧贴所属字段 */
@Composable
private fun InlineError(text: String?) {
    if (text == null) return
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = LocalSemanticColors.current.danger,
        modifier = Modifier.padding(top = Spacing.xs),
    )
}

/* 只保留数字与冒号,长度不超过 时:分 */
private fun sanitizeClockText(raw: String): String =
    raw.filter { it.isDigit() || it == ':' }.take(CLOCK_TEXT_LENGTH)

/* 节次缺失时覆盖区间的兜底时长 */
private const val FALLBACK_DURATION_MINUTES = 60

private const val CLOCK_TEXT_LENGTH = 5

private const val SAVE_LABEL = "保存"
private const val DISCARD_TITLE = "放弃课次修改?"
private const val DISCARD_CONFIRM = "放弃"
private const val DISCARD_KEEP = "继续编辑"
private const val DISCARD_DETAIL = "已填写的内容不会保留"
private const val DELETE_LABEL = "删除课次"
private const val CONFIRM_DELETE_LABEL = "确认删除"
