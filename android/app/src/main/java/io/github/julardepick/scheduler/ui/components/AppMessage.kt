package io.github.julardepick.scheduler.ui.components

import androidx.compose.material3.SnackbarHostState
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
}

/* 供各界面取用提示宿主 */
val LocalAppMessage = staticCompositionLocalOf<AppMessageHost> {
    error("AppMessageHost 未注入")
}