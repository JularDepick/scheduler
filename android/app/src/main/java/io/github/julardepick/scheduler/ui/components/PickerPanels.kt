package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.julardepick.scheduler.data.model.weekdayShortNames
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.SelectableCell
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import java.time.LocalDate

/*
 * 自绘选择面板。贴底面板承载日期与时间选择,圆角取浮层档,上沿带轻阴影;
 * 标题与动作条固定,中间内容可滚动,输入法弹出时整体上移。
 */
@Composable
private fun PickerPanel(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(topStart = Radii.overlay, topEnd = Radii.overlay)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val panelMax = maxHeight * PANEL_MAX_HEIGHT_RATIO
            val chrome = PANEL_CHROME_HEIGHT * LocalDensity.current.fontScale
            val contentMax = (panelMax - chrome).coerceAtLeast(PANEL_MIN_CONTENT_HEIGHT)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = panelMax)
                    .shadow(Shadows.dialog, shape, clip = false)
                    .clip(shape)
                    .background(colors.panel, shape)
                    .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                    .navigationBarsPadding()
                    .semantics { paneTitle = title },
            ) {
                Text(
                    text = title,
                    style = typography.heading,
                    color = colors.onSurface,
                    modifier = Modifier.padding(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = Spacing.lg,
                        bottom = Spacing.sm,
                    ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = contentMax)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    content = content,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
                    content = actions,
                )
            }
        }
    }
}

/*
 * 日期选择面板。按周翻页的七日横条,单日命中区 48dp,视觉方块 40dp;
 * 选中日填充强调色,今天以强调色文字标出,点选即回调纪元日。
 */
@Composable
fun DatePickerPanel(
    epochDay: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val todayEpochDay = remember { WeekMath.today().toEpochDay() }
    var weekStartEpochDay by remember(epochDay) {
        mutableLongStateOf(WeekMath.startOfWeek(LocalDate.ofEpochDay(epochDay)).toEpochDay())
    }
    PickerPanel(
        title = "选择日期",
        onDismiss = onDismiss,
        actions = {
            AppButton(
                label = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
            AppButton(
                label = "本周",
                onClick = { weekStartEpochDay = WeekMath.startOfWeek(WeekMath.today()).toEpochDay() },
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "上一周",
                onClick = { weekStartEpochDay -= WEEK_DAYS },
            )
            Text(
                text = weekRangeText(weekStartEpochDay),
                style = typography.body,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            AppIconButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "下一周",
                onClick = { weekStartEpochDay += WEEK_DAYS },
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.sm)) {
            weekdayShortNames.forEach { name ->
                Text(
                    text = name,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        ) {
            (0 until WEEK_DAYS).forEach { offset ->
                val day = weekStartEpochDay + offset
                DayCell(
                    dayOfMonth = LocalDate.ofEpochDay(day).dayOfMonth,
                    selected = day == epochDay,
                    today = day == todayEpochDay,
                    onClick = { onSelect(day) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* 单个日期单元,命中区 48dp,选中填充强调色,今天只换文字色 */
@Composable
private fun DayCell(
    dayOfMonth: Int,
    selected: Boolean,
    today: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val line = when {
        selected -> colors.accentToday
        today -> colors.accentToday
        else -> colors.outlineVariant
    }
    Box(
        modifier = modifier
            .height(Control.touchTarget)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Control.gridCellVisual)
                .background(if (selected) colors.accentToday else Color.Transparent, shape)
                .background(pressedColor, shape)
                .border(StrokeWidth.hairline, line, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = dayOfMonth.toString(),
                style = typography.body,
                color = when {
                    selected -> colors.onAccent
                    today -> colors.accentToday
                    else -> colors.onSurface
                },
            )
        }
    }
}

/*
 * 时间选择面板。时取二十四格、分取五分钟一档,均按六列铺排;
 * 每格命中区不小于 48dp,当前分钟不在五分钟档时并入选项。
 */
@Composable
fun TimePickerPanel(
    title: String,
    minuteOfDay: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    var hour by remember(minuteOfDay) { mutableIntStateOf(minuteOfDay / MINUTES_PER_HOUR) }
    var minute by remember(minuteOfDay) { mutableIntStateOf(minuteOfDay % MINUTES_PER_HOUR) }
    val minuteChoices = remember(minuteOfDay) { minuteOptionsOf(minuteOfDay % MINUTES_PER_HOUR) }
    PickerPanel(
        title = title,
        onDismiss = onDismiss,
        actions = {
            AppButton(
                label = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                tone = AppButtonTone.Secondary,
                fillWidth = true,
            )
            AppButton(
                label = "确定",
                onClick = { onSelect(hour * MINUTES_PER_HOUR + minute) },
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
        },
    ) {
        PickerLabel(text = "时")
        CellGrid(
            values = (0 until HOURS_PER_DAY).toList(),
            selected = hour,
            onSelect = { hour = it },
        )
        PickerLabel(text = "分")
        CellGrid(
            values = minuteChoices,
            selected = minute,
            onSelect = { minute = it },
        )
    }
}

/* 面板内的分组标签 */
@Composable
private fun PickerLabel(text: String) {
    val colors = LocalSemanticColors.current
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(start = Spacing.lg, top = Spacing.xs),
    )
}

/* 六列点选网格,行内等宽铺满 */
@Composable
private fun CellGrid(
    values: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm),
    ) {
        values.chunked(GRID_COLUMNS).forEach { rowValues ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowValues.forEach { value ->
                    SelectableCell(
                        label = twoDigits(value),
                        selected = value == selected,
                        onClick = { onSelect(value) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(GRID_COLUMNS - rowValues.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/* 单选行: 选中项以左侧 2dp 色条与浅底表达,不用圆点 */
@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .background(if (selected) colors.todayTint else Color.Transparent)
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(end = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(StrokeWidth.accentBar)
                .height(Control.iconSize)
                .background(if (selected) colors.accentToday else Color.Transparent),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = label,
            style = typography.body,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 周区间文本,跨月时同时给出月份 */
private fun weekRangeText(weekStartEpochDay: Long): String {
    val start = LocalDate.ofEpochDay(weekStartEpochDay)
    val end = start.plusDays((WEEK_DAYS - 1).toLong())
    return TimeFormat.monthDay(start) + " 至 " + TimeFormat.monthDay(end)
}

/* 分钟选项,五分钟一档并补入当前分钟 */
private fun minuteOptionsOf(current: Int): List<Int> {
    val steps = (0 until MINUTES_PER_HOUR step MINUTE_STEP).toMutableList()
    if (current !in steps) steps += current
    return steps.sorted()
}

/* 两位数字,用于时分与日期单元 */
private fun twoDigits(value: Int): String = if (value < DIGIT_BASE) "0" + value else value.toString()

/* 一周天数 */
private const val WEEK_DAYS = 7

/* 每小时的分钟数、每天的小时数与分钟档位 */
private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
private const val MINUTE_STEP = 5
private const val DIGIT_BASE = 10

/* 六列点选网格 */
private const val GRID_COLUMNS = 6

/* 面板高度上限与固定区域高度 */
private const val PANEL_MAX_HEIGHT_RATIO = 0.88f
private val PANEL_CHROME_HEIGHT = 120.dp
private val PANEL_MIN_CONTENT_HEIGHT = 96.dp
