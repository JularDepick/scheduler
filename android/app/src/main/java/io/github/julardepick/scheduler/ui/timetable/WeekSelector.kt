package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 周次切换条: 左侧「上一周 / 第 X 周 / 下一周」合为一个描边控件,右侧「本周」独立成项。
 * 两个箭头各占 48dp 命中区,周次取 heading 档,当前周换强调色。
 */
@Composable
fun WeekSelector(
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val isCurrent = week == currentWeek
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(Control.touchTarget)
                .clip(shape)
                .background(colors.surface)
                .border(StrokeWidth.hairline, colors.outlineVariant, shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekStep(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                description = PREVIOUS_LABEL,
                enabled = week > FIRST_WEEK,
                onClick = onPrevious,
            )
            Text(
                text = "第 $week 周",
                style = typography.heading,
                color = if (isCurrent) colors.accentToday else colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            WeekStep(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                description = NEXT_LABEL,
                enabled = week < totalWeeks,
                onClick = onNext,
            )
        }
        Spacer(modifier = Modifier.width(Control.actionGap))
        AppTextButton(
            label = CURRENT_LABEL,
            onClick = onCurrent,
            tone = if (isCurrent) AppTextTone.Neutral else AppTextTone.Accent,
            enabled = !isCurrent,
        )
    }
}

/* 单侧切换热区,禁用时图标降到 38% 不透明度 */
@Composable
private fun WeekStep(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    Box(
        modifier = Modifier
            .width(Control.touchTarget)
            .fillMaxHeight()
            .clickable(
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
