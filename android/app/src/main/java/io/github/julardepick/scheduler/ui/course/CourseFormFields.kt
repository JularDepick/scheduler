package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.components.SelectableCell
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.serialization.json.Json

/*
 * 课程与课次编辑共用的字段控件: 分组标题、文本输入、自适应点选网格、
 * 星期、节次、周次与配色键。可点单元一律 48dp 命中,控件尺寸只取自主题令牌。
 */

/* 字段分组标题,取 label 档,与输入框标签同源 */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalAppTypography.current.label,
        color = LocalSemanticColors.current.onSurfaceVariant,
        modifier = modifier.padding(top = Spacing.lg, bottom = Spacing.xs),
    )
}

/* 表单文本输入,统一走自绘 TextInput,必填与错误文案由字段自身表达 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    errorText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onFocusChange: (Boolean) -> Unit = {},
) {
    TextInput(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(top = Spacing.sm),
        label = label,
        required = required,
        errorText = errorText,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        onFocusChange = onFocusChange,
    )
}

/*
 * 点选网格,列数按可用宽度与 48dp 命中区自适应,列数上限默认 6;
 * 360dp 屏在 16dp 页面内边距下正好排 6 列,不再出现横向溢出。
 */
@Composable
fun SelectableGrid(
    count: Int,
    modifier: Modifier = Modifier,
    maxColumns: Int = MAX_GRID_COLUMNS,
    cell: @Composable (index: Int) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = ((maxWidth + Control.gridCellGap) / (Control.gridCell + Control.gridCellGap))
            .toInt()
            .coerceIn(1, maxColumns)
        Column(modifier = Modifier.fillMaxWidth()) {
            (0 until count).chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.padding(top = Control.gridCellGap),
                    horizontalArrangement = Arrangement.spacedBy(Control.gridCellGap),
                ) {
                    row.forEach { index -> cell(index) }
                }
            }
        }
    }
}

/* 星期选择,1 为周一,与周次和节次共用方格点选语言 */
@Composable
fun WeekdayField(weekday: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    SelectableGrid(count = WEEK_DAYS, modifier = modifier, maxColumns = WEEKDAY_COLUMNS) { index ->
        val day = index + 1
        SelectableCell(
            label = weekdayText(day),
            selected = weekday == day,
            onClick = { onChange(day) },
        )
    }
}

/* 起止节次选择,结束节次不早于起始节次 */
@Composable
fun SectionRangeField(
    startSection: Int,
    endSection: Int,
    sectionIndexes: List<Int>,
    onChange: (start: Int, end: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val endIndexes = sectionIndexes.filter { it >= startSection }
    Column(modifier = modifier.fillMaxWidth()) {
        GroupLabel(text = "起始")
        SelectableGrid(count = sectionIndexes.size) { index ->
            val value = sectionIndexes[index]
            SelectableCell(
                label = value.toString(),
                selected = startSection == value,
                onClick = { onChange(value, maxOf(endSection, value)) },
            )
        }
        GroupLabel(text = "结束")
        SelectableGrid(count = endIndexes.size) { index ->
            val value = endIndexes[index]
            SelectableCell(
                label = value.toString(),
                selected = endSection == value,
                onClick = { onChange(startSection, value) },
            )
        }
    }
}

/*
 * 周次编辑: 区间加减、单双周与逐周点选三种入口写同一个集合,
 * 结果始终经规范化,保证同一组周次只有一种表示。
 */
@Composable
fun WeekSetField(
    weeks: WeekSet,
    totalWeeks: Int,
    onChange: (WeekSet) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val limit = totalWeeks.coerceAtLeast(1)
    val rangeStart = weeks.start.coerceIn(1, limit)
    val rangeEnd = weeks.end.coerceIn(rangeStart, limit)

    /* 改写区间时保留区间外的补充周次 */
    fun applyRange(start: Int, end: Int) {
        val lo = start.coerceIn(1, limit)
        val hi = end.coerceIn(lo, limit)
        val base = WeekSet(lo, hi, weeks.parity, weeks.extra.filterNot { it in lo..hi })
        onChange(WeekSet.of(base.weeks(), limit))
    }

    fun applyParity(parity: WeekParity) {
        val base = WeekSet(rangeStart, rangeEnd, parity, weeks.extra.filterNot { it in rangeStart..rangeEnd })
        onChange(WeekSet.of(base.weeks(), limit))
    }

    fun toggleWeek(week: Int) {
        val current = weeks.weeks()
        val next = if (week in current) current.filterNot { it == week } else current + week
        onChange(WeekSet.of(next, limit))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Stepper(
                label = "起始",
                value = rangeStart,
                canDecrease = rangeStart > 1,
                canIncrease = rangeStart < rangeEnd,
                onChange = { applyRange(it, rangeEnd) },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Stepper(
                label = "结束",
                value = rangeEnd,
                canDecrease = rangeEnd > rangeStart,
                canIncrease = rangeEnd < limit,
                onChange = { applyRange(rangeStart, it) },
                modifier = Modifier.weight(1f),
            )
        }
        SegmentedControl(
            options = paritySegments,
            selected = weeks.parity,
            onSelect = { applyParity(it) },
            modifier = Modifier.padding(top = Spacing.sm),
        )
        Text(
            text = weeks.describe(),
            style = typography.caption,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SelectableGrid(count = limit) { index ->
            val week = index + 1
            SelectableCell(
                label = week.toString(),
                selected = weeks.contains(week),
                onClick = { toggleWeek(week) },
            )
        }
    }
}

/* 加减步进,两端各占 48dp 命中区,数值居中 */
@Composable
private fun Stepper(
    label: String,
    value: Int,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton(label = MINUS, enabled = canDecrease, onClick = { onChange(value - 1) })
        Text(
            text = "$label $value",
            style = LocalAppTypography.current.body,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        StepButton(label = PLUS, enabled = canIncrease, onClick = { onChange(value + 1) })
    }
}

/* 步进按钮,命中区 48dp,禁用时文字降不透明度 */
@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Box(
        modifier = Modifier
            .size(Control.touchTarget)
            .clip(RoundedCornerShape(Radii.control))
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = LocalAppTypography.current.heading,
            color = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = DISABLED_ALPHA),
        )
    }
}

/* 网格内的小组标题 */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = LocalSemanticColors.current.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xxs),
    )
}

/* 配色键选择,圆形色点视觉 24dp,命中区 48dp,选中态用强调色描边 */
@Composable
fun ColorKeyField(colorKey: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val courseColors = LocalCourseColors.current
    val colors = LocalSemanticColors.current
    val selectedKey = CourseColorKey.normalize(colorKey)
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        courseColors.keys.forEach { key ->
            val set = courseColors[key]
            val selected = key == selectedKey
            val interaction = remember(key) { MutableInteractionSource() }
            val pressedColor = rememberPressedColor(interaction)
            Box(
                modifier = Modifier
                    .size(Control.touchTarget)
                    .clip(CircleShape)
                    .background(pressedColor)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.RadioButton,
                        onClickLabel = COLOR_LABEL,
                        onClick = { onChange(key) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(COLOR_DOT_SIZE)
                        .background(set.container, CircleShape)
                        .border(
                            width = if (selected) StrokeWidth.accentBar else StrokeWidth.hairline,
                            color = if (selected) colors.accentToday else set.border,
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}

/* 节次区间文本,单节不写区间 */
fun sectionsText(startSection: Int, endSection: Int): String =
    if (endSection > startSection) "第 $startSection-$endSection 节" else "第 $startSection 节"

/* 星期文本,越界回落为周一 */
fun weekdayText(weekday: Int): String = weekdayNames[weekday.coerceIn(1, WEEK_DAYS) - 1]

/* 时间覆盖文本,无覆盖时为空串 */
fun timeOverrideText(range: ClockRange?): String =
    range?.let { TimeFormat.clockRange(it.startMinute, it.endMinute) }.orEmpty()

/*
 * 表单草稿存档: 课次与周次经序列化编成字符串,旋转与进程重建后由 rememberSaveable 恢复,
 * 避免整页填写的课次列表在重建时丢失。
 */
internal object FormDraft {
    private val json = Json { ignoreUnknownKeys = true }

    val sessionDraftSaver: Saver<Session?, String> = Saver(
        save = { value -> value?.let { json.encodeToString(Session.serializer(), it) }.orEmpty() },
        restore = { text -> if (text.isEmpty()) null else json.decodeFromString(Session.serializer(), text) },
    )

    val sessionListSaver: Saver<SnapshotStateList<Session>, ArrayList<String>> = Saver(
        save = { list -> ArrayList(list.map { json.encodeToString(Session.serializer(), it) }) },
        restore = { values ->
            mutableStateListOf<Session>().apply {
                addAll(values.map { json.decodeFromString(Session.serializer(), it) })
            }
        },
    )

    val weekSetSaver: Saver<WeekSet, String> = Saver(
        save = { json.encodeToString(WeekSet.serializer(), it) },
        restore = { json.decodeFromString(WeekSet.serializer(), it) },
    )
}

/* 单双周选项与文案 */
private val paritySegments: List<Segment<WeekParity>> = listOf(
    Segment(WeekParity.ALL, "每周"),
    Segment(WeekParity.ODD, "单周"),
    Segment(WeekParity.EVEN, "双周"),
)

/* 点选网格列数上限,360dp 屏 16dp 内边距下正好六列 */
private const val MAX_GRID_COLUMNS = 6

/* 星期固定四列,七个方格排成四加三 */
private const val WEEKDAY_COLUMNS = 4

private const val WEEK_DAYS = 7

/* 步进按钮文案 */
private const val MINUS = "−"
private const val PLUS = "+"

/* 配色点视觉直径 */
private val COLOR_DOT_SIZE = 24.dp

private const val COLOR_LABEL = "选择配色"

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.38f
