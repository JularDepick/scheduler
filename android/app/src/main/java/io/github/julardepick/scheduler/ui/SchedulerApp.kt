package io.github.julardepick.scheduler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.ui.agenda.AgendaScreen
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppMessageBar
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.rememberAppMessageHost
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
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
import io.github.julardepick.scheduler.ui.theme.rememberTimetableMetrics
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen

/*
 * 底部导航目标。顺序固定为日程、课表、课程、设置;
 * 图标取自 icons-core 可用集合,以清单、日历、目录与齿轮区分四页。
 */
enum class AppTab(val label: String, val icon: ImageVector) {
    AGENDA("日程", Icons.AutoMirrored.Filled.List),
    TIMETABLE("课表", Icons.Default.DateRange),
    COURSES("课程", Icons.Default.Menu),
    SETTINGS("设置", Icons.Default.Settings),
}

/* 标签页之外的全屏路由,编辑与导入不占用底部导航 */
private sealed interface AppRoute {
    data object Tabs : AppRoute

    /* 课程编辑,标识为空表示新增 */
    data class CourseEdit(val courseId: String?) : AppRoute

    data object Import : AppRoute
}

/* 路由以字符串编码,旋转与进程重建后回到同一页面 */
private val AppRouteSaver: Saver<AppRoute, String> = Saver(
    save = { route ->
        when (route) {
            AppRoute.Tabs -> ROUTE_TABS
            AppRoute.Import -> ROUTE_IMPORT
            is AppRoute.CourseEdit -> ROUTE_COURSE_PREFIX + route.courseId.orEmpty()
        }
    },
    restore = { text ->
        when {
            text == ROUTE_IMPORT -> AppRoute.Import
            text.startsWith(ROUTE_COURSE_PREFIX) ->
                AppRoute.CourseEdit(text.removePrefix(ROUTE_COURSE_PREFIX).ifEmpty { null })

            else -> AppRoute.Tabs
        }
    },
)

/*
 * 页面向上报告未保存修改的通道。宿主在返回时据此确认,
 * 未接入的页面按无未保存内容处理,行为与直接返回一致。
 */
@Stable
interface ExitGuard {
    /* 标记当前全屏路由是否存在未保存修改 */
    fun setDirty(dirty: Boolean)

    /* 请求离开当前路由,存在未保存修改时先确认 */
    fun requestExit(onExit: () -> Unit)
}

/* 未注入宿主时的直通实现 */
private object PassThroughExitGuard : ExitGuard {
    override fun setDirty(dirty: Boolean) = Unit

    override fun requestExit(onExit: () -> Unit) = onExit()
}

/* 供各全屏页面取用退出通道 */
val LocalExitGuard = staticCompositionLocalOf<ExitGuard> { PassThroughExitGuard }

/* 应用主框架,承载四标签导航、全屏路由、全局提示与退出确认 */
@Composable
fun SchedulerApp(
    repository: SchedulerRepository,
    importService: ImportService,
    codecs: CodecRegistry,
) {
    val messageHost = rememberAppMessageHost()
    val tabStateHolder = rememberSaveableStateHolder()
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var tabIndex by rememberSaveable { mutableIntStateOf(AppTab.TIMETABLE.ordinal) }
    var route by rememberSaveable(stateSaver = AppRouteSaver) {
        mutableStateOf<AppRoute>(AppRoute.Tabs)
    }
    var dismissedNotice by remember { mutableStateOf<LoadNotice?>(null) }
    /* 未保存标记跨重建保持,旋转后返回仍然会先确认 */
    var dirty by rememberSaveable { mutableStateOf(false) }
    var pendingExit by remember { mutableStateOf<(() -> Unit)?>(null) }
    val data by repository.data.collectAsState()
    val loadResult by repository.loadResult.collectAsState()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val metrics = rememberTimetableMetrics(data.settings.density)
    val writeError by repository.writeError.collectAsState()
    val readOnly by repository.readOnly.collectAsState()

    /* 落盘失败统一在此报出: 只读态说明原因,其它情况给重试 */
    LaunchedEffect(writeError, readOnly) {
        val text = writeError ?: return@LaunchedEffect
        if (readOnly) {
            messageHost.show(text = text, tone = MessageTone.Danger)
        } else {
            messageHost.show(
                text = "保存失败: " + text,
                actionLabel = "重试",
                onAction = { repository.retryWrite() },
                tone = MessageTone.Danger,
            )
        }
    }

    /* 退出通道把未保存判断留在宿主,页面只声明自己是否有未保存内容 */
    val guard = remember {
        object : ExitGuard {
            override fun setDirty(value: Boolean) {
                dirty = value
            }

            override fun requestExit(onExit: () -> Unit) {
                if (dirty) pendingExit = onExit else onExit()
            }
        }
    }

    /*
     * 未保存标记只由页面写入: 页面在组合期上报,离开组合时清零;
     * 宿主不在路由切换时抢先清零,避免覆盖页面刚上报的值。
     */
    BackHandler(enabled = route != AppRoute.Tabs) {
        guard.requestExit { route = AppRoute.Tabs }
    }

    CompositionLocalProvider(
        LocalAppMessage provides messageHost,
        LocalTimetableMetrics provides metrics,
        LocalExitGuard provides guard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                /*
                 * 标签页内容保持常驻,全屏路由以覆盖层叠加;
                 * 返回后周次与滚动位置仍在同一份组合状态中。
                 */
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (route != AppRoute.Tabs) Modifier.blockPointerInput() else Modifier)
                        .then(if (route != AppRoute.Tabs) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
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
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            /* 各标签页的 rememberSaveable 状态按页签分别保留,切页签不丢周次 */
                            val tab = AppTab.entries[tabIndex.coerceIn(0, AppTab.entries.lastIndex)]
                            tabStateHolder.SaveableStateProvider(tab.name) {
                                when (tab) {
                                    AppTab.TIMETABLE -> TimetableScreen(
                                        repository = repository,
                                        onEditCourse = { courseId -> route = AppRoute.CourseEdit(courseId) },
                                    )

                                    AppTab.AGENDA -> AgendaScreen(
                                        repository = repository,
                                        onOpenTimetable = { tabIndex = AppTab.TIMETABLE.ordinal },
                                    )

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
                    }
                }

                if (route != AppRoute.Tabs) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.surface),
                    ) {
                        when (val current = route) {
                            is AppRoute.CourseEdit -> CourseEditScreen(
                                repository = repository,
                                courseId = current.courseId,
                                onDone = { route = AppRoute.Tabs },
                            )

                            AppRoute.Import -> ImportScreen(
                                importService = importService,
                                onClose = { route = AppRoute.Tabs },
                            )

                            AppRoute.Tabs -> Unit
                        }
                    }
                }

                /* 提示条改为覆盖层,不参与测量,出现与消失都不再挤压页面内容 */
                AppMessageBar(
                    host = messageHost,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(
                            if (route == AppRoute.Tabs) {
                                Modifier
                            } else {
                                Modifier.navigationBarsPadding()
                            },
                        ),
                )
            }
            if (route == AppRoute.Tabs) {
                AppBottomBar(selectedIndex = tabIndex, onSelect = { tabIndex = it })
            }
        }
    }

    val exit = pendingExit
    if (exit != null) {
        AppDialog(
            title = "放弃未保存的内容",
            onDismissRequest = { pendingExit = null },
            confirmLabel = "放弃",
            onConfirm = {
                pendingExit = null
                dirty = false
                exit()
            },
            dismissLabel = "继续编辑",
            destructive = true,
        ) {
            Text(
                text = "当前页面还有未保存的内容,离开后这些内容不会保留。",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 底部导航条: 上沿一条细线分界,选中项以强调色文字与 2dp 指示条表达 */
@Composable
private fun AppBottomBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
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

/* 单个导航项: 图标、12sp 标签与选中指示条,命中区不小于 48dp */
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
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Column(
        modifier = modifier
            .heightIn(min = TAB_MIN_HEIGHT)
            .background(pressedColor)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(top = Spacing.sm, bottom = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(TAB_ICON_SIZE),
        )
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = tab.label,
            style = typography.caption,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Box(
            modifier = Modifier
                .width(TAB_INDICATOR_WIDTH)
                .height(StrokeWidth.accentBar)
                .background(if (selected) colors.accentToday else Color.Transparent),
        )
    }
}

/*
 * 覆盖层存在时拦截下层指针事件,避免点击穿透到被遮挡的标签页;
 * 在 Initial 阶段消费,下层可点节点不会收到未消费的按下事件。
 */
private fun Modifier.blockPointerInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change -> change.consume() }
        }
    }
}

/* 路由编码前缀 */
private const val ROUTE_TABS = "tabs"
private const val ROUTE_IMPORT = "import"
private const val ROUTE_COURSE_PREFIX = "course:"

/* 底部导航项尺寸 */
private val TAB_MIN_HEIGHT = 56.dp
private val TAB_ICON_SIZE = 24.dp
private val TAB_INDICATOR_WIDTH = 16.dp
