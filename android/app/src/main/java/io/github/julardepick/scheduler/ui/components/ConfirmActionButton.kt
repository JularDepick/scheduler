package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.delay

/*
 * 两段确认按钮。首次点击进入待确认态,限时内再次点击才执行;
 * 待确认只换色与图标,宽度固定不重排,命中区 48dp。
 */
@Composable
fun ConfirmActionButton(
    label: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    var armed by remember { mutableStateOf(false) }
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint = if (armed) colors.onDanger else colors.danger
    /* 图标槽只由是否给出图标决定,待确认态不改变槽位,避免行内重排 */
    val shownIcon = if (armed && icon != null) Icons.Default.Check else icon
    val description = if (armed) confirmLabel else label
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textWidth = remember(measurer, typography.label, label, confirmLabel, density) {
        val idle = measurer.measure(text = label, style = typography.label).size.width
        val armedText = measurer.measure(text = confirmLabel, style = typography.label).size.width
        with(density) { maxOf(idle, armedText).toDp() }
    }
    val iconSlot = if (icon != null) Control.iconSize + Spacing.xs else 0.dp
    val buttonWidth = textWidth + iconSlot + Spacing.md * 2

    LaunchedEffect(armed) {
        if (armed) {
            delay(ARMED_TIMEOUT_MILLIS)
            armed = false
        }
    }

    Box(
        modifier = modifier
            .heightIn(min = Control.touchTarget)
            .width(buttonWidth)
            .background(
                when {
                    armed && pressed -> colors.danger.copy(alpha = PRESSED_ALPHA)
                    armed -> colors.danger
                    pressed -> colors.pressed
                    else -> Color.Transparent
                },
                shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = description,
                role = Role.Button,
                onClick = {
                    if (armed) {
                        armed = false
                        onConfirm()
                    } else {
                        armed = true
                    }
                },
            )
            .semantics { stateDescription = if (armed) ARMED_STATE else IDLE_STATE }
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (shownIcon != null) {
                Icon(
                    imageVector = shownIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(ICON_SIZE),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
            }
            Text(
                text = description,
                style = typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* 待确认状态保持的毫秒数 */
private const val ARMED_TIMEOUT_MILLIS = 3000L

/* 图标视觉尺寸 */
private val ICON_SIZE = 18.dp

/* 待确认与初始状态的读屏描述 */
private const val ARMED_STATE = "待确认,再次点击执行"
private const val IDLE_STATE = "未确认"

/* 待确认按钮按下时的底色不透明度 */
private const val PRESSED_ALPHA = 0.82f
