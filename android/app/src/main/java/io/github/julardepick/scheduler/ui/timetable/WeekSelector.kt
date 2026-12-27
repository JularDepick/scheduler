package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppSheet
import io.github.julardepick.scheduler.ui.components.SelectableCell
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 紧凑周次导航: 两侧切周、中部周次与日期范围;
 * 非本周时给醒目的回到本周动作,下方周次条可直接点选任意周次。
 */
@Composable
fun WeekSelector(
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    startEpochDay: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCurrent: () -> Unit,
    onSelectWeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val isCurrent = week == currentWeek
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconButton(
                icon = AppIcons.ChevronLeft,
                contentDescription = PREVIOUS_LABEL,
                onClick = onPrevious,
                enabled = week > FIRST_WEEK,
                tint = colors.onSurface,
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "第 " + week + " 周",
                    style = typography.heading,
                    color = if (isCurrent) colors.accentToday else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val startDate = WeekMath.dateOf(week, FIRST_DAY, startEpochDay)
                val endDate = WeekMath.dateOf(week, LAST_DAY, startEpochDay)
                Text(
                    text = TimeFormat.monthDay(startDate) + " - " + TimeFormat.monthDay(endDate),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIconButton(
                icon = AppIcons.ChevronRight,
                contentDescription = NEXT_LABEL,
                onClick = onNext,
                enabled = week < totalWeeks,
                tint = colors.onSurface,
            )
        }
        if (!isCurrent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xxs),
                horizontalArrangement = Arrangement.Center,
            ) {
                AppButton(
                    label = CURRENT_LABEL,
                    onClick = onCurrent,
                    modifier = Modifier.widthIn(min = CURRENT_ACTION_MIN_WIDTH),
                )
            }
        }
        WeekStrip(
            week = week,
            totalWeeks = totalWeeks,
            currentWeek = currentWeek,
            onSelectWeek = onSelectWeek,
        )
    }
}

/* 周次条: 横向滚动的周次单元,当前浏览周实心强调,本周另以浅底标出 */
@Composable
private fun WeekStrip(
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    onSelectWeek: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(week, totalWeeks) {
        if (totalWeeks > 0) {
            val index = (week - 1).coerceIn(0, totalWeeks - 1)
            listState.animateScrollToItem(index)
        }
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xxs),
        contentPadding = PaddingValues(horizontal = Spacing.pageHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items(count = totalWeeks, key = { it + FIRST_WEEK }) { index ->
            val value = index + FIRST_WEEK
            WeekChip(
                week = value,
                selected = value == week,
                isCurrent = value == currentWeek,
                onClick = { onSelectWeek(value) },
            )
        }
    }
}

/* 单个周次单元,命中区 48dp,视觉方块取网格单元尺寸 */
@Composable
private fun WeekChip(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val container = when {
        selected -> colors.accentToday
        isCurrent -> colors.accentContainer
        else -> colors.surfaceVariant
    }
    val content = when {
        selected -> colors.onAccent
        isCurrent -> colors.onAccentContainer
        else -> colors.onSurfaceVariant
    }
    val line = if (selected || isCurrent) colors.accentToday else colors.outlineVariant
    val description = if (isCurrent) "第 " + week + " 周，本周" else "第 " + week + " 周"
    Box(
        modifier = Modifier
            .size(Control.gridCell)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Control.gridCellVisual)
                .background(container, shape)
                .background(pressedColor, shape)
                .border(
                    if (isCurrent && !selected) StrokeWidth.focus else StrokeWidth.hairline,
                    line,
                    shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = week.toString(),
                style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1,
            )
        }
    }
}

/* 周次跳转面板: 周次以网格点选,选中即跳转并关闭 */
@Composable
fun WeekJumpSheet(
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppSheet(
        title = JUMP_TITLE,
        onDismissRequest = onDismiss,
    ) {
        Text(
            text = "共 " + totalWeeks + " 周 · 当前第 " + currentWeek + " 周",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            (FIRST_WEEK..totalWeeks).toList().chunked(JUMP_COLUMNS).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    row.forEach { value ->
                        SelectableCell(
                            label = value.toString(),
                            selected = value == week,
                            onClick = { onSelect(value) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                    repeat(JUMP_COLUMNS - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/* 学期首周与一周首末日序号 */
private const val FIRST_WEEK = 1
private const val FIRST_DAY = 1
private const val LAST_DAY = 7

/* 周次跳转网格列数 */
private const val JUMP_COLUMNS = 5

private const val PREVIOUS_LABEL = "上一周"
private const val NEXT_LABEL = "下一周"
private const val CURRENT_LABEL = "回到本周"
private const val JUMP_TITLE = "周次跳转"

/* 回到本周动作的最小宽度 */
private val CURRENT_ACTION_MIN_WIDTH = 160.dp
