package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.DatePickerPanel
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.components.TimePickerPanel
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.LocalDate

/* 学期与节次时间页: 开学日期、总周数、逐节时间与整表批量生成 */
@Composable
fun TermSectionsScreen(
    repository: SchedulerRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val readOnly by repository.readOnly.collectAsState()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    var pickingStartDate by rememberSaveable { mutableStateOf(false) }
    var editingSection by rememberSaveable { mutableStateOf<Int?>(null) }
    var deletingSection by rememberSaveable { mutableStateOf(false) }
    var generating by rememberSaveable { mutableStateOf(false) }
    var copying by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(title = "学期与节次时间", onBack = onBack)
        if (timetable == null) {
            SettingsHint(text = "暂无课表")
            return@Column
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl),
        ) {
            SettingsGroup(label = "学期") {
                AppListRow(
                    title = "开学第一周周一",
                    subtitle = TimeFormat.date(LocalDate.ofEpochDay(timetable.startEpochDay)),
                    onClick = { pickingStartDate = true },
                    onClickLabel = "选择开学日期",
                )
                AppDivider()
                StepRow(
                    title = "总周数",
                    value = timetable.totalWeeks,
                    range = Timetable.MIN_TOTAL_WEEKS..Timetable.MAX_TOTAL_WEEKS,
                    unit = " 周",
                    onChange = { weeks -> repository.updateTimetable { it.copy(totalWeeks = weeks) } },
                )
                AppDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    AppTextButton(
                        label = "批量生成节次时间",
                        onClick = { generating = true },
                        tone = AppTextTone.Accent,
                        enabled = !readOnly,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    AppTextButton(
                        label = "复制到其他课表",
                        onClick = { copying = true },
                        tone = AppTextTone.Neutral,
                        enabled = !readOnly && data.timetables.size > 1,
                    )
                }
            }
            SettingsGroup(label = "节次时间") {
                val sections = timetable.sections
                if (sections.isEmpty()) {
                    SettingsHint(text = "暂无节次")
                } else {
                    sections.forEachIndexed { position, slot ->
                        if (position > 0) AppDivider()
                        AppListRow(
                            title = "第 " + slot.index + " 节",
                            subtitle = TimeFormat.clockRange(slot.startMinute, slot.endMinute),
                            onClick = { editingSection = slot.index },
                            onClickLabel = "编辑第 " + slot.index + " 节时间",
                        )
                    }
                }
                AppDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppTextButton(
                        label = "添加节次",
                        onClick = {
                            val current = timetable.sections
                            val lastEnd = current.lastOrNull()?.endMinute ?: DEFAULT_FIRST_START_MINUTE
                            val start = (lastEnd + SECTION_BREAK_MINUTES).coerceAtMost(LATEST_START_MINUTE)
                            val end = (start + SECTION_DURATION_MINUTES).coerceAtMost(DAY_END_MINUTE)
                            if (end <= start) {
                                message.show("节次已排满一天")
                            } else {
                                val slot = SectionSlot(current.size + 1, start, end)
                                repository.updateTimetable { it.copy(sections = it.sections + slot) }
                            }
                        },
                        tone = AppTextTone.Accent,
                        enabled = !readOnly,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    AppTextButton(
                        label = "删除末节",
                        onClick = {
                            val current = timetable.sections
                            when {
                                current.isEmpty() -> message.show("没有可删除的节次")
                                current.size <= 1 -> message.show("至少保留一节")
                                else -> deletingSection = true
                            }
                        },
                        tone = AppTextTone.Danger,
                        enabled = !readOnly,
                    )
                }
            }
        }
    }

    if (pickingStartDate) {
        DatePickerPanel(
            epochDay = timetable?.startEpochDay ?: LocalDate.now().toEpochDay(),
            onDismiss = { pickingStartDate = false },
            onSelect = { day ->
                val monday = WeekMath.startOfWeek(LocalDate.ofEpochDay(day))
                repository.updateTimetable { it.copy(startEpochDay = monday.toEpochDay()) }
                pickingStartDate = false
                message.show("开学日期已设为 " + TimeFormat.date(monday))
            },
        )
    }

    val slot = editingSection?.let { index -> timetable?.sections?.firstOrNull { it.index == index } }
    if (slot != null) {
        SectionTimeEditorDialog(
            slot = slot,
            onDismiss = { editingSection = null },
            onConfirm = { startMinute, endMinute ->
                repository.updateTimetable { current ->
                    current.copy(
                        sections = current.sections.map {
                            if (it.index == slot.index) it.copy(startMinute = startMinute, endMinute = endMinute) else it
                        },
                    )
                }
                editingSection = null
                message.show("第 " + slot.index + " 节时间已更新")
            },
        )
    }

    if (deletingSection && timetable != null) {
        val current = timetable.sections
        val lastIndex = current.lastOrNull()?.index ?: 0
        val courseIds = data.courses.filter { it.timetableId == timetable.id }.map { it.id }.toSet()
        val affected = data.sessions.count { it.courseId in courseIds && it.endSection >= lastIndex }
        AppDialog(
            title = "删除末节",
            onDismissRequest = { deletingSection = false },
            confirmLabel = "删除",
            onConfirm = {
                deletingSection = false
                repository.updateTimetable { it.copy(sections = it.sections.dropLast(1)) }
                message.showUndo(
                    text = "已删除第 " + lastIndex + " 节,涉及课次 " + affected + " 条",
                    onUndo = { repository.updateTimetable { it.copy(sections = current) } },
                )
            },
            destructive = true,
        ) {
            Text(
                text = "将删除第 " + lastIndex + " 节。落在该节的 " + affected +
                    " 条课次会失去对应节次时间,并在网格中挤到最后一节。",
                style = LocalAppTypography.current.caption,
                color = colors.onSurface,
            )
        }
    }

    if (generating && timetable != null) {
        SectionGeneratorDialog(
            sections = timetable.sections,
            onDismiss = { generating = false },
            onApply = { generated ->
                val previous = timetable.sections
                repository.updateTimetable { it.copy(sections = generated) }
                generating = false
                val affected = data.courses.filter { it.timetableId == timetable.id }
                    .map { it.id }.toSet()
                    .let { ids -> data.sessions.count { it.courseId in ids && it.endSection > generated.size } }
                message.showUndo(
                    text = "已生成 " + generated.size + " 节" +
                        if (affected > 0) ",有 " + affected + " 条课次超出新节次范围" else "",
                    onUndo = { repository.updateTimetable { it.copy(sections = previous) } },
                )
            },
        )
    }

    if (copying && timetable != null) {
        val others = data.timetables.filter { it.id != timetable.id }
        AppDialog(
            title = "复制节次时间到",
            onDismissRequest = { copying = false },
            dismissLabel = "取消",
        ) {
            others.forEach { target ->
                AppListRow(
                    title = target.name,
                    subtitle = target.sections.size.toString() + " 节 → " + timetable.sections.size + " 节",
                    onClick = {
                        repository.updateTimetableById(target.id) { it.copy(sections = timetable.sections) }
                        copying = false
                        message.show("已复制到「" + target.name + "」")
                    },
                )
            }
        }
    }
}

/* 整表生成器: 分上午、下午、晚三段设置开始时间、节数与统一时长间隔 */
@Composable
private fun SectionGeneratorDialog(
    sections: List<SectionSlot>,
    onDismiss: () -> Unit,
    onApply: (List<SectionSlot>) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var durationText by rememberSaveable { mutableStateOf(DEFAULT_DURATION_MINUTES.toString()) }
    var breakText by rememberSaveable { mutableStateOf(DEFAULT_BREAK_MINUTES.toString()) }
    var morningCount by rememberSaveable { mutableIntStateOf(4) }
    var afternoonCount by rememberSaveable { mutableIntStateOf(4) }
    var eveningCount by rememberSaveable { mutableIntStateOf(2) }
    var morningStart by rememberSaveable { mutableIntStateOf(defaultStartOf(sections, 0, 8 * 60)) }
    var afternoonStart by rememberSaveable { mutableIntStateOf(defaultStartOf(sections, 4, 14 * 60)) }
    var eveningStart by rememberSaveable { mutableIntStateOf(defaultStartOf(sections, 8, 19 * 60)) }
    var picking by rememberSaveable { mutableStateOf<BlockTarget?>(null) }

    val duration = durationText.toIntOrNull()
    val gap = breakText.toIntOrNull()
    val durationError = if (duration == null || duration !in MIN_DURATION..MAX_DURATION) {
        "时长取 " + MIN_DURATION + "-" + MAX_DURATION + " 分钟"
    } else {
        null
    }
    val gapError = if (gap == null || gap !in MIN_BREAK..MAX_BREAK) {
        "课间取 " + MIN_BREAK + "-" + MAX_BREAK + " 分钟"
    } else {
        null
    }
    val generated = if (duration != null && gap != null && durationError == null && gapError == null) {
        generateSections(
            duration = duration,
            gap = gap,
            morningStart = morningStart,
            morningCount = morningCount,
            afternoonStart = afternoonStart,
            afternoonCount = afternoonCount,
            eveningStart = eveningStart,
            eveningCount = eveningCount,
        )
    } else {
        null
    }
    val rangeError = if (generated == null) {
        "时间段超出一天或下午、晚间开始时间早于上一段结束,请调整"
    } else {
        null
    }

    AppDialog(
        title = "批量生成节次时间",
        onDismissRequest = onDismiss,
        confirmLabel = "生成并应用",
        onConfirm = { generated?.let(onApply) },
        confirmEnabled = generated != null,
    ) {
        Text(
            text = "将替换当前 " + sections.size + " 节时间。",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            AppTextButton(
                label = "标准 45+10",
                onClick = {
                    durationText = "45"
                    breakText = "10"
                },
                tone = AppTextTone.Accent,
            )
            AppTextButton(
                label = "短课 40+5",
                onClick = {
                    durationText = "40"
                    breakText = "5"
                },
                tone = AppTextTone.Neutral,
            )
            AppTextButton(
                label = "上午4+下午4",
                onClick = {
                    morningCount = 4
                    afternoonCount = 4
                    eveningCount = 0
                },
                tone = AppTextTone.Neutral,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextInput(
                value = durationText,
                onValueChange = { durationText = it.filter(Char::isDigit).take(3) },
                label = "每节分钟",
                errorText = durationError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TextInput(
                value = breakText,
                onValueChange = { breakText = it.filter(Char::isDigit).take(2) },
                label = "课间分钟",
                errorText = gapError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        TemplateBlock(
            label = "上午",
            startMinute = morningStart,
            count = morningCount,
            onPickTime = { picking = BlockTarget.MORNING },
            onCountChange = { morningCount = it },
        )
        TemplateBlock(
            label = "下午",
            startMinute = afternoonStart,
            count = afternoonCount,
            onPickTime = { picking = BlockTarget.AFTERNOON },
            onCountChange = { afternoonCount = it },
        )
        TemplateBlock(
            label = "晚间",
            startMinute = eveningStart,
            count = eveningCount,
            onPickTime = { picking = BlockTarget.EVENING },
            onCountChange = { eveningCount = it },
        )
        if (rangeError != null) {
            Text(text = rangeError, style = typography.caption, color = colors.danger)
        } else if (generated != null) {
            Text(
                text = "共生成 " + generated.size + " 节,末节结束 " +
                    TimeFormat.clock(generated.last().endMinute),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }

    val target = picking
    if (target != null) {
        val minute = when (target) {
            BlockTarget.MORNING -> morningStart
            BlockTarget.AFTERNOON -> afternoonStart
            BlockTarget.EVENING -> eveningStart
        }
        TimePickerPanel(
            title = when (target) {
                BlockTarget.MORNING -> "上午开始时间"
                BlockTarget.AFTERNOON -> "下午开始时间"
                BlockTarget.EVENING -> "晚间开始时间"
            },
            minuteOfDay = minute,
            onDismiss = { picking = null },
            onSelect = { value ->
                when (target) {
                    BlockTarget.MORNING -> morningStart = value
                    BlockTarget.AFTERNOON -> afternoonStart = value
                    BlockTarget.EVENING -> eveningStart = value
                }
                picking = null
            },
        )
    }
}

/* 模板中的一段时间块,点击选择开始时间,节数用步进器调整 */
@Composable
private fun TemplateBlock(
    label: String,
    startMinute: Int,
    count: Int,
    onPickTime: () -> Unit,
    onCountChange: (Int) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(modifier = Modifier.fillMaxWidth()) {
        TimeFieldRow(label = label + "开始", value = TimeFormat.clock(startMinute), onClick = onPickTime)
        StepRow(
            title = label + "节数",
            value = count,
            range = 0..MAX_BLOCK_COUNT,
            unit = " 节",
            onChange = onCountChange,
        )
    }
}

/* 可点击的时间字段行 */
@Composable
private fun TimeFieldRow(label: String, value: String, onClick: () -> Unit) {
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
        Text(text = value, style = typography.body, color = colors.onSurfaceVariant)
    }
}

private enum class BlockTarget { MORNING, AFTERNOON, EVENING }

/* 按 block 内连续排课生成节次表,任何越界返回空 */
private fun generateSections(
    duration: Int,
    gap: Int,
    morningStart: Int,
    morningCount: Int,
    afternoonStart: Int,
    afternoonCount: Int,
    eveningStart: Int,
    eveningCount: Int,
): List<SectionSlot>? {
    val slots = mutableListOf<SectionSlot>()
    fun appendBlock(start: Int, count: Int): Boolean {
        if (count <= 0) return true
        var cursor = start
        if (slots.isNotEmpty() && cursor <= slots.last().endMinute) return false
        repeat(count) {
            val end = cursor + duration
            if (cursor < 0 || end > DAY_END_MINUTE) return false
            slots += SectionSlot(index = slots.size + 1, startMinute = cursor, endMinute = end)
            cursor = end + gap
        }
        return true
    }
    if (!appendBlock(morningStart, morningCount)) return null
    if (!appendBlock(afternoonStart, afternoonCount)) return null
    if (!appendBlock(eveningStart, eveningCount)) return null
    return slots.takeIf { it.isNotEmpty() }
}

/* 取现有时段作为生成器初始开始时间,下标无效时用默认值 */
private fun defaultStartOf(sections: List<SectionSlot>, index: Int, fallback: Int): Int =
    sections.getOrNull(index)?.startMinute ?: fallback

private const val DEFAULT_DURATION_MINUTES = 45
private const val DEFAULT_BREAK_MINUTES = 10
private const val MIN_DURATION = 20
private const val MAX_DURATION = 180
private const val MIN_BREAK = 0
private const val MAX_BREAK = 90
private const val MAX_BLOCK_COUNT = 8
private const val SECTION_BREAK_MINUTES = 10
private const val SECTION_DURATION_MINUTES = 45
private const val DEFAULT_FIRST_START_MINUTE = 8 * 60
private const val LATEST_START_MINUTE = 23 * 60
private const val DAY_END_MINUTE = 24 * 60
