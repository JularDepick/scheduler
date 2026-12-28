package io.github.julardepick.scheduler.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import io.github.julardepick.scheduler.R
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.AppDeepLink
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.Clock
import java.time.LocalDate

/* 本周概览组件,按当前周逐日汇总课次,整体点击进入课表页并定位到本周 */
class WeekOverviewWidget : GlanceAppWidget() {

    /* 三档尺寸: 计数条、逐日清单与带首节摘要的展开清单 */
    override val sizeMode: SizeMode = SizeMode.Responsive(WIDGET_SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = repositoryOf(context)
        provideContent {
            val data by repository.data.collectAsState()
            val loadResult by repository.loadResult.collectAsState()
            val state = remember(data, loadResult) {
                WidgetData.weekOverviewOf(data, loadResult != null, Clock.systemDefaultZone())
            }
            WeekOverviewContent(state = state)
        }
    }

    companion object {

        /* 已放置的组件立即重算,未放置时不唤醒进程 */
        fun refresh(context: Context) =
            refreshAppWidgets(context, WeekOverviewWidgetReceiver::class.java)
    }
}

/* 组件广播接收器,日期、时间、时区与开机变化只触发重算,不改动数据 */
class WeekOverviewWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = WeekOverviewWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) WeekOverviewWidget.refresh(context)
    }
}

@Composable
private fun WeekOverviewContent(state: WeekOverviewState) {
    GlanceTheme(colors = WidgetPalette.theme) {
        val colors = GlanceTheme.colors
        val context = LocalContext.current
        val size = LocalSize.current
        val launch = when (state) {
            is WeekOverviewState.Overview -> widgetLaunchIntent(
                context = context,
                tab = AppDeepLink.TAB_TIMETABLE,
                week = state.week,
            )
            else -> widgetLaunchIntent(context, AppDeepLink.TAB_TIMETABLE)
        }
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(Radii.panel)
                .clickable(actionStartActivity(launch))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            when (state) {
                is WeekOverviewState.Pending -> WidgetHintBox(context.getString(R.string.widget_pending))
                is WeekOverviewState.OutOfTerm -> WidgetHintBox(context.getString(R.string.widget_out_of_term))
                is WeekOverviewState.Overview -> OverviewContent(
                    state = state,
                    height = size.height,
                    context = context,
                )
            }
        }
    }
}

@Composable
private fun OverviewContent(
    state: WeekOverviewState.Overview,
    height: Dp,
    context: Context,
) {
    val colors = GlanceTheme.colors
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(bottom = Spacing.xs),
    ) {
        Text(
            text = context.getString(R.string.widget_week_title, state.week),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                color = colors.onSurface,
                fontSize = WIDGET_TITLE_TEXT,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Text(
            text = if (state.totalClasses == 0) {
                context.getString(R.string.widget_week_empty)
            } else {
                context.getString(R.string.widget_week_total, state.totalClasses)
            },
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                color = colors.onSurfaceVariant,
                fontSize = WIDGET_HEADER_TEXT,
                textAlign = TextAlign.End,
            ),
            maxLines = 1,
        )
    }
    when {
        height < COMPACT_MAX_HEIGHT -> WeekStrip(state = state, context = context)
        else -> {
            val tall = height >= TALL_MIN_HEIGHT
            state.days.forEach { day ->
                WeekDayRow(day = day, today = state.today, tall = tall, context = context)
            }
        }
    }
}

/* 紧凑尺寸用七列展示星期与当日课次数量,今天以强调色底标出 */
@Composable
private fun WeekStrip(state: WeekOverviewState.Overview, context: Context) {
    val colors = GlanceTheme.colors
    val names = context.resources.getStringArray(R.array.weekday_short_names)
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        state.days.forEachIndexed { index, day ->
            val isToday = day.date == state.today
            val cellModifier = if (isToday) {
                GlanceModifier.defaultWeight()
                    .background(colors.primaryContainer)
                    .cornerRadius(Radii.control)
                    .padding(vertical = Spacing.xxs)
            } else {
                GlanceModifier.defaultWeight().padding(vertical = Spacing.xxs)
            }
            Column(modifier = cellModifier) {
                Text(
                    text = names.getOrElse(index) { day.weekday.toString() },
                    modifier = GlanceModifier.fillMaxWidth(),
                    style = TextStyle(
                        color = if (isToday) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        fontSize = WIDGET_BODY_TEXT,
                        fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = if (day.count > 0) {
                        day.count.toString()
                    } else {
                        context.getString(R.string.widget_week_no_class_short)
                    },
                    modifier = GlanceModifier.fillMaxWidth().padding(top = Spacing.xxs),
                    style = TextStyle(
                        color = if (isToday) colors.onPrimaryContainer else colors.onSurface,
                        fontSize = WIDGET_TITLE_TEXT,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/* 逐日行展示星期与节数,展开档再补充首节课程名与开始时间 */
@Composable
private fun WeekDayRow(
    day: WeekDaySummary,
    today: LocalDate,
    tall: Boolean,
    context: Context,
) {
    val colors = GlanceTheme.colors
    val isToday = day.date == today
    val names = context.resources.getStringArray(R.array.weekday_short_names)
    val weekday = names.getOrElse(day.weekday - 1) { day.weekday.toString() }
    val countText = if (day.count > 0) {
        context.getString(R.string.widget_week_day_count, day.count)
    } else {
        context.getString(R.string.widget_week_no_class)
    }
    val rowModifier = if (isToday) {
        GlanceModifier.fillMaxWidth()
            .padding(bottom = Spacing.xxs)
            .background(colors.primaryContainer)
            .cornerRadius(Radii.control)
            .padding(horizontal = Spacing.xs)
    } else {
        GlanceModifier.fillMaxWidth()
            .padding(bottom = Spacing.xxs)
            .padding(horizontal = Spacing.xs)
    }
    Column(modifier = rowModifier) {
        Text(
            text = context.getString(R.string.widget_week_day_title, weekday, countText),
            style = TextStyle(
                color = if (isToday) colors.onPrimaryContainer else colors.onSurface,
                fontSize = WIDGET_BODY_TEXT,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
            ),
            maxLines = 1,
        )
        val course = day.firstCourseName
        val start = day.firstStartMinute
        if (tall && !course.isNullOrBlank() && start != null) {
            Text(
                text = context.getString(
                    R.string.widget_week_day_first,
                    course,
                    TimeFormat.clock(start),
                ),
                style = TextStyle(
                    color = if (isToday) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    fontSize = WIDGET_BODY_TEXT,
                ),
                maxLines = 1,
            )
        }
    }
}

private val WIDGET_SIZES: Set<DpSize> = setOf(
    DpSize(240.dp, 100.dp),
    DpSize(240.dp, 170.dp),
    DpSize(240.dp, 290.dp),
)

private val COMPACT_MAX_HEIGHT = 150.dp
private val TALL_MIN_HEIGHT = 230.dp
