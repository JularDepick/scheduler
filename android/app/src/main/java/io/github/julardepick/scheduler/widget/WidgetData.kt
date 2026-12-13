package io.github.julardepick.scheduler.widget

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.domain.ScheduleClock
import io.github.julardepick.scheduler.domain.TimetableQuery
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

/* 只读取数与今日课次计算,周次与时刻一律经 WeekMath 与 ScheduleClock 求得 */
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
        val timetable = activeTimetable(data) ?: return WidgetState.OutOfTerm(date)
        val week = WeekMath.weekOf(timetable, date)
        if (!WeekMath.isWeekInRange(timetable, week)) return WidgetState.OutOfTerm(date)
        return WidgetState.Today(date, week, entriesOf(data, timetable, week, date))
    }

    /* 下一个尚未结束的课次,小尺寸只展示它 */
    fun nextOf(entries: List<WidgetEntry>, minuteOfDay: Int): WidgetEntry? =
        entries.firstOrNull { it.endMinute > minuteOfDay }

    /* 当前时刻在当天的分钟数 */
    fun minuteOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val time = clock.instant().atZone(clock.zone).toLocalTime()
        return time.hour * MINUTES_PER_HOUR + time.minute
    }

    private fun activeTimetable(data: AppData): Timetable? =
        data.timetables.firstOrNull { it.id == data.activeTimetableId } ?: data.timetables.firstOrNull()

    /* 当天课次按起始时刻排序,课程已删除的课次不出现在组件里 */
    private fun entriesOf(
        data: AppData,
        timetable: Timetable,
        week: Int,
        date: LocalDate,
    ): List<WidgetEntry> {
        val sessions = TimetableQuery.sessionsOfWeek(data, timetable.id, week)
        val sessionsById = sessions.associateBy { it.id }
        val coursesById = TimetableQuery.coursesOf(data, timetable.id).associateBy { it.id }
        return ScheduleClock.spansOfDay(timetable, sessions, date.toEpochDay()).mapNotNull { span ->
            val session = sessionsById[span.sessionId] ?: return@mapNotNull null
            val course = coursesById[span.courseId] ?: return@mapNotNull null
            WidgetEntry(
                sessionId = span.sessionId,
                courseId = course.id,
                name = course.displayName,
                location = session.location,
                colorKey = course.colorKey,
                startMinute = span.startMinute,
                endMinute = span.endMinute,
            )
        }
    }

    private const val MINUTES_PER_HOUR: Int = 60
}
