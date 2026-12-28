package io.github.julardepick.scheduler.widget

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.domain.DayClass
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

/* 下一节课组件的状态: 未就绪、非学期内、学期内暂无后续课、找到即将上的课 */
sealed interface NextClassState {
    data object Pending : NextClassState

    data class OutOfTerm(val date: LocalDate) : NextClassState

    data class Empty(val date: LocalDate) : NextClassState

    data class Upcoming(
        val today: LocalDate,
        val date: LocalDate,
        val week: Int,
        val entry: WidgetEntry,
        val inProgress: Boolean,
    ) : NextClassState
}

/* 本周概览里单日的课次数量与首节课摘要 */
data class WeekDaySummary(
    val date: LocalDate,
    val weekday: Int,
    val count: Int,
    val firstCourseName: String? = null,
    val firstStartMinute: Int? = null,
)

/* 本周概览组件的状态 */
sealed interface WeekOverviewState {
    data object Pending : WeekOverviewState

    data class OutOfTerm(val date: LocalDate) : WeekOverviewState

    data class Overview(
        val today: LocalDate,
        val week: Int,
        val startDate: LocalDate,
        val endDate: LocalDate,
        val days: List<WeekDaySummary>,
    ) : WeekOverviewState {
        val totalClasses: Int
            get() = days.sumOf { it.count }
    }
}

/* 只读取数与今日课次计算,按日取数复用 DayScheduleQuery */
object WidgetData {

    /* 单次最多展示的课次条数 */
    const val MAX_ENTRIES: Int = 6

    /* 查找下一节课时向前覆盖的天数,足够跨过单双周与短假 */
    const val NEXT_CLASS_LOOKAHEAD_DAYS: Int = 29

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
        val entries = schedule.classes.map { item -> entryOf(item) }
        return WidgetState.Today(date, week, entries)
    }

    /* 下一个尚未结束的课次,小尺寸只展示它 */
    fun nextOf(entries: List<WidgetEntry>, minuteOfDay: Int): WidgetEntry? =
        entries.firstOrNull { it.endMinute > minuteOfDay }

    /*
     * 下一节课: 先看当天剩余课次,再逐日向前查找,所有日期都经 DayScheduleQuery 解析,
     * 因而与网格、今日页共享调课停课与节次时间口径。
     */
    fun nextClassOf(
        data: AppData,
        loaded: Boolean,
        clock: Clock = Clock.systemDefaultZone(),
    ): NextClassState {
        if (!loaded) return NextClassState.Pending
        val today = WeekMath.today(clock)
        if (data.timetables.isEmpty()) return NextClassState.OutOfTerm(today)
        val minute = minuteOfDay(clock)
        var anyInTerm = false
        var offset = 0
        while (offset <= NEXT_CLASS_LOOKAHEAD_DAYS) {
            val date = today.plusDays(offset.toLong())
            val schedule = DayScheduleQuery.of(data, data.activeTimetableId, date)
            if (schedule.inTerm) {
                anyInTerm = true
                val week = schedule.week
                if (week != null) {
                    val entries = schedule.classes.map { item -> entryOf(item) }
                    val next = if (offset == 0) {
                        entries.firstOrNull { it.endMinute > minute }
                    } else {
                        entries.firstOrNull()
                    }
                    if (next != null) {
                        return NextClassState.Upcoming(
                            today = today,
                            date = date,
                            week = week,
                            entry = next,
                            inProgress = offset == 0 && minute >= next.startMinute,
                        )
                    }
                }
            }
            offset++
        }
        return if (anyInTerm) NextClassState.Empty(today) else NextClassState.OutOfTerm(today)
    }

    /* 本周概览: 当前周一到周日的每日课次数量与首节摘要,非学期内不展开 */
    fun weekOverviewOf(
        data: AppData,
        loaded: Boolean,
        clock: Clock = Clock.systemDefaultZone(),
    ): WeekOverviewState {
        if (!loaded) return WeekOverviewState.Pending
        val today = WeekMath.today(clock)
        val timetable = activeTimetableOf(data) ?: return WeekOverviewState.OutOfTerm(today)
        val week = WeekMath.weekOf(timetable, today)
        if (!WeekMath.isWeekInRange(timetable, week)) return WeekOverviewState.OutOfTerm(today)
        val start = WeekMath.startOfWeek(today)
        val days = (0 until DAYS_PER_WEEK).map { index ->
            val date = start.plusDays(index.toLong())
            val schedule = DayScheduleQuery.of(data, timetable.id, date)
            val first = schedule.classes.firstOrNull()
            WeekDaySummary(
                date = date,
                weekday = index + 1,
                count = schedule.classes.size,
                firstCourseName = first?.course?.displayName,
                firstStartMinute = first?.span?.startMinute,
            )
        }
        return WeekOverviewState.Overview(
            today = today,
            week = week,
            startDate = start,
            endDate = start.plusDays((DAYS_PER_WEEK - 1).toLong()),
            days = days,
        )
    }

    /* 当前时刻在当天的分钟数 */
    fun minuteOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val time = clock.instant().atZone(clock.zone).toLocalTime()
        return time.hour * MINUTES_PER_HOUR + time.minute
    }

    /* 取当前课表,没有有效标识时回落到首张课表 */
    fun activeTimetableOf(data: AppData): Timetable? =
        data.timetables.firstOrNull { it.id == data.activeTimetableId }
            ?: data.timetables.firstOrNull()

    /* 按日课次转为组件条目,展示名、配色键与时刻口径保持一致 */
    private fun entryOf(item: DayClass): WidgetEntry = WidgetEntry(
        sessionId = item.session.id,
        courseId = item.course.id,
        name = item.course.displayName,
        location = item.session.location,
        colorKey = item.course.colorKey,
        startMinute = item.span.startMinute,
        endMinute = item.span.endMinute,
    )

    private const val MINUTES_PER_HOUR: Int = 60

    private const val DAYS_PER_WEEK: Int = 7
}
