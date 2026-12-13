package io.github.julardepick.scheduler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.ui.agenda.AgendaScreen
import io.github.julardepick.scheduler.ui.components.AppMessageHost
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.course.CourseEditScreen
import io.github.julardepick.scheduler.ui.importing.ImportScreen
import io.github.julardepick.scheduler.ui.manage.CourseManageScreen
import io.github.julardepick.scheduler.ui.settings.LoadNotice
import io.github.julardepick.scheduler.ui.settings.LoadNoticeBanner
import io.github.julardepick.scheduler.ui.settings.SettingsScreen
import io.github.julardepick.scheduler.ui.settings.loadNoticeOf
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.TimetableMetrics
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen

/* 底部导航目标,前三项为内容页,设置项为配置页 */
enum class AppTab(val label: String, val icon: ImageVector) {
    TIMETABLE("课程表", Icons.Default.DateRange),
    AGENDA("日程", Icons.Default.CheckCircle),
    COURSES("课程", Icons.AutoMirrored.Filled.List),
    SETTINGS("设置", Icons.Default.Settings),
}

/* 标签页之外的全屏路由,编辑与导入不占用底部导航 */
private sealed interface AppRoute {
    data object Tabs : AppRoute

    /* 课程编辑,标识为空表示新增 */
    data class CourseEdit(val courseId: String?) : AppRoute

    data object Import : AppRoute
}

/* 应用主框架,承载四标签导航、课程编辑与导入的全屏路由以及全局提示 */
@Composable
fun SchedulerApp(
    repository: SchedulerRepository,
    importService: ImportService,
    exportService: ExportService,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messageHost = remember(snackbarHostState, scope) { AppMessageHost(snackbarHostState, scope) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Tabs) }
    var dismissedNotice by remember { mutableStateOf<LoadNotice?>(null) }
    val data by repository.data.collectAsState()
    val loadResult by repository.loadResult.collectAsState()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val typography = LocalAppTypography.current

    /* 密度只由设置派生,网格与编辑预览读同一份度量 */
    val metrics = remember(data.settings.density, typography) {
        TimetableMetrics.of(data.settings.density, typography)
    }

    /* 全屏路由下返回键回到标签页 */
    BackHandler(enabled = route != AppRoute.Tabs) { route = AppRoute.Tabs }

    CompositionLocalProvider(
        LocalAppMessage provides messageHost,
        LocalTimetableMetrics provides metrics,
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (route == AppRoute.Tabs) {
                    NavigationBar {
                        AppTab.entries.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = tabIndex == index,
                                onClick = { tabIndex = index },
                                icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                                label = { Text(text = tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (val current = route) {
                    AppRoute.Tabs -> Column(modifier = Modifier.fillMaxSize()) {
                        val shown = notice
                        if (shown != null && shown != dismissedNotice) {
                            LoadNoticeBanner(
                                notice = shown,
                                onOpenSettings = {
                                    tabIndex = AppTab.SETTINGS.ordinal
                                    dismissedNotice = shown
                                },
                                onDismiss = { dismissedNotice = shown },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            when (AppTab.entries[tabIndex]) {
                                AppTab.TIMETABLE -> TimetableScreen(
                                    repository = repository,
                                    onEditCourse = { courseId -> route = AppRoute.CourseEdit(courseId) },
                                )

                                AppTab.AGENDA -> AgendaScreen(repository = repository)

                                AppTab.COURSES -> CourseManageScreen(
                                    repository = repository,
                                    onEditCourse = { courseId -> route = AppRoute.CourseEdit(courseId) },
                                    onImport = { route = AppRoute.Import },
                                )

                                AppTab.SETTINGS -> SettingsScreen(
                                    repository = repository,
                                    importService = importService,
                                    exportService = exportService,
                                    onImport = { route = AppRoute.Import },
                                )
                            }
                        }
                    }

                    is AppRoute.CourseEdit -> CourseEditScreen(
                        repository = repository,
                        courseId = current.courseId,
                        onDone = { route = AppRoute.Tabs },
                    )

                    AppRoute.Import -> ImportScreen(
                        importService = importService,
                        onClose = { route = AppRoute.Tabs },
                    )
                }
            }
        }
    }
}
