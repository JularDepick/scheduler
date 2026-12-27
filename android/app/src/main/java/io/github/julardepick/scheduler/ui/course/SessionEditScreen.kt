package io.github.julardepick.scheduler.ui.course

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.DatePickerPanel
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/* 日期选择目标 */
private enum class RangeDateTarget { Start, End }

/*
 * 单个课次的编辑页: 顶部栏带返回与复制,底部动作条固定删除与保存,键盘弹出时仍可见。
 * 星期、节次与周次使用 48dp 命中的自适应点选网格,并支持按起止日期换算周次。
 */
@Composable
fun SessionEditScreen(
    initial: Session,
    /* 新增课次与编辑已有课次共用同一套字段 */
    isNew: Boolean,
    sections: List<SectionSlot>,
    totalWeeks: Int,
    startEpochDay: Long,
    onDismiss: () -> Unit,
    onConfirm: (Session) -> Unit,
    /* 已有课次可从本页删除,新增课次时为空 */
    onDelete: (() -> Unit)? = null,
    /* 已有课次可复制成新草稿,新增课次时为空 */
    onDuplicate: ((Session) -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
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
    var showDateConvert by rememberSaveable(initial.id) { mutableStateOf(false) }
    var convertStartDay by rememberSaveable(initial.id) { mutableStateOf<Long?>(null) }
    var convertEndDay by rememberSaveable(initial.id) { mutableStateOf<Long?>(null) }
    var dateTarget by remember { mutableStateOf<RangeDateTarget?>(null) }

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

    val convertStartWeek = convertStartDay?.let {
        WeekMath.weekOf(LocalDate.ofEpochDay(it), startEpochDay)
    }
    val convertEndWeek = convertEndDay?.let {
        WeekMath.weekOf(LocalDate.ofEpochDay(it), startEpochDay)
    }
    val convertError = when {
        convertStartDay == null || convertEndDay == null -> null
        convertStartWeek == null || convertEndWeek == null -> null
        convertStartDay!! > convertEndDay!! -> "结束日期不能早于开始日期"
        convertStartWeek !in 1..limit || convertEndWeek !in 1..limit ->
            "日期需在学期第 1-" + limit + " 周内"

        else -> null
    }
    val convertReady = convertStartDay != null && convertEndDay != null && convertError == null
    val convertPreview = if (convertReady && convertStartWeek != null && convertEndWeek != null) {
        if (convertStartWeek == convertEndWeek) {
            "对应第 " + convertStartWeek + " 周"
        } else {
            "对应第 " + convertStartWeek + "-" + convertEndWeek + " 周"
        }
    } else {
        null
    }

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

    /* 打开日期换算并按当前周次区间填入默认起止日期 */
    fun openDateConvert() {
        if (convertStartDay == null || convertEndDay == null) {
            val startWeek = weeks.start.coerceIn(1, limit)
            val endWeek = weeks.end.coerceIn(startWeek, limit)
            convertStartDay = WeekMath.dateOf(startWeek, WEEK_START_DAY, startEpochDay).toEpochDay()
            convertEndDay = WeekMath.dateOf(endWeek, WEEK_END_DAY, startEpochDay).toEpochDay()
        }
        showDateConvert = true
    }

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
                if (!isNew && onDuplicate != null) {
                    AppTextButton(
                        label = COPY_LABEL,
                        onClick = { if (valid) onDuplicate(buildSession()) },
                        tone = AppTextTone.Accent,
                        enabled = valid,
                    )
                }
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "按起止日期换算",
                            style = typography.body,
                            color = colors.onSurface,
                        )
                        Text(
                            text = if (showDateConvert) "选择日期后应用到周次" else "从开学日期换算周数范围",
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    AppTextButton(
                        label = if (showDateConvert) COLLAPSE_LABEL else CONVERT_LABEL,
                        onClick = {
                            if (showDateConvert) {
                                showDateConvert = false
                            } else {
                                openDateConvert()
                            }
                        },
                        tone = AppTextTone.Accent,
                    )
                }
                if (showDateConvert) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        DateField(
                            label = "开始日期",
                            epochDay = convertStartDay,
                            onClick = { dateTarget = RangeDateTarget.Start },
                            modifier = Modifier.weight(1f),
                        )
                        DateField(
                            label = "结束日期",
                            epochDay = convertEndDay,
                            onClick = { dateTarget = RangeDateTarget.End },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (convertError != null) {
                        InlineError(text = convertError)
                    } else if (convertPreview != null) {
                        Text(
                            text = convertPreview,
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.xs),
                        )
                    }
                    AppButton(
                        label = APPLY_WEEKS_LABEL,
                        onClick = {
                            if (convertStartWeek != null && convertEndWeek != null) {
                                weeks = WeekSet.of((convertStartWeek..convertEndWeek).toList(), limit)
                            }
                        },
                        modifier = Modifier.padding(top = Spacing.sm),
                        tone = AppButtonTone.Secondary,
                        enabled = convertReady,
                        fillWidth = true,
                    )
                }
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
                            style = typography.body,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "替代节次表时间",
                            style = typography.caption,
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
                    icon = AppIcons.Delete,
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
        if (onDelete != null) {
            Text(
                text = DELETE_HINT,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = Spacing.pageHorizontal,
                    end = Spacing.pageHorizontal,
                    bottom = Spacing.sm,
                ),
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
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }

    val picking = dateTarget
    if (picking != null) {
        val initialDay = when (picking) {
            RangeDateTarget.Start -> convertStartDay
            RangeDateTarget.End -> convertEndDay
        } ?: LocalDate.now().toEpochDay()
        DatePickerPanel(
            epochDay = initialDay,
            onDismiss = { dateTarget = null },
            onSelect = { picked ->
                when (picking) {
                    RangeDateTarget.Start -> convertStartDay = picked
                    RangeDateTarget.End -> convertEndDay = picked
                }
                dateTarget = null
            },
        )
    }
}

/* 日期选择字段,外观与文本输入框一致,点击弹出日期面板 */
@Composable
private fun DateField(
    label: String,
    epochDay: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    Column(modifier = modifier) {
        Text(
            text = label,
            style = typography.label,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.sm),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Control.fieldHeight)
                .background(colors.panel, shape)
                .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "选择" + label,
                    onClick = onClick,
                )
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = epochDay?.let { TimeFormat.date(LocalDate.ofEpochDay(it)) } ?: "选择日期",
                style = typography.body,
                color = if (epochDay != null) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Icon(
                imageVector = AppIcons.Calendar,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(Control.iconSize),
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

/* 一周起止的星期序号,周一与周日 */
private const val WEEK_START_DAY = 1
private const val WEEK_END_DAY = 7

private const val SAVE_LABEL = "保存"
private const val COPY_LABEL = "复制"
private const val CONVERT_LABEL = "按日期换算"
private const val COLLAPSE_LABEL = "收起"
private const val APPLY_WEEKS_LABEL = "应用周次"
private const val DISCARD_TITLE = "放弃课次修改?"
private const val DISCARD_CONFIRM = "放弃"
private const val DISCARD_KEEP = "继续编辑"
private const val DISCARD_DETAIL = "已填写的内容不会保留"
private const val DELETE_LABEL = "删除课次"
private const val CONFIRM_DELETE_LABEL = "确认删除"
private const val DELETE_HINT = "删除与修改在保存课程后生效"
