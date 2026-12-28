package io.github.julardepick.scheduler.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.julardepick.scheduler.R
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.AppDeepLink
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.Clock

/* 下一节课组件,复用按日课次解析,整体点击进入今日页并定位到该课次 */
class NextClassWidget : GlanceAppWidget() {

    /* 三档尺寸: 单行紧凑、标准卡片与带周次日期说明的卡片 */
    override val sizeMode: SizeMode = SizeMode.Responsive(WIDGET_SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = repositoryOf(context)
        provideContent {
            val data by repository.data.collectAsState()
            val loadResult by repository.loadResult.collectAsState()
            val state = remember(data, loadResult) {
                WidgetData.nextClassOf(data, loadResult != null, Clock.systemDefaultZone())
            }
            NextClassContent(state = state)
        }
    }

    companion object {

        /* 已放置的组件立即重算,未放置时不唤醒进程 */
        fun refresh(context: Context) =
            refreshAppWidgets(context, NextClassWidgetReceiver::class.java)
    }
}

/* 组件广播接收器,日期、时间、时区与开机变化只触发重算,不改动数据 */
class NextClassWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) NextClassWidget.refresh(context)
    }
}

@Composable
private fun NextClassContent(state: NextClassState) {
    GlanceTheme(colors = WidgetPalette.theme) {
        val colors = GlanceTheme.colors
        val context = LocalContext.current
        val size = LocalSize.current
        val launch = when (state) {
            is NextClassState.Upcoming -> widgetLaunchIntent(
                context = context,
                tab = AppDeepLink.TAB_TODAY,
                sessionId = state.entry.sessionId,
                epochDay = state.date.toEpochDay(),
            )
            else -> widgetLaunchIntent(context, AppDeepLink.TAB_TODAY)
        }
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(Radii.panel)
                .clickable(actionStartActivity(launch))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            if (size.height < COMPACT_MAX_HEIGHT) {
                CompactContent(state = state, context = context)
            } else {
                when (state) {
                    is NextClassState.Pending -> WidgetHintBox(context.getString(R.string.widget_pending))
                    is NextClassState.OutOfTerm -> WidgetHintBox(context.getString(R.string.widget_out_of_term))
                    is NextClassState.Empty -> WidgetHintBox(context.getString(R.string.widget_next_empty))
                    is NextClassState.Upcoming -> UpcomingContent(state = state, context = context)
                }
            }
        }
    }
}

/* 小尺寸只显示课程名与时间地点 */
@Composable
private fun CompactContent(state: NextClassState, context: Context) {
    when (state) {
        is NextClassState.Pending -> WidgetHintText(context.getString(R.string.widget_pending))
        is NextClassState.OutOfTerm -> WidgetHintText(context.getString(R.string.widget_out_of_term))
        is NextClassState.Empty -> WidgetHintText(context.getString(R.string.widget_next_empty))
        is NextClassState.Upcoming -> WidgetCourseRow(state.entry)
    }
}

@Composable
private fun UpcomingContent(state: NextClassState.Upcoming, context: Context) {
    val colors = GlanceTheme.colors
    Text(
        text = context.getString(
            if (state.inProgress) R.string.widget_next_in_progress else R.string.widget_next_upcoming,
        ),
        style = TextStyle(
            color = colors.primary,
            fontSize = WIDGET_HEADER_TEXT,
            fontWeight = FontWeight.Medium,
        ),
        maxLines = 1,
    )
    Text(
        text = nextDateLine(context, state),
        modifier = GlanceModifier.padding(top = Spacing.xxs, bottom = Spacing.xs),
        style = TextStyle(color = colors.onSurfaceVariant, fontSize = WIDGET_BODY_TEXT),
        maxLines = 1,
    )
    WidgetCourseRow(state.entry)
}

/* 课程日期按今天、明天或月日展示,后接所属周次 */
private fun nextDateLine(context: Context, state: NextClassState.Upcoming): String {
    val weekday = TimeFormat.weekDay(state.date)
    val dayLabel = when (state.date) {
        state.today -> context.getString(R.string.widget_next_today, weekday)
        state.today.plusDays(1) -> context.getString(R.string.widget_next_tomorrow, weekday)
        else -> context.getString(
            R.string.widget_next_date,
            TimeFormat.monthDay(state.date),
            weekday,
        )
    }
    return dayLabel + " · " + context.getString(R.string.widget_next_week, state.week)
}

private val WIDGET_SIZES: Set<DpSize> = setOf(
    DpSize(110.dp, 40.dp),
    DpSize(240.dp, 100.dp),
    DpSize(240.dp, 170.dp),
)

private val COMPACT_MAX_HEIGHT = 80.dp
