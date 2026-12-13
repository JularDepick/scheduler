package io.github.julardepick.scheduler.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import kotlinx.coroutines.delay

/* 二次确认按钮,首次点击进入待确认状态,三秒内再次点击才执行;给出图标时以图标按钮呈现 */
@Composable
fun ConfirmActionButton(
    label: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    var armed by remember { mutableStateOf(false) }
    val semantic = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    /* 待确认态换色并换成对勾,状态不只靠文案 */
    val tint = if (armed) semantic.danger else semantic.onSurfaceVariant

    LaunchedEffect(armed) {
        if (armed) {
            delay(ARMED_TIMEOUT_MILLIS)
            armed = false
        }
    }

    val onClick = {
        if (armed) {
            armed = false
            onConfirm()
        } else {
            armed = true
        }
    }

    if (icon != null) {
        IconButton(onClick = onClick, modifier = modifier) {
            Icon(
                imageVector = if (armed) Icons.Default.Check else icon,
                contentDescription = if (armed) confirmLabel else label,
                tint = tint,
            )
        }
    } else {
        TextButton(onClick = onClick, modifier = modifier) {
            Text(
                text = if (armed) confirmLabel else label,
                style = typography.label,
                color = tint,
            )
        }
    }
}

/* 待确认状态保持的毫秒数 */
private const val ARMED_TIMEOUT_MILLIS = 3000L