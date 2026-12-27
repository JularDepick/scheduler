package io.github.julardepick.scheduler

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.julardepick.scheduler.ui.AppDeepLink
import io.github.julardepick.scheduler.ui.SchedulerApp
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.SchedulerTheme

class MainActivity : ComponentActivity() {

    /* 通知与组件入口带来的定位参数,消费后置空 */
    private val pendingDeepLink = mutableStateOf<AppDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink.value = AppDeepLink.fromIntent(intent)
        val container = (application as SchedulerApplication).container
        setContent {
            val data by container.repository.data.collectAsState()
            val loadResult by container.repository.loadResult.collectAsState()
            val deepLink by pendingDeepLink
            val settings = data.settings
            val darkTheme = if (settings.followSystemDark) isSystemInDarkTheme() else settings.darkTheme
            SchedulerTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
            ) {
                /* 首次加载完成前不挂载可交互界面,避免写入与加载竞态 */
                if (loadResult == null) {
                    LoadingScreen()
                } else {
                    SchedulerApp(
                        repository = container.repository,
                        importService = container.importService,
                        codecs = container.codecRegistry,
                        deepLink = deepLink,
                        onDeepLinkConsumed = { pendingDeepLink.value = null },
                    )
                }
            }
        }
    }

    /* 应用已在前台时,通知与组件的新入口在此更新目标 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = AppDeepLink.fromIntent(intent)
    }
}

/* 首次加载中的占位界面,只陈述状态不做动画 */
@Composable
private fun LoadingScreen() {
    val colors = LocalSemanticColors.current
    Box(
        modifier = Modifier.fillMaxSize().background(colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "正在载入",
            style = LocalAppTypography.current.body,
            color = colors.onSurfaceVariant,
        )
    }
}
