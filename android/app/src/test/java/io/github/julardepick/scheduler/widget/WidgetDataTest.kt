package io.github.julardepick.scheduler.widget

import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/* 今日课次计算: 状态分支、时间取自节次表、下一节挑选 */
class WidgetDataTest {

    /* 2026-03-02 为周一,作为第一周起点 */
    private val startDate: LocalDate = LocalDate.of(2026, 3, 2)

    private val timetable = Timetable(
        id = "tt-1",
        name = "春季学期",
        startEpochDay = startDate.toEpochDay(),
        totalWeeks = 16,
    )

    private fun clockAt(day: LocalDate, hour: Int, minute: Int = 0): Clock = Clock.fixed(
        LocalDateTime.of(day, LocalTime.of(hour, minute)).toInstant(ZoneOffset.UTC),
        ZoneOffset.UTC,
    )

    private fun course(
        id: String = "c1",
        name: String = "高等数学",
        shortName: String = "",
        colorKey: String = CourseColorKey.BLUE,
    ): Course = Course(
        id = id,
        timetableId = timetable.id,
        name = name,
        shortName = shortName,
        colorKey = colorKey,
    )

    private fun session(
        id: String = "sn-1",
        courseId: String = "c1",
        weekday: Int = 1,
        startSection: Int = 1,
        endSection: Int = 2,
        location: String = "A101",
        weeks: WeekSet = WeekSet(1, 16, WeekParity.ALL),
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = startSection,
        endSection = endSection,
        weeks = weeks,
        location = location,
    )

    private fun appData(
        sessions: List<Session>,
        courses: List<Course> = listOf(course()),
        adjustments: List<SessionAdjustment> = emptyList(),
    ): AppData =
        AppData(
            activeTimetableId = timetable.id,
            timetables = listOf(timetable),
            courses = courses,
            sessions = sessions,
            adjustments = adjustments,
        )

    private fun todayState(data: AppData, clock: Clock): WidgetState.Today {
        val state = WidgetData.todayOf(data, loaded = true, clock = clock)
        assertTrue(state is WidgetState.Today)
        return state as WidgetState.Today
    }

    private fun upcomingState(state: NextClassState): NextClassState.Upcoming {
        assertTrue(state is NextClassState.Upcoming)
        return state as NextClassState.Upcoming
    }

    private fun overviewState(state: WeekOverviewState): WeekOverviewState.Overview {
        assertTrue(state is WeekOverviewState.Overview)
        return state as WeekOverviewState.Overview
    }

    @Test
    fun pendingUntilDataLoaded() {
        val state = WidgetData.todayOf(
            data = appData(emptyList()),
            loaded = false,
            clock = clockAt(startDate, 9),
        )

        assertEquals(WidgetState.Pending, state)
    }

    @Test
    fun outOfTermBeforeFirstWeek() {
        val day = startDate.minusDays(7)

        val state = WidgetData.todayOf(appData(emptyList()), loaded = true, clock = clockAt(day, 9))

        assertEquals(WidgetState.OutOfTerm(day), state)
    }

    @Test
    fun outOfTermAfterLastWeek() {
        val day = startDate.plusWeeks(16)

        val state = WidgetData.todayOf(appData(emptyList()), loaded = true, clock = clockAt(day, 9))

        assertEquals(WidgetState.OutOfTerm(day), state)
    }

    @Test
    fun noTimetableIsOutOfTerm() {
        val day = startDate
        val state = WidgetData.todayOf(AppData(), loaded = true, clock = clockAt(day, 9))

        assertEquals(WidgetState.OutOfTerm(day), state)
    }

    @Test
    fun todayListsOnlySameWeekdayByStartMinute() {
        val sessions = listOf(
            session(id = "sn-late", startSection = 3, endSection = 4, location = "B203"),
            session(id = "sn-early", startSection = 1, endSection = 2),
            session(id = "sn-other", weekday = 2),
        )

        val state = todayState(appData(sessions), clockAt(startDate, 9))

        assertEquals(1, state.week)
        assertEquals(startDate, state.date)
        assertEquals(listOf("sn-early", "sn-late"), state.entries.map { it.sessionId })
        assertEquals(listOf(480, 600), state.entries.map { it.startMinute })
        assertEquals(listOf(580, 700), state.entries.map { it.endMinute })
        assertEquals(listOf("A101", "B203"), state.entries.map { it.location })
    }

    @Test
    fun entryCarriesDisplayNameAndColorKey() {
        val courses = listOf(course(name = "高等数学", shortName = "高数", colorKey = CourseColorKey.TEAL))

        val entry = todayState(appData(listOf(session()), courses), clockAt(startDate, 9))
            .entries
            .single()

        assertEquals("高数", entry.name)
        assertEquals("c1", entry.courseId)
        assertEquals(CourseColorKey.TEAL, entry.colorKey)
    }

    @Test
    fun dayWithoutSessionIsEmptyList() {
        val state = todayState(appData(listOf(session(weekday = 3))), clockAt(startDate, 9))

        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun sessionOfDeletedCourseIsDropped() {
        val state = todayState(appData(listOf(session(courseId = "c-missing"))), clockAt(startDate, 9))

        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun nextOfSkipsEndedSessions() {
        val sessions = listOf(
            session(id = "sn-early"),
            session(id = "sn-late", startSection = 3, endSection = 4),
        )
        val entries = todayState(appData(sessions), clockAt(startDate, 9)).entries

        assertEquals("sn-early", WidgetData.nextOf(entries, 470)?.sessionId)
        assertEquals("sn-early", WidgetData.nextOf(entries, 540)?.sessionId)
        assertEquals("sn-late", WidgetData.nextOf(entries, 600)?.sessionId)
        assertNull(WidgetData.nextOf(entries, 700))
    }

    @Test
    fun minuteOfDayCountsFromMidnight() {
        assertEquals(570, WidgetData.minuteOfDay(clockAt(startDate, 9, 30)))
    }

    @Test
    fun todayAppliesRescheduleToAnotherDay() {
        val tuesday = startDate.plusDays(1)
        val move = SessionAdjustment(
            id = "adj-move",
            sessionId = "sn-1",
            originalEpochDay = startDate.toEpochDay(),
            kind = AdjustmentKind.RESCHEDULE,
            targetEpochDay = tuesday.toEpochDay(),
        )
        val data = appData(listOf(session(id = "sn-1")), adjustments = listOf(move))

        val mondayEntries = todayState(data, clockAt(startDate, 9)).entries
        val tuesdayEntries = todayState(data, clockAt(tuesday, 9)).entries

        assertTrue(mondayEntries.isEmpty())
        assertEquals(listOf("sn-1"), tuesdayEntries.map { it.sessionId })
    }

    @Test
    fun nextClassPendingWhenDataNotLoaded() {
        val state = WidgetData.nextClassOf(
            data = appData(listOf(session())),
            loaded = false,
            clock = clockAt(startDate, 9),
        )

        assertEquals(NextClassState.Pending, state)
    }

    @Test
    fun nextClassWithoutTimetableIsOutOfTerm() {
        val state = WidgetData.nextClassOf(AppData(), loaded = true, clock = clockAt(startDate, 9))

        assertEquals(NextClassState.OutOfTerm(startDate), state)
    }

    @Test
    fun nextClassWithoutAnySessionInLookaheadIsEmpty() {
        val state = WidgetData.nextClassOf(
            data = appData(emptyList()),
            loaded = true,
            clock = clockAt(startDate, 9),
        )

        assertEquals(NextClassState.Empty(startDate), state)
    }

    @Test
    fun nextClassOutsideTermIsOutOfTerm() {
        val day = startDate.plusWeeks(16)

        val state = WidgetData.nextClassOf(
            data = appData(listOf(session())),
            loaded = true,
            clock = clockAt(day, 9),
        )

        assertEquals(NextClassState.OutOfTerm(day), state)
    }

    @Test
    fun nextClassPicksTodaySessionAndFlagsInProgress() {
        val data = appData(listOf(session(id = "sn-1")))

        val before = upcomingState(WidgetData.nextClassOf(data, true, clockAt(startDate, 7)))
        val during = upcomingState(WidgetData.nextClassOf(data, true, clockAt(startDate, 9)))
        val after = upcomingState(WidgetData.nextClassOf(data, true, clockAt(startDate, 10)))

        assertEquals(startDate, before.date)
        assertEquals(1, before.week)
        assertEquals("sn-1", before.entry.sessionId)
        assertFalse(before.inProgress)
        assertTrue(during.inProgress)
        assertEquals(480, during.entry.startMinute)
        assertEquals(580, during.entry.endMinute)
        assertEquals(startDate.plusWeeks(1), after.date)
        assertEquals(2, after.week)
        assertEquals("sn-1", after.entry.sessionId)
        assertFalse(after.inProgress)
    }

    @Test
    fun nextClassUsesLaterSameDaySessionWhenEarlierEnded() {
        val data = appData(
            listOf(
                session(id = "sn-early", startSection = 1, endSection = 2),
                session(id = "sn-late", startSection = 3, endSection = 4),
            ),
        )

        val state = upcomingState(
            WidgetData.nextClassOf(data, loaded = true, clock = clockAt(startDate, 10, 30)),
        )

        assertEquals(startDate, state.date)
        assertEquals("sn-late", state.entry.sessionId)
        assertEquals(600, state.entry.startMinute)
        assertEquals(700, state.entry.endMinute)
        assertTrue(state.inProgress)
    }

    @Test
    fun nextClassSkipsCanceledSessionToNextWeek() {
        val cancel = SessionAdjustment(
            id = "adj-cancel",
            sessionId = "sn-1",
            originalEpochDay = startDate.toEpochDay(),
            kind = AdjustmentKind.CANCEL,
        )
        val data = appData(listOf(session(id = "sn-1")), adjustments = listOf(cancel))

        val state = upcomingState(
            WidgetData.nextClassOf(data, loaded = true, clock = clockAt(startDate, 7)),
        )

        assertEquals(startDate.plusWeeks(1), state.date)
        assertEquals(2, state.week)
        assertEquals("sn-1", state.entry.sessionId)
        assertFalse(state.inProgress)
    }

    @Test
    fun nextClassFindsRescheduledSessionWithAdjustedTime() {
        val target = startDate.plusDays(1)
        val reschedule = SessionAdjustment(
            id = "adj-move",
            sessionId = "sn-1",
            originalEpochDay = startDate.toEpochDay(),
            kind = AdjustmentKind.RESCHEDULE,
            targetEpochDay = target.toEpochDay(),
            targetStartMinute = 600,
        )
        val data = appData(listOf(session(id = "sn-1")), adjustments = listOf(reschedule))

        val state = upcomingState(
            WidgetData.nextClassOf(data, loaded = true, clock = clockAt(startDate, 7)),
        )

        assertEquals(target, state.date)
        assertEquals(1, state.week)
        assertEquals("sn-1", state.entry.sessionId)
        assertEquals(600, state.entry.startMinute)
        assertEquals(700, state.entry.endMinute)
        assertFalse(state.inProgress)
    }

    @Test
    fun weekOverviewPendingWhenDataNotLoaded() {
        val state = WidgetData.weekOverviewOf(
            data = appData(emptyList()),
            loaded = false,
            clock = clockAt(startDate, 9),
        )

        assertEquals(WeekOverviewState.Pending, state)
    }

    @Test
    fun weekOverviewWithoutTimetableIsOutOfTerm() {
        val state = WidgetData.weekOverviewOf(AppData(), loaded = true, clock = clockAt(startDate, 9))

        assertEquals(WeekOverviewState.OutOfTerm(startDate), state)
    }

    @Test
    fun weekOverviewOutsideTermIsOutOfTerm() {
        val data = appData(listOf(session()))
        val before = startDate.minusWeeks(1)
        val after = startDate.plusWeeks(16)

        val beforeState = WidgetData.weekOverviewOf(data, loaded = true, clock = clockAt(before, 9))
        val afterState = WidgetData.weekOverviewOf(data, loaded = true, clock = clockAt(after, 9))

        assertEquals(WeekOverviewState.OutOfTerm(before), beforeState)
        assertEquals(WeekOverviewState.OutOfTerm(after), afterState)
    }

    @Test
    fun weekOverviewSummarizesEachDayOfCurrentWeek() {
        val courses = listOf(
            course(id = "c1", name = "高等数学", shortName = "高数"),
            course(id = "c2", name = "大学物理"),
        )
        val sessions = listOf(
            session(id = "sn-mon-1", courseId = "c1", weekday = 1, startSection = 1, endSection = 2),
            session(id = "sn-mon-2", courseId = "c2", weekday = 1, startSection = 3, endSection = 4),
            session(id = "sn-wed", courseId = "c2", weekday = 3, startSection = 1, endSection = 2),
        )
        val data = appData(sessions, courses)

        val state = overviewState(
            WidgetData.weekOverviewOf(
                data = data,
                loaded = true,
                clock = clockAt(startDate.plusDays(2), 9),
            ),
        )

        assertEquals(startDate, state.startDate)
        assertEquals(startDate.plusDays(6), state.endDate)
        assertEquals(1, state.week)
        assertEquals((1..7).toList(), state.days.map { it.weekday })
        assertEquals((0..6).map { startDate.plusDays(it.toLong()) }, state.days.map { it.date })
        assertEquals(listOf(2, 0, 1, 0, 0, 0, 0), state.days.map { it.count })
        assertEquals("高数", state.days[0].firstCourseName)
        assertEquals(480, state.days[0].firstStartMinute)
        assertNull(state.days[1].firstCourseName)
        assertNull(state.days[1].firstStartMinute)
        assertEquals("大学物理", state.days[2].firstCourseName)
        assertEquals(3, state.totalClasses)
    }

    @Test
    fun weekOverviewRespectsWeekParity() {
        val odd = session(
            id = "sn-odd",
            weekday = 1,
            startSection = 1,
            endSection = 2,
            weeks = WeekSet(1, 16, WeekParity.ODD),
        )
        val even = session(
            id = "sn-even",
            weekday = 1,
            startSection = 3,
            endSection = 4,
            weeks = WeekSet(1, 16, WeekParity.EVEN),
        )
        val data = appData(listOf(odd, even))

        val week1 = overviewState(
            WidgetData.weekOverviewOf(data, loaded = true, clock = clockAt(startDate, 9)),
        )
        val week2 = overviewState(
            WidgetData.weekOverviewOf(data, loaded = true, clock = clockAt(startDate.plusWeeks(1), 9)),
        )

        assertEquals(1, week1.week)
        assertEquals(1, week1.days[0].count)
        assertEquals(480, week1.days[0].firstStartMinute)
        assertEquals(2, week2.week)
        assertEquals(startDate.plusWeeks(1), week2.startDate)
        assertEquals(1, week2.days[0].count)
        assertEquals(600, week2.days[0].firstStartMinute)
    }

    @Test
    fun weekOverviewAppliesCancelAndReschedule() {
        val tuesday = startDate.plusDays(1)
        val wednesday = startDate.plusDays(2)
        val cancel = SessionAdjustment(
            id = "adj-cancel",
            sessionId = "sn-wed",
            originalEpochDay = wednesday.toEpochDay(),
            kind = AdjustmentKind.CANCEL,
        )
        val move = SessionAdjustment(
            id = "adj-move",
            sessionId = "sn-mon",
            originalEpochDay = startDate.toEpochDay(),
            kind = AdjustmentKind.RESCHEDULE,
            targetEpochDay = tuesday.toEpochDay(),
            targetStartMinute = 600,
        )
        val sessions = listOf(
            session(id = "sn-mon", weekday = 1, startSection = 1, endSection = 2),
            session(id = "sn-wed", weekday = 3, startSection = 1, endSection = 2),
        )
        val data = appData(sessions, adjustments = listOf(cancel, move))

        val state = overviewState(
            WidgetData.weekOverviewOf(data, loaded = true, clock = clockAt(startDate, 9)),
        )

        assertEquals(listOf(0, 1, 0, 0, 0, 0, 0), state.days.map { it.count })
        assertEquals("高等数学", state.days[1].firstCourseName)
        assertEquals(600, state.days[1].firstStartMinute)
        assertEquals(1, state.totalClasses)
    }
}