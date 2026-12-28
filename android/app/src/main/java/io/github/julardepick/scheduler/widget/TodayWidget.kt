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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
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

/* 今日课程组件,数据只读仓库快照,整体点击进入今日页 */
class TodayWidget : GlanceAppWidget() {

    /* 四档尺寸各生成一份视图,由系统按可用空间挑选最近的一档 */
    override val sizeMode: SizeMode = SizeMode.Responsive(WIDGET_SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = repositoryOf(context)
        provideContent {
            val data by repository.data.collectAsState()
            val loadResult by repository.loadResult.collectAsState()
            val state = remember(data, loadResult) {
                WidgetData.todayOf(data, loadResult != null, Clock.systemDefaultZone())
            }
            val minuteOfDay = WidgetData.minuteOfDay()
            TodayWidgetContent(state = state, minuteOfDay = minuteOfDay)
        }
    }

    companion object {

        /* 已放置的组件立即重算,未放置时不唤醒进程 */
        fun refresh(context: Context) =
            refreshAppWidgets(context, TodayWidgetReceiver::class.java)
    }
}

/* 组件广播接收器,日期、时间、时区与开机变化只触发重算,不改动数据 */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) TodayWidget.refresh(context)
    }
}

@Composable
private fun TodayWidgetContent(state: WidgetState, minuteOfDay: Int) {
    GlanceTheme(colors = WidgetPalette.theme) {
        val colors = GlanceTheme.colors
        val context = LocalContext.current
        val size = LocalSize.current
        val compact = size.height < COMPACT_MAX_HEIGHT
        val launch = widgetLaunchIntent(context, AppDeepLink.TAB_TODAY)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(Radii.panel)
                .clickable(actionStartActivity(launch))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            if (compact) {
                CompactContent(state = state, minuteOfDay = minuteOfDay, context = context)
            } else {
                val date = dateOf(state)
                if (date != null) {
                    Text(
                        text = TimeFormat.date(date) + " " + TimeFormat.weekDay(date),
                        modifier = GlanceModifier.padding(bottom = Spacing.xs),
                        style = TextStyle(
                            color = colors.onSurface,
                            fontSize = WIDGET_HEADER_TEXT,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
                when (state) {
                    is WidgetState.Pending -> WidgetHintBox(context.getString(R.string.widget_pending))
                    is WidgetState.OutOfTerm -> WidgetHintBox(context.getString(R.string.widget_out_of_term))
                    is WidgetState.Today -> {
                        val limit = rowLimitOf(size.height)
                        if (state.entries.isEmpty()) {
                            WidgetHintBox(context.getString(R.string.widget_today_no_class))
                        } else {
                            state.entries.take(limit).forEach { entry ->
                                WidgetCourseRow(
                                    entry = entry,
                                    modifier = GlanceModifier.padding(bottom = Spacing.xxs),
                                )
                            }
                            val rest = state.entries.size - limit
                            if (rest > 0) {
                                Text(
                                    text = context.getString(R.string.widget_today_more, rest),
                                    modifier = GlanceModifier.padding(top = Spacing.xxs),
                                    style = TextStyle(
                                        color = colors.onSurfaceVariant,
                                        fontSize = WIDGET_BODY_TEXT,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* 小尺寸只显示下一节课的课程名、时间与地点 */
@Composable
private fun CompactContent(state: WidgetState, minuteOfDay: Int, context: Context) {
    when (state) {
        is WidgetState.Pending -> WidgetHintText(context.getString(R.string.widget_pending))
        is WidgetState.OutOfTerm -> WidgetHintText(context.getString(R.string.widget_out_of_term))
        is WidgetState.Today -> {
            val next = WidgetData.nextOf(state.entries, minuteOfDay)
            when {
                state.entries.isEmpty() -> WidgetHintText(context.getString(R.string.widget_today_no_class))
                next == null -> WidgetHintText(context.getString(R.string.widget_today_finished))
                else -> WidgetCourseRow(next)
            }
        }
    }
}

private fun dateOf(state: WidgetState): java.time.LocalDate? = when (state) {
    is WidgetState.Pending -> null
    is WidgetState.OutOfTerm -> state.date
    is WidgetState.Today -> state.date
}

/* 响应式尺寸: 一行只看下一节,列表档随高度递增到最多六条 */
private val WIDGET_SIZES: Set<DpSize> = setOf(
    DpSize(110.dp, 40.dp),
    DpSize(240.dp, 100.dp),
    DpSize(240.dp, 170.dp),
    DpSize(240.dp, 290.dp),
)

/* 低于该高度只显示下一节课 */
private val COMPACT_MAX_HEIGHT = 80.dp

/* 列表档的高度门槛与条数 */
private val MEDIUM_MIN_HEIGHT = 150.dp
private val LARGE_MIN_HEIGHT = 230.dp
private const val MEDIUM_ROWS: Int = 2
private const val LARGE_ROWS: Int = 3

/* 列表档按可用高度取条数,最高一档封顶为 WidgetData.MAX_ENTRIES */
private fun rowLimitOf(height: Dp): Int = when {
    height < MEDIUM_MIN_HEIGHT -> MEDIUM_ROWS
    height < LARGE_MIN_HEIGHT -> LARGE_ROWS
    else -> WidgetData.MAX_ENTRIES
}
