package io.github.julardepick.scheduler.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.R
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
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import io.github.julardepick.scheduler.ui.theme.rememberTimetableMetrics
import io.github.julardepick.scheduler.ui.timetable.TimetableScreen
import io.github.julardepick.scheduler.ui.today.TodayScreen

/*
 * 导航目标。顺序固定为今日、课表、日程、课程与设置;
 * 图标使用自绘矢量资源,窄屏走底部导航,宽屏换成左侧导航栏。
 */
enum class AppTab(val label: String, @param:DrawableRes val iconRes: Int) {
    TODAY("今日", R.drawable.ic_tab_today),
    TIMETABLE("课表", R.drawable.ic_tab_timetable),
    AGENDA("日程", R.drawable.ic_tab_agenda),
    COURSES("课程", R.drawable.ic_tab_courses),
    SETTINGS("设置", R.drawable.ic_tab_settings),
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

/* 应用主框架,承载自适应导航、全屏路由、全局提示与退出确认 */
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
    var tabIndex by rememberSaveable { mutableIntStateOf(AppTab.TODAY.ordinal) }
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

    /*
     * 未保存标记只由页面写入: 页面在组合期上报,离开组合时清零;
     * 宿主不在路由切换时抢先清零,避免覆盖页面刚上报的值。
     */
    BackHandler(enabled = route != AppRoute.Tabs) {
        guard.requestExit { route = AppRoute.Tabs }
    }

    val safeTabIndex = tabIndex.coerceIn(0, AppTab.entries.lastIndex)
    val tabsVisible = route == AppRoute.Tabs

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
                        onRouteChange = { route = it },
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
                        onRouteChange = { route = it },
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
    route: AppRoute,
    onRouteChange: (AppRoute) -> Unit,
    notice: LoadNotice?,
    dismissedNotice: LoadNotice?,
    onDismissNotice: (LoadNotice) -> Unit,
    messageHost: io.github.julardepick.scheduler.ui.components.AppMessageHost,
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
                .then(if (route != AppRoute.Tabs) Modifier.blockPointerInput() else Modifier)
                .then(if (route != AppRoute.Tabs) Modifier.clearAndSetSemantics {} else Modifier),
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
                                onAddCourse = { onRouteChange(AppRoute.CourseEdit(null)) },
                            )

                            AppTab.TIMETABLE -> TimetableScreen(
                                repository = repository,
                                onEditCourse = { courseId -> onRouteChange(AppRoute.CourseEdit(courseId)) },
                            )

                            AppTab.AGENDA -> AgendaScreen(
                                repository = repository,
                                onOpenTimetable = { onTabIndexChange(AppTab.TIMETABLE.ordinal) },
                            )

                            AppTab.COURSES -> CourseManageScreen(
                                repository = repository,
                                onEditCourse = { courseId -> onRouteChange(AppRoute.CourseEdit(courseId)) },
                                onImport = { onRouteChange(AppRoute.Import) },
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                repository = repository,
                                importService = importService,
                                codecs = codecs,
                                onImport = { onRouteChange(AppRoute.Import) },
                            )
                        }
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
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(modifier = Modifier.fillMaxHeight().widthIn(max = Control.contentMaxWidth)) {
                    when (val current = route) {
                        is AppRoute.CourseEdit -> CourseEditScreen(
                            repository = repository,
                            courseId = current.courseId,
                            onDone = { onRouteChange(AppRoute.Tabs) },
                        )

                        AppRoute.Import -> ImportScreen(
                            importService = importService,
                            onClose = { onRouteChange(AppRoute.Tabs) },
                        )

                        AppRoute.Tabs -> Unit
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
                    if (route == AppRoute.Tabs) {
                        Modifier
                    } else {
                        Modifier.navigationBarsPadding()
                    },
                ),
        )
    }
}

/* 宽屏左侧导航栏: 顶部品牌块,下方每个目标为图标加文字 */
@Composable
private fun AppNavRail(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(NAV_RAIL_WIDTH)
            .background(colors.surface)
            .statusBarsPadding()
            .padding(vertical = Spacing.md, horizontal = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(BRAND_SIZE)
                .background(colors.accentToday, RoundedCornerShape(Radii.control)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = BRAND_LETTER,
                style = typography.heading,
                color = colors.onAccent,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.lg))
        AppTab.entries.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            val pressedColor = rememberPressedColor(interaction)
            val background by animateColorAsState(
                targetValue = if (selected) colors.accentContainer else Color.Transparent,
                animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
                label = "railBackground",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) colors.accentToday else colors.onSurfaceVariant,
                animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
                label = "railContent",
            )
            val icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(tab.iconRes)
            val shape = RoundedCornerShape(Radii.control)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xs)
                    .clip(shape)
                    .background(background)
                    .background(pressedColor)
                    .selectable(
                        selected = selected,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(NAV_RAIL_ICON_SIZE),
                )
                Spacer(modifier = Modifier.height(Spacing.xxs))
                Text(
                    text = tab.label,
                    style = typography.caption,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* 窄屏底部导航: 悬浮圆角面板,选中项填充浅强调色 */
@Composable
private fun AppBottomBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.panel)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(Shadows.floating, shape, clip = false)
                .clip(shape)
                .background(colors.panel)
                .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                .padding(BOTTOM_BAR_INSET),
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

/* 单个导航项: 图标与标签上下排列,选中态由浅底与强调色共同表达 */
@Composable
private fun BottomTabItem(
    tab: AppTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val background by animateColorAsState(
        targetValue = if (selected) colors.accentContainer else Color.Transparent,
        animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
        label = "tabBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accentToday else colors.onSurfaceVariant,
        animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
        label = "tabContent",
    )
    val icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(tab.iconRes)
    val shape = RoundedCornerShape(Radii.control)
    Column(
        modifier = modifier
            .heightIn(min = TAB_MIN_HEIGHT)
            .clip(shape)
            .background(background)
            .background(pressedColor)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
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

/* 宽屏断点: 横向空间足够时改用左侧导航栏 */
private val WIDE_LAYOUT_MIN_WIDTH = 840.dp

/* 左侧导航栏宽度与品牌块 */
private val NAV_RAIL_WIDTH = 92.dp
private val NAV_RAIL_ICON_SIZE = 24.dp
private val BRAND_SIZE = 44.dp
private const val BRAND_LETTER = "S"

/* 底部导航项尺寸 */
private val TAB_MIN_HEIGHT = 56.dp
private val TAB_ICON_SIZE = 24.dp
private val BOTTOM_BAR_INSET = 4.dp
