package io.github.julardepick.scheduler

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.julardepick.scheduler.ui.SchedulerApp
import io.github.julardepick.scheduler.ui.theme.SchedulerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SchedulerApplication).container
        setContent {
            val data by container.repository.data.collectAsState()
            val settings = data.settings
            val darkTheme = if (settings.followSystemDark) isSystemInDarkTheme() else settings.darkTheme
            SchedulerTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
            ) {
                SchedulerApp(
                    repository = container.repository,
                    importService = container.importService,
                    exportService = container.exportService,
                )
            }
        }
    }
}