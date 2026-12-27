package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 完成勾选控件。命中区 48dp,视觉为 24dp 圆环或实心对勾,
 * 状态由填充色与对勾双通道表达,供今日时间线与日程列表共用。
 */
@Composable
fun AppCheckToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Box(
        modifier = modifier
            .size(Control.touchTarget)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = if (checked) STATE_DONE else STATE_UNDONE },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(MARK_SIZE)
                .background(if (checked) colors.accentToday else Color.Transparent, CircleShape)
                .background(pressedColor, CircleShape)
                .border(
                    StrokeWidth.focus,
                    if (checked) colors.accentToday else colors.outline,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(CHECK_SIZE),
                )
            }
        }
    }
}

/* 读屏完成状态 */
private const val STATE_DONE = "已完成"
private const val STATE_UNDONE = "未完成"

/* 视觉圆环与对勾尺寸 */
private val MARK_SIZE = 24.dp
private val CHECK_SIZE = 16.dp
