package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import java.time.LocalDate

/* 某一天的单个课次展示项,时刻由 ScheduleClock 给出 */
data class DayClass(
    val session: Session,
    val course: Course,
    val span: ClockSpan,
)

/* 某一天的课程视图: 日期、周次、是否在学期内与课次列表 */
data class DaySchedule(
    val date: LocalDate,
    /* 所属周次,不在学期内时仍给出实际周次 */
    val week: Int?,
    val inTerm: Boolean,
    val timetable: Timetable?,
    val classes: List<DayClass>,
)

/* 今日与组件共用的按日取数入口,周次与时刻一律经 WeekMath 与 ScheduleClock 求得 */
object DayScheduleQuery {

    fun of(
        data: AppData,
        timetableId: String? = data.activeTimetableId,
        date: LocalDate,
    ): DaySchedule {
        val timetable = data.timetables.firstOrNull { it.id == timetableId }
            ?: data.timetables.firstOrNull()
            ?: return DaySchedule(date, null, false, null, emptyList())
        val week = WeekMath.weekOf(timetable, date)
        if (!WeekMath.isWeekInRange(timetable, week)) {
            return DaySchedule(date, week, false, timetable, emptyList())
        }
        val courses = data.courses
            .filter { it.timetableId == timetable.id }
            .associateBy { it.id }
        val sessions = data.sessions.filter { it.courseId in courses && it.weeks.contains(week) }
        val sessionsById = sessions.associateBy { it.id }
        val classes = ScheduleClock.spansOfDay(timetable, sessions, date.toEpochDay()).mapNotNull { span ->
            val session = sessionsById[span.sessionId] ?: return@mapNotNull null
            val course = courses[span.courseId] ?: return@mapNotNull null
            DayClass(session = session, course = course, span = span)
        }
        return DaySchedule(date, week, true, timetable, classes)
    }
}
