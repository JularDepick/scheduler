package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 周次切换卡: 两侧箭头各占 56dp 宽的热区,中间显示周次与本周日期范围;
 * 不在当前周时右侧出现「本周」快捷动作。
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
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.panel)
    val isCurrent = week == currentWeek
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(WEEK_BAR_HEIGHT)
                .shadow(Shadows.card, shape, clip = false)
                .clip(shape)
                .background(colors.panel)
                .border(StrokeWidth.hairline, colors.outlineVariant, shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekStep(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                description = PREVIOUS_LABEL,
                enabled = week > FIRST_WEEK,
                onClick = onPrevious,
            )
            AnimatedContent(
                targetState = week,
                transitionSpec = {
                    val direction = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally { direction * it / 3 } +
                        fadeIn(animationSpec = tween(Motion.SCREEN_MILLIS))) togetherWith
                        (slideOutHorizontally { -direction * it / 3 } +
                            fadeOut(animationSpec = tween(Motion.SCREEN_MILLIS / 2)))
                },
                modifier = Modifier.weight(1f),
                label = "weekLabel",
            ) { targetWeek ->
                val startDate = WeekMath.dateOf(targetWeek, 1, startEpochDay)
                val endDate = WeekMath.dateOf(targetWeek, WEEK_DAYS, startEpochDay)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Text(
                        text = "第 " + targetWeek + " 周",
                        style = typography.heading,
                        color = if (targetWeek == currentWeek) colors.accentToday else colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = TimeFormat.monthDay(startDate) + " - " + TimeFormat.monthDay(endDate),
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
            WeekStep(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                description = NEXT_LABEL,
                enabled = week < totalWeeks,
                onClick = onNext,
            )
        }
        if (!isCurrent) {
            Spacer(modifier = Modifier.width(Spacing.sm))
            AppTextButton(
                label = CURRENT_LABEL,
                onClick = onCurrent,
                tone = AppTextTone.Accent,
                enabled = true,
            )
        }
    }
}

/* 单侧切换热区,禁用时图标降低不透明度,按下有浅色底 */
@Composable
private fun WeekStep(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Box(
        modifier = Modifier
            .width(STEP_WIDTH)
            .fillMaxHeight()
            .background(pressedColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = DISABLED_ALPHA),
            modifier = Modifier.size(Control.iconSize),
        )
    }
}

/* 学期首周序号 */
private const val FIRST_WEEK = 1

private const val PREVIOUS_LABEL = "上一周"
private const val NEXT_LABEL = "下一周"
private const val CURRENT_LABEL = "本周"

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.38f

private const val WEEK_DAYS = 7
private val WEEK_BAR_HEIGHT = 64.dp
private val STEP_WIDTH = 56.dp
