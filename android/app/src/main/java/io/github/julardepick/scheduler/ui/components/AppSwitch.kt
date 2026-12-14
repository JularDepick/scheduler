package io.github.julardepick.scheduler.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Motion

/*
 * 自绘开关。轨道 44x24,滑块 20,命中区 48x48;
 * 状态由轨道与滑块颜色双通道表达,切换带过渡动画,不使用涟漪。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalSemanticColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accentToday else colors.trackOff,
        animationSpec = tween(durationMillis = Motion.TOGGLE_MILLIS),
        label = "switchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.thumbOn else colors.thumbOff,
        animationSpec = tween(durationMillis = Motion.TOGGLE_MILLIS),
        label = "switchThumb",
    )
    val travel = Control.switchWidth - Control.switchThumb - Control.switchInset * 2
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) travel else 0.dp,
        animationSpec = tween(durationMillis = Motion.TOGGLE_MILLIS),
        label = "switchOffset",
    )
    val trackShape = RoundedCornerShape(Control.switchHeight / 2)
    Box(
        modifier = modifier
            .size(Control.touchTarget)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = if (checked) SWITCH_ON else SWITCH_OFF },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = Control.switchWidth, height = Control.switchHeight)
                .background(
                    color = if (enabled) trackColor else trackColor.copy(alpha = DISABLED_ALPHA),
                    shape = trackShape,
                )
                .background(pressedColor, trackShape)
                .padding(Control.switchInset),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(Control.switchThumb)
                    .background(thumbColor, CircleShape),
            )
        }
    }
}

/* 开关状态描述,读屏与视觉使用同一套词 */
private const val SWITCH_ON = "已开启"
private const val SWITCH_OFF = "已关闭"

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.38f
