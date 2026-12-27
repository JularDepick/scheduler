package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import java.time.LocalDate

/* 某一天的单个课次展示项,时刻由 ScheduleClock 给出 */
data class DayClass(
    val session: Session,
    val course: Course,
    val span: ClockSpan,
    /* 当日存在日期级调课记录时非空,停课项不会出现在列表中 */
    val adjustment: SessionAdjustment? = null,
) {
    val adjusted: Boolean
        get() = adjustment != null

    /* 从其他日期调入当日 */
    val movedIn: Boolean
        get() = adjustment?.let {
            it.kind == AdjustmentKind.RESCHEDULE &&
                it.targetEpochDay != null &&
                it.targetEpochDay != it.originalEpochDay
        } == true
}

/* 某一天的课程视图: 日期、周次、是否在学期内与课次列表 */
data class DaySchedule(
    val date: LocalDate,
    /* 所属周次,不在学期内时仍给出实际周次 */
    val week: Int?,
    val inTerm: Boolean,
    val timetable: Timetable?,
    val classes: List<DayClass>,
)

/* 今日与组件共用的按日取数入口,周次与时刻一律经 WeekMath、AdjustmentResolver 与 ScheduleClock 求得 */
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
        val sessionsById = data.sessions
            .filter { it.courseId in courses }
            .associateBy { it.id }
        val adjustments = AdjustmentResolver.activeOf(data, timetable.id)
        val adjustmentIndex = AdjustmentResolver.indexOf(adjustments)
        val epochDay = date.toEpochDay()
        val classes = mutableListOf<DayClass>()

        /* 当日正常生效的课次,再叠加原日期上的调课/停课 */
        sessionsById.values.forEach { session ->
            if (!session.weeks.contains(week)) return@forEach
            val adjustment = adjustmentIndex[session.id to epochDay]
            if (adjustment != null) {
                if (adjustment.kind == AdjustmentKind.CANCEL) return@forEach
                if (adjustment.targetEpochDay != epochDay) return@forEach
            }
            val span = if (adjustment != null) {
                ScheduleClock.adjustedSpan(timetable, session, epochDay, adjustment)
            } else {
                ScheduleClock.spanOf(timetable, session, epochDay)
            } ?: return@forEach
            val course = courses[span.courseId] ?: return@forEach
            classes += DayClass(session = session, course = course, span = span, adjustment = adjustment)
        }

        /* 从其他日期调入当日的课次 */
        AdjustmentResolver.movedInOn(adjustments, epochDay).forEach { adjustment ->
            val session = sessionsById[adjustment.sessionId] ?: return@forEach
            val course = courses[session.courseId] ?: return@forEach
            val span = ScheduleClock.adjustedSpan(timetable, session, epochDay, adjustment) ?: return@forEach
            classes += DayClass(session = session, course = course, span = span, adjustment = adjustment)
        }

        val ordered = classes.sortedWith(
            compareBy({ it.span.startMinute }, { it.span.endMinute }, { it.session.id }),
        )
        return DaySchedule(date, week, true, timetable, ordered)
    }
}
