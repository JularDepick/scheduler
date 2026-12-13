package io.github.julardepick.scheduler.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

/* 二次确认按钮,首次点击进入待确认状态,三秒内再次点击才执行 */
@Composable
fun ConfirmActionButton(
    label: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var armed by remember { mutableStateOf(false) }

    LaunchedEffect(armed) {
        if (armed) {
            delay(ARMED_TIMEOUT_MILLIS)
            armed = false
        }
    }

    TextButton(
        onClick = {
            if (armed) {
                armed = false
                onConfirm()
            } else {
                armed = true
            }
        },
        modifier = modifier,
    ) {
        Text(
            text = if (armed) confirmLabel else label,
            color = if (armed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

/* 待确认状态保持的毫秒数 */
private const val ARMED_TIMEOUT_MILLIS = 3000L