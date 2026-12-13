package io.github.julardepick.scheduler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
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
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.theme.TimetableMetrics
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen

/* 底部导航目标,前三项为内容页,设置项为配置页 */
enum class AppTab(val label: String, val icon: ImageVector) {
    AGENDA("日程", Icons.Default.CheckCircle),
    TIMETABLE("课表", Icons.Default.DateRange),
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
    codecs: CodecRegistry,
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
    val colors = LocalSemanticColors.current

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
            containerColor = colors.surface,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (route == AppRoute.Tabs) {
                    AppBottomBar(selectedIndex = tabIndex, onSelect = { tabIndex = it })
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
                                    codecs = codecs,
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

/* 底部导航条: 上沿一条细线分界,选中项以强调色的浅底与文字表达 */
@Composable
private fun AppBottomBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StrokeWidth.hairline)
                .background(colors.outlineVariant),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTab.entries.forEachIndexed { index, tab ->
                BottomTabItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* 单个导航项,图标与文字间距取间距刻度,选中态底色取今天浅底 */
@Composable
private fun BottomTabItem(
    tab: AppTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val contentColor = if (selected) colors.accentToday else colors.onSurfaceVariant
    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .background(
                    color = if (selected) colors.todayTint else Color.Transparent,
                    shape = CircleShape,
                )
                .padding(horizontal = Spacing.md, vertical = Spacing.xxs),
        ) {
            Icon(imageVector = tab.icon, contentDescription = null, tint = contentColor)
        }
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(text = tab.label, style = typography.caption, color = contentColor)
    }
}
