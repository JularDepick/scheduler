package io.github.julardepick.scheduler.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.Radii

/* 分段选项,值类型由调用方决定,标签为展示文字 */
@Immutable
data class Segment<T>(
    val value: T,
    val label: String,
    val enabled: Boolean = true,
)

/*
 * 自绘分段选择。浅底胶囊轨道内放选中段,选中段实心强调色;
 * 命中区撑到 48dp,整组为一个单选组。
 */
@Composable
fun <T> SegmentedControl(
    options: List<Segment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val pill = RoundedCornerShape(Radii.pill)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Control.touchTarget),
    ) {
        /* 视觉层: 浅底轨道与选中段底色 */
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(Control.segmentHeight)
                .background(colors.surfaceVariant, pill)
                .padding(SEGMENT_INSET),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                val optionEnabled = enabled && option.enabled
                val fill by animateColorAsState(
                    targetValue = when {
                        !optionEnabled && isSelected -> colors.accentToday.copy(alpha = DISABLED_ALPHA)
                        isSelected -> colors.accentToday
                        else -> Color.Transparent
                    },
                    animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
                    label = "segmentFill",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(fill, pill),
                )
            }
        }
        /* 命中层,命中区满 48dp,文字与选中态语义挂在这一层 */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .selectableGroup(),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                val optionEnabled = enabled && option.enabled
                val interaction = remember(option) { MutableInteractionSource() }
                val pressedColor = rememberPressedColor(interaction)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minWidth = Control.segmentMinWidth)
                        .fillMaxHeight()
                        .background(pressedColor)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            enabled = optionEnabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(option.value) },
                        )
                        .padding(horizontal = Control.segmentPaddingH),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            !optionEnabled -> colors.onSurfaceVariant.copy(alpha = DISABLED_ALPHA)
                            isSelected -> colors.onAccent
                            else -> colors.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/* 选中段与轨道之间的内边距 */
private val SEGMENT_INSET = 4.dp

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.38f
