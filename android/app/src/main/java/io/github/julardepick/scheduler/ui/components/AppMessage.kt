package io.github.julardepick.scheduler.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/* 应用内飘窗提示的宿主,替代系统原生提示 */
class AppMessageHost(
    private val snackbarHostState: SnackbarHostState,
    private val scope: CoroutineScope,
) {

    /* 展示一条提示,新提示会顶替正在展示的旧提示 */
    fun show(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    /* 带动作按钮的提示,用户点击动作后执行回调,供撤销等一次性出口使用 */
    fun show(text: String, actionLabel: String, onAction: () -> Unit) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = text,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

/* 供各界面取用提示宿主 */
val LocalAppMessage = staticCompositionLocalOf<AppMessageHost> {
    error("AppMessageHost 未注入")
}
