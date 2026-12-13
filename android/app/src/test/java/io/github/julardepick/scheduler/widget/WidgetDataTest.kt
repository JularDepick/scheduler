package io.github.julardepick.scheduler.widget

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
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
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = startSection,
        endSection = endSection,
        weeks = WeekSet(1, 16, WeekParity.ALL),
        location = location,
    )

    private fun appData(sessions: List<Session>, courses: List<Course> = listOf(course())): AppData =
        AppData(
            activeTimetableId = timetable.id,
            timetables = listOf(timetable),
            courses = courses,
            sessions = sessions,
        )

    private fun todayState(data: AppData, clock: Clock): WidgetState.Today {
        val state = WidgetData.todayOf(data, loaded = true, clock = clock)
        assertTrue(state is WidgetState.Today)
        return state as WidgetState.Today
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
}