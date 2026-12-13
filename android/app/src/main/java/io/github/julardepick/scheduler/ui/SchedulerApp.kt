package io.github.julardepick.scheduler.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.ui.agenda.AgendaScreen
import io.github.julardepick.scheduler.ui.components.AppMessageHost
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.settings.SettingsScreen
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen

/* 顶部导航目标 */
enum class AppTab(val label: String, val icon: ImageVector) {
    TIMETABLE("课程表", Icons.Default.DateRange),
    AGENDA("日程", Icons.Default.List),
    SETTINGS("设置", Icons.Default.Settings),
}

/* 应用主框架,承载底部导航与三个主界面 */
@Composable
fun SchedulerApp(repository: SchedulerRepository) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messageHost = remember(snackbarHostState, scope) { AppMessageHost(snackbarHostState, scope) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    CompositionLocalProvider(LocalAppMessage provides messageHost) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = tabIndex == index,
                            onClick = { tabIndex = index },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (AppTab.entries[tabIndex]) {
                    AppTab.TIMETABLE -> TimetableScreen(repository, Modifier.fillMaxSize())
                    AppTab.AGENDA -> AgendaScreen(repository, Modifier.fillMaxSize())
                    AppTab.SETTINGS -> SettingsScreen(repository, Modifier.fillMaxSize())
                }
            }
        }
    }
}