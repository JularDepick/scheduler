package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 课程与课次编辑共用的字段控件: 分组标题、单选胶囊、文本输入、星期与节次、周次、配色键。
 * 控件高度与圆角统一,标签取 caption,输入取 body;色值与字号只取自主题令牌。
 */

/* 表单分组标题 */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = LocalSemanticColors.current.onSurfaceVariant,
        modifier = modifier.padding(top = Spacing.lg, bottom = Spacing.xs),
    )
}

/* 单行表单输入,单行与多行共用同一套排版 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label, style = typography.caption) },
        singleLine = singleLine,
        minLines = minLines,
        textStyle = typography.body,
        shape = RoundedCornerShape(Radii.panel),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = semantic.onSurface,
            unfocusedTextColor = semantic.onSurface,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            cursorColor = semantic.accentToday,
            focusedBorderColor = semantic.accentToday,
            unfocusedBorderColor = semantic.outlineVariant,
            focusedLabelColor = semantic.accentToday,
            unfocusedLabelColor = semantic.onSurfaceVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FIELD_MIN_HEIGHT)
            .padding(top = Spacing.sm),
    )
}

/* 单选胶囊,选中态用强调色填充,未选中态只留描边 */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.panel)
    Box(
        modifier = modifier
            .heightIn(min = CHIP_HEIGHT)
            .clip(shape)
            .background(if (selected) semantic.accentToday else Color.Transparent)
            .border(
                width = StrokeWidth.hairline,
                color = if (selected) semantic.accentToday else semantic.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = LocalAppTypography.current.label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else semantic.onSurfaceVariant,
        )
    }
}

/* 星期选择,1 为周一 */
@Composable
fun WeekdayField(weekday: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        for (day in 1..WEEK_DAYS) {
            ChoiceChip(
                label = weekdayText(day),
                selected = weekday == day,
                onClick = { onChange(day) },
            )
        }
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
    Column(modifier = modifier.fillMaxWidth()) {
        SectionChipRow(
            label = "起始",
            indexes = sectionIndexes,
            selected = startSection,
            onSelect = { index -> onChange(index, maxOf(endSection, index)) },
        )
        SectionChipRow(
            label = "结束",
            indexes = sectionIndexes.filter { it >= startSection },
            selected = endSection,
            onSelect = { index -> onChange(startSection, index) },
        )
    }
}

/* 单个节次选择行,标签固定在左侧 */
@Composable
private fun SectionChipRow(
    label: String,
    indexes: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = LocalAppTypography.current.caption,
            color = LocalSemanticColors.current.onSurfaceVariant,
            modifier = Modifier.width(SECTION_LABEL_WIDTH),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            indexes.forEach { index ->
                ChoiceChip(
                    label = index.toString(),
                    selected = selected == index,
                    onClick = { onSelect(index) },
                )
            }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepperField(
                label = "起始",
                value = rangeStart,
                min = 1,
                max = rangeEnd,
                onChange = { applyRange(it, rangeEnd) },
            )
            StepperField(
                label = "结束",
                value = rangeEnd,
                min = rangeStart,
                max = limit,
                onChange = { applyRange(rangeStart, it) },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            parityOptions.forEach { option ->
                ChoiceChip(
                    label = option.second,
                    selected = weeks.parity == option.first,
                    onClick = { applyParity(option.first) },
                )
            }
        }
        Text(
            text = weeks.describe(),
            style = typography.caption,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        (1..limit).chunked(WEEK_COLUMNS).forEach { rowWeeks ->
            Row(
                modifier = Modifier.padding(top = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                rowWeeks.forEach { week ->
                    WeekCell(
                        week = week,
                        selected = weeks.contains(week),
                        onClick = { toggleWeek(week) },
                    )
                }
            }
        }
    }
}

/* 周次加减控件 */
@Composable
private fun StepperField(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { if (value > min) onChange(value - 1) }, enabled = value > min) {
            Text(text = "-", style = typography.label, color = semantic.onSurfaceVariant)
        }
        Text(
            text = "$label $value",
            style = typography.caption,
            color = semantic.onSurface,
        )
        TextButton(onClick = { if (value < max) onChange(value + 1) }, enabled = value < max) {
            Text(text = "+", style = typography.label, color = semantic.onSurfaceVariant)
        }
    }
}

/* 单周点选单元 */
@Composable
private fun WeekCell(week: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    Box(
        modifier = Modifier
            .size(WEEK_CELL_SIZE)
            .clip(RoundedCornerShape(Radii.sm))
            .background(if (selected) colors.accentToday else Color.Transparent)
            .border(
                width = StrokeWidth.hairline,
                color = if (selected) colors.accentToday else colors.outlineVariant,
                shape = RoundedCornerShape(Radii.sm),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = week.toString(),
            style = LocalAppTypography.current.caption,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else colors.onSurfaceVariant,
        )
    }
}

/* 配色键选择,圆形色点取课程色三层,选中态以外圈强调色表达 */
@Composable
fun ColorKeyField(colorKey: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val courseColors = LocalCourseColors.current
    val colors = LocalSemanticColors.current
    val selectedKey = CourseColorKey.normalize(colorKey)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        courseColors.keys.forEach { key ->
            val set = courseColors[key]
            val selected = key == selectedKey
            Box(
                modifier = Modifier.size(Spacing.xxl).clickable { onChange(key) },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .border(StrokeWidth.accentBar, colors.accentToday, CircleShape),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(Spacing.xl)
                        .clip(CircleShape)
                        .background(set.container)
                        .border(StrokeWidth.hairline, set.border, CircleShape),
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

/* 单双周选项与文案 */
private val parityOptions: List<Pair<WeekParity, String>> = listOf(
    WeekParity.ALL to "每周",
    WeekParity.ODD to "单周",
    WeekParity.EVEN to "双周",
)

private const val WEEK_DAYS = 7
private const val WEEK_COLUMNS = 10

/* 输入控件最小高度 */
private val FIELD_MIN_HEIGHT = 56.dp

/* 胶囊与周次单元统一高度 */
private val CHIP_HEIGHT = 40.dp

/* 节次标签列宽 */
private val SECTION_LABEL_WIDTH = 40.dp

/* 单周点选单元边长 */
private val WEEK_CELL_SIZE = 32.dp

