package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* 统一取时: 节次表取值、覆盖优先、跨节次与周次过滤 */
class ScheduleClockTest {

    private val timetable = Timetable(id = "tt-1", name = "秋季学期", startEpochDay = 0L, totalWeeks = 16)

    private fun session(
        id: String = "sn1",
        weekday: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: WeekSet = WeekSet(1, 16, WeekParity.ALL),
        override: ClockRange? = null,
    ): Session = Session(
        id = id,
        courseId = "c1",
        weekday = weekday,
        startSection = start,
        endSection = end,
        weeks = weeks,
        timeOverride = override,
    )

    @Test
    fun sectionTableProvidesTimes() {
        val span = ScheduleClock.spanOf(timetable, session(start = 1, end = 2), 0L)

        assertNotNull(span)
        assertEquals(480, span!!.startMinute)
        assertEquals(580, span.endMinute)
        assertEquals(1, span.week)
        assertEquals(1, span.weekday)
        assertFalse(span.overridden)
    }

    @Test
    fun crossSectionSessionSpansFirstToLast() {
        val span = ScheduleClock.spanOf(timetable, session(start = 1, end = 4), 0L)!!

        assertEquals(480, span.startMinute)
        assertEquals(700, span.endMinute)
    }

    @Test
    fun overrideWinsOverSectionTable() {
        val span = ScheduleClock.spanOf(timetable, session(override = ClockRange(600, 700)), 0L)!!

        assertEquals(600, span.startMinute)
        assertEquals(700, span.endMinute)
        assertTrue(span.overridden)
    }

    @Test
    fun inactiveWeekProducesNothing() {
        val odd = session(weeks = WeekSet(1, 16, WeekParity.ODD))

        assertNull(ScheduleClock.spanOf(timetable, odd, 7L))
        assertNull(ScheduleClock.spanOf(timetable, odd, 2))
        assertNotNull(ScheduleClock.spanOf(timetable, odd, 14L))
    }

    @Test
    fun wrongWeekdayProducesNothing() {
        assertNull(ScheduleClock.spanOf(timetable, session(weekday = 1), 1L))
    }

    @Test
    fun missingSectionProducesNothing() {
        assertNull(ScheduleClock.spanOf(timetable, session(start = 13, end = 13), 0L))
        assertNull(ScheduleClock.clockRangeOf(timetable, session(start = 13, end = 13)))
    }

    @Test
    fun endSectionMissingFallsBackToStart() {
        val span = ScheduleClock.spanOf(timetable, session(start = 3, end = 30), 0L)!!

        assertEquals(600, span.startMinute)
        assertEquals(645, span.endMinute)
    }

    @Test
    fun spansOfWeekCoverOnlyActiveSessions() {
        val sessions = listOf(
            session(id = "a", weekday = 3, start = 3, end = 4),
            session(id = "b", weekday = 1, start = 1, end = 2),
            session(id = "c", weekday = 1, start = 5, end = 6, weeks = WeekSet(2, 16, WeekParity.EVEN)),
        )

        assertEquals(listOf("b", "a"), ScheduleClock.spansOfWeek(timetable, sessions, 1).map { it.sessionId })
        assertEquals(3, ScheduleClock.spansOfWeek(timetable, sessions, 2).size)
    }

    @Test
    fun spansOfDaySkipOtherDays() {
        val sessions = listOf(session(id = "a", weekday = 1), session(id = "b", weekday = 2))

        assertEquals(listOf("a"), ScheduleClock.spansOfDay(timetable, sessions, 0L).map { it.sessionId })
    }
}
