package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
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
    /* 是否来自课次级时间覆盖或调课时间 */
    val overridden: Boolean,
    /* 生效节次区间,日期级调课后可能与课次原节次不同 */
    val startSection: Int = 0,
    val endSection: Int = 0,
    /* 来自日期级调课记录时非空;停课不会生成时刻 */
    val adjustmentId: String? = null,
) {
    val durationMinutes: Int
        get() = endMinute - startMinute

    val adjusted: Boolean
        get() = adjustmentId != null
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

    /* 调课生效日的时刻: 日期与节次由记录给出,时间覆盖优先于节次表 */
    fun adjustedSpan(
        timetable: Timetable,
        session: Session,
        epochDay: Long,
        adjustment: SessionAdjustment,
    ): ClockSpan? {
        val offset = epochDay - timetable.startEpochDay
        val weekday = Math.floorMod(offset, WEEK_DAYS).toInt() + 1
        val week = Math.floorDiv(offset, WEEK_DAYS).toInt() + 1
        val sections = resolvedSections(session, adjustment)
        val range = adjustedRange(timetable, session, sections.first, sections.second, adjustment) ?: return null
        return ClockSpan(
            sessionId = session.id,
            courseId = session.courseId,
            epochDay = epochDay,
            week = week,
            weekday = weekday,
            startMinute = range.startMinute,
            endMinute = range.endMinute,
            overridden = adjustment.targetRange != null || session.timeOverride?.isValid == true,
            startSection = sections.first,
            endSection = sections.second,
            adjustmentId = adjustment.id,
        )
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
        val startSection = session.startSection.coerceAtLeast(1)
        val endSection = maxOf(session.endSection, startSection)
        return ClockSpan(
            sessionId = session.id,
            courseId = session.courseId,
            epochDay = epochDay,
            week = week,
            weekday = session.weekday,
            startMinute = range.startMinute,
            endMinute = range.endMinute,
            overridden = session.timeOverride?.isValid == true,
            startSection = startSection,
            endSection = endSection,
        )
    }

    /* 调课后的节次区间: 只给起节次时保持原课时长度,只给止节次时保留原起节次 */
    private fun resolvedSections(session: Session, adjustment: SessionAdjustment): Pair<Int, Int> {
        val originalStart = session.startSection.coerceAtLeast(1)
        val originalEnd = maxOf(session.endSection, originalStart)
        val targetStart = adjustment.targetStartSection?.coerceAtLeast(1)
        val targetEnd = adjustment.targetEndSection?.coerceAtLeast(1)
        val start = targetStart ?: originalStart
        val end = when {
            targetEnd != null -> maxOf(start, targetEnd)
            targetStart != null -> start + (originalEnd - originalStart)
            else -> originalEnd
        }
        return start to end
    }

    /* 调课后的时间: 显式起止优先,只给起点时沿用原时长,否则按生效节次取时间 */
    private fun adjustedRange(
        timetable: Timetable,
        session: Session,
        startSection: Int,
        endSection: Int,
        adjustment: SessionAdjustment,
    ): ClockRange? {
        adjustment.targetRange?.let { return it }
        val startMinute = adjustment.targetStartMinute
        if (startMinute != null && startMinute in 0..MAX_MINUTE_OF_DAY) {
            val base = clockRangeOf(timetable, session)
            if (base != null) {
                val endMinute = startMinute + base.durationMinutes
                if (endMinute <= MAX_MINUTE_OF_DAY) return ClockRange(startMinute, endMinute)
            }
        }
        return sectionRange(timetable, startSection, endSection)
    }

    /* 按起止节次在节次表中取时间;起节次缺失时为空,止节次缺失时回落到起节次 */
    private fun sectionRange(timetable: Timetable, session: Session): ClockRange? =
        sectionRange(timetable, session.startSection, session.endSection)

    private fun sectionRange(timetable: Timetable, startSection: Int, endSection: Int): ClockRange? {
        val start = timetable.sections.firstOrNull { it.index == startSection } ?: return null
        val end = timetable.sections.firstOrNull { it.index == endSection } ?: start
        return ClockRange(start.startMinute, maxOf(end.endMinute, start.endMinute))
    }

    private const val WEEK_DAYS: Long = 7L
    private const val MAX_MINUTE_OF_DAY: Int = 1440
}
