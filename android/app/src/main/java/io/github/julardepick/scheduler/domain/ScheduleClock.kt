package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable

/* 课次在某一日的起止时刻,取时结果统一经由本类型 */
data class ClockSpan(
    val sessionId: String,
    val courseId: String,
    val epochDay: Long,
    val week: Int,
    val weekday: Int,
    val startMinute: Int,
    val endMinute: Int,
    /* 是否来自课次级时间覆盖 */
    val overridden: Boolean,
) {
    val durationMinutes: Int
        get() = endMinute - startMinute
}

/*
 * 统一取时入口: 先看课次级时间覆盖,再按课表节次表取时间,两处逻辑只此一份;
 * 组件与提醒只能调用本对象,不得自行按节次表或覆盖字段各算一套。
 */
object ScheduleClock {

    /* 某课次在指定日期的时刻,该日星期不符或不在生效周次时为空 */
    fun spanOf(timetable: Timetable, session: Session, epochDay: Long): ClockSpan? {
        val offset = epochDay - timetable.startEpochDay
        val weekday = Math.floorMod(offset, WEEK_DAYS).toInt() + 1
        if (weekday != session.weekday) return null
        val week = Math.floorDiv(offset, WEEK_DAYS).toInt() + 1
        if (!session.weeks.contains(week)) return null
        return spanOf(timetable, session, epochDay, week)
    }

    /* 某课次在某周的时刻,该周不生效时为空 */
    fun spanOf(timetable: Timetable, session: Session, week: Int): ClockSpan? {
        if (!session.weeks.contains(week)) return null
        val epochDay = WeekMath.dateOf(week, session.weekday, timetable.startEpochDay).toEpochDay()
        return spanOf(timetable, session, epochDay, week)
    }

    /* 某周全部生效课次的时刻,按日期与起始时刻排序 */
    fun spansOfWeek(timetable: Timetable, sessions: Collection<Session>, week: Int): List<ClockSpan> =
        sessions.mapNotNull { spanOf(timetable, it, week) }
            .sortedWith(compareBy({ it.epochDay }, { it.startMinute }, { it.sessionId }))

    /* 某日全部生效课次的时刻,按起始时刻排序 */
    fun spansOfDay(timetable: Timetable, sessions: Collection<Session>, epochDay: Long): List<ClockSpan> =
        sessions.mapNotNull { spanOf(timetable, it, epochDay) }
            .sortedWith(compareBy({ it.startMinute }, { it.endMinute }, { it.sessionId }))

    /* 课次的起止分钟数,覆盖优先,节次缺失时为空 */
    fun clockRangeOf(timetable: Timetable, session: Session): ClockRange? =
        session.timeOverride?.takeIf { it.isValid } ?: sectionRange(timetable, session)

    private fun spanOf(
        timetable: Timetable,
        session: Session,
        epochDay: Long,
        week: Int,
    ): ClockSpan? {
        val range = clockRangeOf(timetable, session) ?: return null
        return ClockSpan(
            sessionId = session.id,
            courseId = session.courseId,
            epochDay = epochDay,
            week = week,
            weekday = session.weekday,
            startMinute = range.startMinute,
            endMinute = range.endMinute,
            overridden = session.timeOverride?.isValid == true,
        )
    }

    /* 按起止节次在节次表中取时间;起节次缺失时为空,止节次缺失时回落到起节次 */
    private fun sectionRange(timetable: Timetable, session: Session): ClockRange? {
        val start = timetable.sections.firstOrNull { it.index == session.startSection } ?: return null
        val end = timetable.sections.firstOrNull { it.index == session.endSection } ?: start
        return ClockRange(start.startMinute, maxOf(end.endMinute, start.endMinute))
    }

    private const val WEEK_DAYS: Long = 7L
}
