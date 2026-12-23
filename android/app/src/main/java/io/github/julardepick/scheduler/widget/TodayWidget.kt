package io.github.julardepick.scheduler.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.julardepick.scheduler.MainActivity
import io.github.julardepick.scheduler.SchedulerApplication
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.Clock
import java.time.LocalDate

/* 今日课程组件,数据只读仓库快照,整体点击进入应用 */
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
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val intent = Intent(context, TodayWidgetReceiver::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            context.sendBroadcast(intent)
        }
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

private fun repositoryOf(context: Context): SchedulerRepository =
    (context.applicationContext as SchedulerApplication).container.repository

@Composable
private fun TodayWidgetContent(state: WidgetState, minuteOfDay: Int) {
    GlanceTheme(colors = WidgetPalette.theme) {
        val colors = GlanceTheme.colors
        val size = LocalSize.current
        val compact = size.height < COMPACT_MAX_HEIGHT
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(Radii.panel)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            if (compact) {
                CompactContent(state = state, minuteOfDay = minuteOfDay)
            } else {
                val date = dateOf(state)
                if (date != null) {
                    Text(
                        text = TimeFormat.date(date) + " " + TimeFormat.weekDay(date),
                        modifier = GlanceModifier.padding(bottom = Spacing.xs),
                        style = TextStyle(
                            color = colors.onSurface,
                            fontSize = HEADER_TEXT,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
                when (state) {
                    is WidgetState.Pending -> HintBox("数据未就绪")
                    is WidgetState.OutOfTerm -> HintBox("当前不在学期内")
                    is WidgetState.Today -> {
                        val limit = rowLimitOf(size.height)
                        if (state.entries.isEmpty()) {
                            HintBox("今日无课")
                        } else {
                            state.entries.take(limit).forEach { entry -> CourseRow(entry) }
                            val rest = state.entries.size - limit
                            if (rest > 0) {
                                Text(
                                    text = "还有 " + rest + " 节",
                                    modifier = GlanceModifier.padding(top = Spacing.xxs),
                                    style = TextStyle(
                                        color = colors.onSurfaceVariant,
                                        fontSize = BODY_TEXT,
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
private fun ColumnScope.CompactContent(state: WidgetState, minuteOfDay: Int) {
    when (state) {
        is WidgetState.Pending -> HintText("数据未就绪")
        is WidgetState.OutOfTerm -> HintText("当前不在学期内")
        is WidgetState.Today -> {
            val next = WidgetData.nextOf(state.entries, minuteOfDay)
            when {
                state.entries.isEmpty() -> HintText("今日无课")
                next == null -> HintText("今日课程已结束")
                else -> CourseRow(next)
            }
        }
    }
}

/* 单条课次,底色取课程色,文字取该配色的内容色 */
@Composable
private fun ColumnScope.CourseRow(entry: WidgetEntry) {
    val palette = WidgetPalette.course(entry.colorKey)
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(bottom = Spacing.xxs),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(palette.container)
                .cornerRadius(Radii.control)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            Text(
                text = entry.name,
                style = TextStyle(
                    color = palette.content,
                    fontSize = TITLE_TEXT,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Text(
                text = subtitleOf(entry),
                style = TextStyle(color = palette.content, fontSize = BODY_TEXT),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ColumnScope.HintBox(text: String) {
    Box(
        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
        contentAlignment = Alignment.Center,
    ) {
        HintText(text)
    }
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        style = TextStyle(
            color = GlanceTheme.colors.onSurfaceVariant,
            fontSize = BODY_TEXT,
        ),
        maxLines = 2,
    )
}

private fun dateOf(state: WidgetState): LocalDate? = when (state) {
    is WidgetState.Pending -> null
    is WidgetState.OutOfTerm -> state.date
    is WidgetState.Today -> state.date
}

private fun subtitleOf(entry: WidgetEntry): String {
    val time = TimeFormat.clockRange(entry.startMinute, entry.endMinute)
    return if (entry.location.isBlank()) time else time + " · " + entry.location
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

private val HEADER_TEXT = 12.sp
private val TITLE_TEXT = 14.sp
private val BODY_TEXT = 12.sp

/* 不改变数据来源,只触发重算的系统广播 */
private val REFRESH_ACTIONS: Set<String> = setOf(
    Intent.ACTION_DATE_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
)
