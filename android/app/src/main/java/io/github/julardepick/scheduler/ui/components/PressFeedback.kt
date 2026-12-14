package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors

/*
 * 统一按下态取色。自绘控件一律关掉系统涟漪,按下时以强调底色的低透明度叠加表达;
 * 调用方把返回值作为最后一层 background,叠在自己的状态底色之上。
 */
@Composable
fun rememberPressedColor(interaction: InteractionSource): Color {
    val pressed by interaction.collectIsPressedAsState()
    val colors = LocalSemanticColors.current
    return if (pressed) colors.pressed else Color.Transparent
}
