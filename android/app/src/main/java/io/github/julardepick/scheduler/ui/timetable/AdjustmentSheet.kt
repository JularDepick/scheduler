package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.ScheduleClock
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.DatePickerPanel
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.components.SelectableCell
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.components.TimePickerPanel
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/* 时间字段标识,用于区分两个时间选择面板 */
private enum class TimeField { Start, End }

/*
 * 调课与停课编辑面板: 以课次和原日期定位一条日期级覆盖记录;
 * 停课只需备注,调课可指定目标日期、目标节次与可选的自定义时间;
 * 同一课次同原日期已有记录时保留原标识覆盖保存,并允许清除恢复原课次。
 */
@Composable
fun AdjustmentSheet(
    repository: SchedulerRepository,
    timetable: Timetable,
    session: Session,
    courseName: String,
    originalEpochDay: Long,
    existing: SessionAdjustment?,
    onDismiss: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val message = LocalAppMessage.current
    val stateKey = existing?.id ?: NEW_RECORD_KEY
    val originalDate = remember(originalEpochDay) { LocalDate.ofEpochDay(originalEpochDay) }
    val originalWeek = remember(originalDate, timetable.startEpochDay) {
        WeekMath.weekOf(originalDate, timetable.startEpochDay)
    }
    val baseRange = remember(timetable, session) {
        ScheduleClock.clockRangeOf(timetable, session)
    }
    val baseStart = baseRange?.startMinute ?: 0
    val baseEnd = (baseRange?.endMinute ?: MINUTE_LIMIT - 1).coerceAtMost(MAX_PICKER_MINUTE)

    var kind by remember(stateKey, session.id, originalEpochDay) {
        mutableStateOf(existing?.kind ?: AdjustmentKind.RESCHEDULE)
    }
    var targetEpochDay by remember(stateKey, session.id, originalEpochDay) {
        mutableLongStateOf(
            existing?.targetEpochDay
                ?: originalEpochDay,
        )
    }
    var startSection by remember(stateKey, session.id, originalEpochDay) {
        mutableIntStateOf(existing?.targetStartSection ?: session.startSection.coerceAtLeast(1))
    }
    var endSection by remember(stateKey, session.id, originalEpochDay) {
        mutableIntStateOf(
            (existing?.targetEndSection ?: session.endSection)
                .coerceAtLeast(existing?.targetStartSection ?: session.startSection.coerceAtLeast(1)),
        )
    }
    var overrideTime by remember(stateKey, session.id, originalEpochDay) {
        mutableStateOf(existing?.targetStartMinute != null)
    }
    var startMinute by remember(stateKey, session.id, originalEpochDay) {
        mutableIntStateOf((existing?.targetStartMinute ?: baseStart).coerceIn(0, MAX_PICKER_MINUTE))
    }
    var endMinute by remember(stateKey, session.id, originalEpochDay) {
        mutableIntStateOf(
            (existing?.targetEndMinute
                ?: existing?.targetStartMinute?.let { it + (baseEnd - baseStart) }
                ?: baseEnd).coerceIn(0, MAX_PICKER_MINUTE),
        )
    }
    var note by remember(stateKey, session.id, originalEpochDay) { mutableStateOf(existing?.note.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var timeField by remember { mutableStateOf<TimeField?>(null) }

    val targetDate = remember(targetEpochDay) { LocalDate.ofEpochDay(targetEpochDay) }
    val targetWeek = remember(targetDate, timetable.startEpochDay) {
        WeekMath.weekOf(targetDate, timetable.startEpochDay)
    }
    val targetInTerm = targetWeek in 1..timetable.totalWeeks
    val timeOrderValid = !overrideTime || endMinute > startMinute
    val canSave = kind == AdjustmentKind.CANCEL || (targetInTerm && timeOrderValid)
    val sessionSummary = buildString {
        append(courseName)
        append(" · ")
        append(adjustWeekdayName(session.weekday))
        append(" ")
        append(adjustSectionsRange(session.startSection, session.endSection))
        append(" · ")
        append(TimeFormat.monthDay(originalDate))
        append("（第 ")
        append(originalWeek)
        append(" 周）")
    }

    AppSheet(
        title = if (existing == null) ADJUST_TITLE else EDIT_TITLE,
        onDismissRequest = onDismiss,
        actions = {
            AppButton(
                label = CANCEL_LABEL,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
            AppButton(
                label = SAVE_LABEL,
                onClick = {
                    val adjustment = SessionAdjustment(
                        id = existing?.id ?: repository.newId(ADJUSTMENT_ID_PREFIX),
                        sessionId = session.id,
                        originalEpochDay = originalEpochDay,
                        kind = kind,
                        targetEpochDay = if (kind == AdjustmentKind.RESCHEDULE) targetEpochDay else null,
                        targetStartSection = if (kind == AdjustmentKind.RESCHEDULE) startSection else null,
                        targetEndSection = if (kind == AdjustmentKind.RESCHEDULE) endSection else null,
                        targetStartMinute = if (kind == AdjustmentKind.RESCHEDULE && overrideTime) startMinute else null,
                        targetEndMinute = if (kind == AdjustmentKind.RESCHEDULE && overrideTime) endMinute else null,
                        note = note.trim(),
                    )
                    repository.upsertAdjustment(adjustment)
                    message.show(if (kind == AdjustmentKind.CANCEL) CANCEL_SAVED else RESCHEDULE_SAVED)
                    onDismiss()
                },
                modifier = Modifier.weight(1f),
                enabled = canSave,
                fillWidth = true,
            )
        },
    ) {
        Text(
            text = sessionSummary,
            style = typography.label,
            color = colors.onSurface,
        )
        Text(
            text = session.weeks.describe() + " · " + TimeFormat.clockRange(baseStart, baseEnd),
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        SegmentedControl(
            options = listOf(
                Segment(value = AdjustmentKind.RESCHEDULE, label = RESCHEDULE_LABEL),
                Segment(value = AdjustmentKind.CANCEL, label = CANCEL_KIND_LABEL),
            ),
            selected = kind,
            onSelect = { kind = it },
        )
        if (kind == AdjustmentKind.CANCEL) {
            Text(
                text = CANCEL_EXPLANATION,
                style = typography.body,
                color = colors.onSurfaceVariant,
            )
        } else {
            PickerField(
                label = "目标日期",
                value = TimeFormat.date(targetDate) + " " + adjustWeekdayName(targetDate.dayOfWeek.value) +
                    " · 第 " + targetWeek + " 周",
                onClick = { showDatePicker = true },
            )
            if (!targetInTerm) {
                Text(
                    text = "目标日期需在学期内（第 1-" + timetable.totalWeeks + " 周）",
                    style = typography.caption,
                    color = colors.danger,
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
            SectionPicker(
                label = "起始节",
                sections = timetable.sections,
                selected = startSection,
                onSelect = { picked ->
                    startSection = picked
                    if (endSection < picked) endSection = picked
                },
            )
            SectionPicker(
                label = "结束节",
                sections = timetable.sections,
                selected = endSection,
                enabledFrom = startSection,
                onSelect = { endSection = it },
            )
            if (timetable.sections.isEmpty()) {
                Text(
                    text = "节次表为空，请先在设置里配置节次时间",
                    style = typography.caption,
                    color = colors.danger,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自定义时间",
                        style = typography.label,
                        color = colors.onSurface,
                    )
                    Text(
                        text = if (overrideTime) "覆盖节次表时间" else "沿用目标节次的时间",
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
                AppSwitch(checked = overrideTime, onCheckedChange = { overrideTime = it })
            }
            if (overrideTime) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    PickerField(
                        label = "开始时间",
                        value = TimeFormat.clock(startMinute),
                        onClick = { timeField = TimeField.Start },
                        modifier = Modifier.weight(1f),
                    )
                    PickerField(
                        label = "结束时间",
                        value = TimeFormat.clock(endMinute),
                        onClick = { timeField = TimeField.End },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!timeOrderValid) {
                    Text(
                        text = "结束时间需晚于开始时间",
                        style = typography.caption,
                        color = colors.danger,
                        modifier = Modifier.padding(start = Spacing.xs),
                    )
                }
            }
        }
        TextInput(
            value = note,
            onValueChange = { note = it },
            label = "备注",
            placeholder = "如调课原因、教室变化",
            singleLine = false,
            maxLines = 3,
        )
        if (existing != null) {
            ConfirmActionButton(
                label = DELETE_RECORD_LABEL,
                confirmLabel = CONFIRM_DELETE_RECORD_LABEL,
                onConfirm = {
                    repository.deleteAdjustment(existing.id)
                    message.show(RECORD_DELETED)
                    onDismiss()
                },
                icon = AppIcons.Delete,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }

    if (showDatePicker) {
        DatePickerPanel(
            epochDay = targetEpochDay,
            onDismiss = { showDatePicker = false },
            onSelect = {
                targetEpochDay = it
                showDatePicker = false
            },
        )
    }
    val picking = timeField
    if (picking != null) {
        TimePickerPanel(
            title = if (picking == TimeField.Start) "选择开始时间" else "选择结束时间",
            minuteOfDay = if (picking == TimeField.Start) startMinute else endMinute,
            onDismiss = { timeField = null },
            onSelect = { picked ->
                if (picking == TimeField.Start) {
                    startMinute = picked.coerceIn(0, MAX_PICKER_MINUTE)
                    if (endMinute <= startMinute) {
                        endMinute = (startMinute + DEFAULT_DURATION).coerceAtMost(MAX_PICKER_MINUTE)
                    }
                } else {
                    endMinute = picked.coerceIn(0, MAX_PICKER_MINUTE)
                }
                timeField = null
            },
        )
    }
}

/* 可点的选择字段,视觉与文本输入框一致,右侧下拉箭头提示可点开 */
@Composable
private fun PickerField(
    label: String,
    value: String,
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
                text = value,
                style = typography.body,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Icon(
                imageVector = AppIcons.ChevronDown,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(Control.iconSize),
            )
        }
    }
}

/* 节次点选网格,按令牌六列铺排,可选仅允许不小于给定下限的节次 */
@Composable
private fun SectionPicker(
    label: String,
    sections: List<SectionSlot>,
    selected: Int,
    onSelect: (Int) -> Unit,
    enabledFrom: Int? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = typography.label,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.xs),
        )
        sections.chunked(SECTION_GRID_COLUMNS).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { slot ->
                    SelectableCell(
                        label = slot.index.toString(),
                        selected = slot.index == selected,
                        enabled = enabledFrom == null || slot.index >= enabledFrom,
                        onClick = { onSelect(slot.index) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(SECTION_GRID_COLUMNS - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun adjustWeekdayName(weekday: Int): String =
    weekdayNames.getOrNull(weekday - 1).orEmpty()

private fun adjustSectionsRange(start: Int, end: Int): String =
    if (start == end) "第 " + start + " 节" else "第 " + start + "-" + end + " 节"

/* 节次网格列数 */
private const val SECTION_GRID_COLUMNS = 6

/* 新建记录的草稿键 */
private const val NEW_RECORD_KEY = "new"

private const val ADJUSTMENT_ID_PREFIX = "ad"
private const val MINUTE_LIMIT = 1440
private const val MAX_PICKER_MINUTE = 1439
private const val DEFAULT_DURATION = 45

private const val ADJUST_TITLE = "调课或停课"
private const val EDIT_TITLE = "修改调课或停课"
private const val RESCHEDULE_LABEL = "调课"
private const val CANCEL_KIND_LABEL = "停课"
private const val CANCEL_LABEL = "取消"
private const val SAVE_LABEL = "保存"
private const val DELETE_RECORD_LABEL = "删除该记录"
private const val CONFIRM_DELETE_RECORD_LABEL = "确认删除"
private const val CANCEL_EXPLANATION = "停课后该课次在原日期不再出现在课表、今日与提醒中。"
private const val CANCEL_SAVED = "已设置停课"
private const val RESCHEDULE_SAVED = "已保存调课"
private const val RECORD_DELETED = "已删除调课与停课记录"
