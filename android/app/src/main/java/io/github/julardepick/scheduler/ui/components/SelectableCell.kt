package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.theme.Motion

/*
 * 点选单元,用于周次与节次这类密集多选网格。
 * 命中区不小于 48dp,视觉方块 40dp 居中;选中为实心填充,未选中为描边。
 */
@Composable
fun SelectableCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val container by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceVariant
            selected -> colors.accentToday
            else -> colors.surfaceVariant
        },
        animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
        label = "cellContainer",
    )
    val content = when {
        !enabled -> colors.onSurfaceVariant
        selected -> colors.onAccent
        else -> colors.onSurface
    }
    val line = if (selected) colors.accentToday else colors.outlineVariant
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Control.gridCell, minHeight = Control.gridCell)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Control.gridCellVisual)
                .background(container, shape)
                .background(pressedColor, shape)
                .border(StrokeWidth.hairline, line, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
