package io.github.julardepick.scheduler.widget

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.domain.DayScheduleQuery
import io.github.julardepick.scheduler.domain.WeekMath
import java.time.Clock
import java.time.LocalDate

/* 组件展示的单个课次,时刻由 ScheduleClock 给出,课程名与地点按标识回查 */
data class WidgetEntry(
    val sessionId: String,
    val courseId: String,
    val name: String,
    val location: String,
    val colorKey: String,
    val startMinute: Int,
    val endMinute: Int,
)

/* 组件当天的三种状态: 数据未就绪、非学期内、学期内(当天可能无课) */
sealed interface WidgetState {
    data object Pending : WidgetState

    data class OutOfTerm(val date: LocalDate) : WidgetState

    data class Today(
        val date: LocalDate,
        val week: Int,
        val entries: List<WidgetEntry>,
    ) : WidgetState
}

/* 只读取数与今日课次计算,按日取数复用 DayScheduleQuery */
object WidgetData {

    /* 单次最多展示的课次条数 */
    const val MAX_ENTRIES: Int = 6

    /* 当天状态,数据未就绪与非学期内分别成态 */
    fun todayOf(
        data: AppData,
        loaded: Boolean,
        clock: Clock = Clock.systemDefaultZone(),
    ): WidgetState {
        if (!loaded) return WidgetState.Pending
        val date = WeekMath.today(clock)
        val schedule = DayScheduleQuery.of(data, data.activeTimetableId, date)
        if (!schedule.inTerm) return WidgetState.OutOfTerm(date)
        val week = schedule.week ?: return WidgetState.OutOfTerm(date)
        val entries = schedule.classes.map { item ->
            WidgetEntry(
                sessionId = item.session.id,
                courseId = item.course.id,
                name = item.course.displayName,
                location = item.session.location,
                colorKey = item.course.colorKey,
                startMinute = item.span.startMinute,
                endMinute = item.span.endMinute,
            )
        }
        return WidgetState.Today(date, week, entries)
    }

    /* 下一个尚未结束的课次,小尺寸只展示它 */
    fun nextOf(entries: List<WidgetEntry>, minuteOfDay: Int): WidgetEntry? =
        entries.firstOrNull { it.endMinute > minuteOfDay }

    /* 当前时刻在当天的分钟数 */
    fun minuteOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val time = clock.instant().atZone(clock.zone).toLocalTime()
        return time.hour * MINUTES_PER_HOUR + time.minute
    }

    private const val MINUTES_PER_HOUR: Int = 60
}
