package io.github.julardepick.scheduler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.ui.agenda.AgendaReveal
import io.github.julardepick.scheduler.ui.agenda.AgendaScreen
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppMessageBar
import io.github.julardepick.scheduler.ui.components.AppMessageHost
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.rememberAppMessageHost
import io.github.julardepick.scheduler.ui.course.CourseEditScreen
import io.github.julardepick.scheduler.ui.importing.ImportScreen
import io.github.julardepick.scheduler.ui.manage.CourseManageScreen
import io.github.julardepick.scheduler.ui.settings.AboutScreen
import io.github.julardepick.scheduler.ui.settings.AppearanceScreen
import io.github.julardepick.scheduler.ui.settings.DataBackupScreen
import io.github.julardepick.scheduler.ui.settings.LoadNotice
import io.github.julardepick.scheduler.ui.settings.LoadNoticeBanner
import io.github.julardepick.scheduler.ui.settings.RemindersScreen
import io.github.julardepick.scheduler.ui.settings.SettingsScreen
import io.github.julardepick.scheduler.ui.settings.TermSectionsScreen
import io.github.julardepick.scheduler.ui.settings.TimetableManageScreen
import io.github.julardepick.scheduler.ui.settings.loadNoticeOf
import io.github.julardepick.scheduler.ui.share.ShareTextScreen
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.LocalTimetableMetrics
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.theme.rememberTimetableMetrics
import io.github.julardepick.scheduler.ui.timetable.TimetableReveal
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen
import io.github.julardepick.scheduler.ui.today.TodayReveal
import io.github.julardepick.scheduler.ui.today.TodayScreen
import java.time.LocalDate

/*
 * 页面向上报告未保存修改的通道。宿主在返回时据此确认,
 * 未接入的页面按无未保存内容处理,行为与直接返回一致。
 */
@Stable
interface ExitGuard {
    /* 标记当前全屏路由是否存在未保存修改 */
    fun setDirty(flag: Boolean)

    /* 请求离开当前路由,存在未保存修改时先确认 */
    fun requestExit(onExit: () -> Unit)
}

/* 未注入宿主时的直通实现 */
private object PassThroughExitGuard : ExitGuard {
    override fun setDirty(flag: Boolean) = Unit

    override fun requestExit(onExit: () -> Unit) = onExit()
}

/* 供各全屏页面取用退出通道 */
val LocalExitGuard = staticCompositionLocalOf<ExitGuard> { PassThroughExitGuard }

/* 应用主框架: 四标签自适应导航、全屏返回栈、深链定位、全局提示与退出确认 */
@Composable
fun SchedulerApp(
    repository: SchedulerRepository,
    importService: ImportService,
    codecs: CodecRegistry,
    deepLink: AppDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val messageHost = rememberAppMessageHost()
    val tabStateHolder = rememberSaveableStateHolder()
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var tabIndex by rememberSaveable { mutableIntStateOf(AppTab.TODAY.ordinal) }
    var routePath by rememberSaveable { mutableStateOf("") }
    val routeStack = remember(routePath) { decodeRouteStack(routePath) }
    val route = routeStack.lastOrNull()
    val pushRoute: (AppRoute) -> Unit = { next -> routePath = encodeRouteStack(routeStack + next) }
    val popRoute: () -> Unit = { routePath = encodeRouteStack(routeStack.dropLast(1)) }
    var dismissedNotice by remember { mutableStateOf<LoadNotice?>(null) }
    /* 未保存标记跨重建保持,旋转后返回仍然会先确认 */
    var dirty by rememberSaveable { mutableStateOf(false) }
    var pendingExit by remember { mutableStateOf<(() -> Unit)?>(null) }
    val data by repository.data.collectAsState()
    val loadResult by repository.loadResult.collectAsState()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val metrics = rememberTimetableMetrics(data.settings.density)
    val writeError by repository.writeError.collectAsState()
    val writeErrorSeq by repository.writeErrorSeq.collectAsState()
    val readOnly by repository.readOnly.collectAsState()

    /* 落盘失败统一在此报出: 只读态说明原因,其它情况给重试 */
    LaunchedEffect(writeErrorSeq, readOnly) {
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
            override fun setDirty(flag: Boolean) {
                dirty = flag
            }

            override fun requestExit(onExit: () -> Unit) {
                if (dirty) pendingExit = onExit else onExit()
            }
        }
    }

    val safeTabIndex = tabIndex.coerceIn(0, AppTab.entries.lastIndex)
    val tabsVisible = route == null

    /* 返回: 有全屏路由先弹出路由,否则非今日标签回到今日 */
    BackHandler(enabled = route != null || safeTabIndex != AppTab.TODAY.ordinal) {
        if (route != null) {
            guard.requestExit { popRoute() }
        } else {
            tabIndex = AppTab.TODAY.ordinal
        }
    }

    /* 通知与组件深链: 关闭覆盖层后切到目标标签,并写入一次性定位请求 */
    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        onDeepLinkConsumed()
        routePath = ""
        val snapshot = repository.snapshot()
        val active = snapshot.timetables.firstOrNull { it.id == snapshot.activeTimetableId }
            ?: snapshot.timetables.firstOrNull()
        val linkedCourseId = link.courseId ?: link.sessionId?.let { sessionId ->
            snapshot.sessions.firstOrNull { it.id == sessionId }?.courseId
        }
        val linkedCourse = linkedCourseId?.let { id -> snapshot.courses.firstOrNull { it.id == id } }
        if (linkedCourse != null && linkedCourse.timetableId != active?.id) {
            repository.setActiveTimetable(linkedCourse.timetableId)
        }
        val resolvedTab = link.tab ?: when {
            link.sessionId != null || link.epochDay != null -> AppTab.TODAY
            link.courseId != null || link.week != null -> AppTab.TIMETABLE
            else -> null
        }
        if (resolvedTab != null) tabIndex = resolvedTab.ordinal
        when (resolvedTab) {
            AppTab.TIMETABLE -> {
                val current = repository.snapshot()
                val timetable = current.timetables.firstOrNull { it.id == current.activeTimetableId }
                    ?: current.timetables.firstOrNull()
                if (timetable != null) {
                    when {
                        linkedCourse != null -> TimetableReveal.request(timetable.id, linkedCourse.id)
                        link.week != null -> TimetableReveal.requestWeek(timetable.id, link.week)
                        link.epochDay != null -> {
                            val date = LocalDate.ofEpochDay(link.epochDay)
                            val week = io.github.julardepick.scheduler.domain.WeekMath.weekOf(timetable, date)
                            TimetableReveal.requestWeek(timetable.id, week)
                        }
                    }
                }
            }

            AppTab.TODAY -> {
                if (link.sessionId != null || link.epochDay != null) {
                    TodayReveal.request(sessionId = link.sessionId, epochDay = link.epochDay)
                }
            }

            AppTab.AGENDA -> link.epochDay?.let { AgendaReveal.request(it) }
            else -> Unit
        }
    }

    CompositionLocalProvider(
        LocalAppMessage provides messageHost,
        LocalTimetableMetrics provides metrics,
        LocalExitGuard provides guard,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface),
        ) {
            val wide = maxWidth >= WIDE_LAYOUT_MIN_WIDTH
            if (wide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (tabsVisible) {
                        AppNavRail(selectedIndex = safeTabIndex, onSelect = { tabIndex = it })
                        Box(
                            modifier = Modifier
                                .width(StrokeWidth.hairline)
                                .fillMaxHeight()
                                .background(colors.outlineVariant),
                        )
                    }
                    AppContentArea(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .navigationBarsPadding(),
                        repository = repository,
                        importService = importService,
                        codecs = codecs,
                        tabStateHolder = tabStateHolder,
                        tabIndex = safeTabIndex,
                        onTabIndexChange = { tabIndex = it },
                        route = route,
                        onPushRoute = pushRoute,
                        onPopRoute = popRoute,
                        notice = notice,
                        dismissedNotice = dismissedNotice,
                        onDismissNotice = { dismissedNotice = it },
                        messageHost = messageHost,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    AppContentArea(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        repository = repository,
                        importService = importService,
                        codecs = codecs,
                        tabStateHolder = tabStateHolder,
                        tabIndex = safeTabIndex,
                        onTabIndexChange = { tabIndex = it },
                        route = route,
                        onPushRoute = pushRoute,
                        onPopRoute = popRoute,
                        notice = notice,
                        dismissedNotice = dismissedNotice,
                        onDismissNotice = { dismissedNotice = it },
                        messageHost = messageHost,
                    )
                    if (tabsVisible) {
                        AppBottomBar(selectedIndex = safeTabIndex, onSelect = { tabIndex = it })
                    }
                }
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
                style = typography.body,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 标签页内容、全屏路由覆盖层与全局提示条的统一承载区 */
@Composable
private fun AppContentArea(
    modifier: Modifier,
    repository: SchedulerRepository,
    importService: ImportService,
    codecs: CodecRegistry,
    tabStateHolder: SaveableStateHolder,
    tabIndex: Int,
    onTabIndexChange: (Int) -> Unit,
    route: AppRoute?,
    onPushRoute: (AppRoute) -> Unit,
    onPopRoute: () -> Unit,
    notice: LoadNotice?,
    dismissedNotice: LoadNotice?,
    onDismissNotice: (LoadNotice) -> Unit,
    messageHost: AppMessageHost,
) {
    val colors = LocalSemanticColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        /*
         * 标签页内容保持常驻,全屏路由以覆盖层叠加;
         * 返回后周次与滚动位置仍在同一份组合状态中。
         */
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (route != null) Modifier.blockPointerInput() else Modifier)
                .then(if (route != null) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val shown = notice
                if (shown != null && shown != dismissedNotice) {
                    LoadNoticeBanner(
                        notice = shown,
                        onOpenSettings = {
                            onTabIndexChange(AppTab.SETTINGS.ordinal)
                            onDismissNotice(shown)
                        },
                        onDismiss = { onDismissNotice(shown) },
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    /* 各标签页的 rememberSaveable 状态按页签分别保留,切页签不丢周次 */
                    val tab = AppTab.entries[tabIndex.coerceIn(0, AppTab.entries.lastIndex)]
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(Motion.SCREEN_MILLIS)) togetherWith
                                fadeOut(animationSpec = tween(Motion.SCREEN_MILLIS / 2))
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "tabContent",
                    ) { targetTab ->
                        tabStateHolder.SaveableStateProvider(targetTab.name) {
                            when (targetTab) {
                                AppTab.TODAY -> TodayScreen(
                                    repository = repository,
                                    onOpenTimetable = { onTabIndexChange(AppTab.TIMETABLE.ordinal) },
                                    onOpenAgenda = { onTabIndexChange(AppTab.AGENDA.ordinal) },
                                    onAddCourse = {
                                        onPushRoute(AppRoute.CourseEdit(courseId = null))
                                    },
                                    onEditCourse = { courseId ->
                                        onPushRoute(AppRoute.CourseEdit(courseId = courseId))
                                    },
                                    onOpenTimetables = {
                                        onPushRoute(AppRoute.SettingsTimetables)
                                    },
                                )

                                AppTab.TIMETABLE -> TimetableScreen(
                                    repository = repository,
                                    onEditCourse = { courseId, weekday, startSection ->
                                        onPushRoute(
                                            AppRoute.CourseEdit(
                                                courseId = courseId,
                                                weekday = weekday,
                                                startSection = startSection,
                                            ),
                                        )
                                    },
                                    onOpenCourseManage = { onPushRoute(AppRoute.CourseManage) },
                                    onOpenTimetableManage = { onPushRoute(AppRoute.SettingsTimetables) },
                                )

                                AppTab.AGENDA -> AgendaScreen(
                                    repository = repository,
                                    onOpenTimetable = { onTabIndexChange(AppTab.TIMETABLE.ordinal) },
                                )

                                AppTab.SETTINGS -> SettingsScreen(
                                    repository = repository,
                                    onOpenTimetables = { onPushRoute(AppRoute.SettingsTimetables) },
                                    onOpenTerm = { onPushRoute(AppRoute.SettingsTerm) },
                                    onOpenAppearance = { onPushRoute(AppRoute.SettingsAppearance) },
                                    onOpenReminders = { onPushRoute(AppRoute.SettingsReminders) },
                                    onOpenData = { onPushRoute(AppRoute.SettingsData) },
                                    onOpenAbout = { onPushRoute(AppRoute.SettingsAbout) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (route != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.surface),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(modifier = Modifier.fillMaxHeight().widthIn(max = Control.contentMaxWidth)) {
                    when (route) {
                        AppRoute.CourseManage -> CourseManageScreen(
                            repository = repository,
                            onEditCourse = { courseId ->
                                onPushRoute(AppRoute.CourseEdit(courseId = courseId))
                            },
                            onImport = { onPushRoute(AppRoute.Import) },
                            onBack = onPopRoute,
                        )

                        is AppRoute.CourseEdit -> CourseEditScreen(
                            repository = repository,
                            courseId = route.courseId,
                            onDone = onPopRoute,
                            weekday = route.weekday,
                            startSection = route.startSection,
                        )

                        AppRoute.Import -> ImportScreen(
                            importService = importService,
                            onClose = onPopRoute,
                        )

                        AppRoute.SettingsTimetables -> TimetableManageScreen(
                            repository = repository,
                            onBack = onPopRoute,
                        )

                        AppRoute.SettingsTerm -> TermSectionsScreen(
                            repository = repository,
                            onBack = onPopRoute,
                        )

                        AppRoute.SettingsAppearance -> AppearanceScreen(
                            repository = repository,
                            onBack = onPopRoute,
                        )

                        AppRoute.SettingsReminders -> RemindersScreen(
                            repository = repository,
                            onBack = onPopRoute,
                        )

                        AppRoute.SettingsData -> DataBackupScreen(
                            repository = repository,
                            importService = importService,
                            codecs = codecs,
                            onImport = { onPushRoute(AppRoute.Import) },
                            onBack = onPopRoute,
                            onShareText = { onPushRoute(AppRoute.ShareText) },
                        )

                        AppRoute.SettingsAbout -> AboutScreen(onBack = onPopRoute)

                        AppRoute.ShareText -> ShareTextScreen(
                            repository = repository,
                            importService = importService,
                            onBack = onPopRoute,
                        )
                    }
                }
            }
        }

        /* 提示条悬浮在内容之上,出现与消失都不挤压页面 */
        AppMessageBar(
            host = messageHost,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (route == null) Modifier else Modifier.navigationBarsPadding(),
                ),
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
