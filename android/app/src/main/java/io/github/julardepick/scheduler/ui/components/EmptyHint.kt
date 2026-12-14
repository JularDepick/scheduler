package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/*
 * 空状态提示。可选图标放在浅色圆形容器里,文案用标题档;
 * 主动作给一个实心按钮,次动作给一个文字按钮。
 */
@Composable
fun EmptyHint(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(EMPTY_ICON_BOX)
                    .background(colors.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentToday,
                    modifier = Modifier.size(Control.iconSize + Spacing.xs),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
        }
        Text(
            text = text,
            style = typography.heading,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(Spacing.lg))
            AppButton(
                label = actionLabel,
                onClick = onAction,
                modifier = Modifier.widthIn(min = MIN_ACTION_WIDTH),
            )
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(modifier = Modifier.height(Spacing.sm))
            AppTextButton(
                label = secondaryLabel,
                onClick = onSecondary,
                tone = AppTextTone.Accent,
            )
        }
    }
}

/* 空态主按钮最小宽度,避免短文案按钮过窄 */
private val MIN_ACTION_WIDTH = 160.dp

/* 空态图标容器直径 */
private val EMPTY_ICON_BOX = 76.dp
