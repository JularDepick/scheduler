package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/* 课前提醒的下一条计算: 关闭、提前量、过期跳过、跨天与学期边界 */
class ReminderPlannerTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    /* 2026-03-02 为周一,作为第一周起点 */
    private val startDate: LocalDate = LocalDate.of(2026, 3, 2)

    private val timetable = Timetable(
        id = "tt-1",
        name = "春季学期",
        startEpochDay = startDate.toEpochDay(),
        totalWeeks = 16,
    )

    private fun course(id: String = "c1", timetableId: String = timetable.id): Course = Course(
        id = id,
        timetableId = timetableId,
        name = "高等数学",
    )

    private fun session(
        id: String = "sn-1",
        courseId: String = "c1",
        weekday: Int = 1,
        startSection: Int = 1,
        endSection: Int = 2,
        weeks: WeekSet = WeekSet(1, 16),
        location: String = "A101",
        timeOverride: io.github.julardepick.scheduler.data.model.ClockRange? = null,
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = startSection,
        endSection = endSection,
        weeks = weeks,
        location = location,
        timeOverride = timeOverride,
    )

    private fun data(
        settings: UserSettings = UserSettings(reminderEnabled = true, reminderLeadMinutes = 10),
        courses: List<Course> = listOf(course()),
        sessions: List<Session> = listOf(session()),
        timetables: List<Timetable> = listOf(timetable),
        activeId: String = timetable.id,
    ): AppData = AppData(
        activeTimetableId = activeId,
        timetables = timetables,
        courses = courses,
        sessions = sessions,
        settings = settings,
    )

    private fun millisOf(date: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun localDateOf(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun localTimeOf(millis: Long): LocalTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()

    @Test
    fun disabledReminderYieldsNull() {
        val data = data(settings = UserSettings(reminderEnabled = false))

        assertNull(ReminderPlanner.next(data, millisOf(startDate, 7), zone))
    }

    @Test
    fun nextReminderUsesLeadMinutes() {
        val reminder = ReminderPlanner.next(data(), millisOf(startDate, 7), zone)

        assertNotNull(reminder)
        val found = reminder!!
        assertEquals("高等数学", found.courseName)
        assertEquals("A101", found.location)
        assertEquals(480, found.startMinute)
        assertEquals(580, found.endMinute)
        assertEquals(1, found.startSection)
        assertEquals(2, found.endSection)
        assertEquals(10, found.leadMinutes)
        assertEquals(LocalTime.of(7, 50), localTimeOf(found.triggerAtMillis))
        assertEquals(LocalTime.of(8, 0), localTimeOf(found.startAtMillis))
    }

    @Test
    fun leadMinutesChangeTriggerTime() {
        val data = data(settings = UserSettings(reminderEnabled = true, reminderLeadMinutes = 30))

        val reminder = ReminderPlanner.next(data, millisOf(startDate, 7), zone)!!

        assertEquals(LocalTime.of(7, 30), localTimeOf(reminder.triggerAtMillis))
        assertEquals(30, reminder.leadMinutes)
    }

    @Test
    fun pastClassMovesToNextWeek() {
        val reminder = ReminderPlanner.next(data(), millisOf(startDate, 8, 5), zone)!!

        assertEquals(startDate.plusWeeks(1), localDateOf(reminder.triggerAtMillis))
        assertEquals(LocalTime.of(7, 50), localTimeOf(reminder.triggerAtMillis))
    }

    @Test
    fun picksEarliestAcrossDays() {
        val sessions = listOf(
            session(id = "sn-mon", weekday = 1),
            session(id = "sn-tue", weekday = 2),
        )

        val reminder = ReminderPlanner.next(data(sessions = sessions), millisOf(startDate, 10), zone)!!

        assertEquals("sn-tue", reminder.sessionId)
        assertEquals(startDate.plusDays(1), localDateOf(reminder.triggerAtMillis))
    }

    @Test
    fun beforeTermStartsAtFirstWeek() {
        val reminder = ReminderPlanner.next(data(), millisOf(startDate.minusDays(10), 12), zone)!!

        assertEquals(startDate, localDateOf(reminder.triggerAtMillis))
        assertEquals(LocalTime.of(7, 50), localTimeOf(reminder.triggerAtMillis))
    }

    @Test
    fun afterTermEndsYieldsNull() {
        val afterTerm = startDate.plusWeeks(16)

        assertNull(ReminderPlanner.next(data(), millisOf(afterTerm, 9), zone))
    }

    @Test
    fun sessionOfOtherTimetableIsIgnored() {
        val other = timetable.copy(id = "tt-2", name = "另一学期")
        val data = data(
            timetables = listOf(timetable, other),
            activeId = timetable.id,
            courses = listOf(course(id = "c2", timetableId = other.id)),
            sessions = listOf(session(id = "sn-2", courseId = "c2")),
        )

        assertNull(ReminderPlanner.next(data, millisOf(startDate, 7), zone))
    }

    @Test
    fun timeOverrideChangesReminderWindow() {
        val sessions = listOf(
            session(
                timeOverride = io.github.julardepick.scheduler.data.model.ClockRange(600, 660),
            ),
        )

        val reminder = ReminderPlanner.next(data(sessions = sessions), millisOf(startDate, 7), zone)!!

        assertEquals(600, reminder.startMinute)
        assertEquals(660, reminder.endMinute)
        assertEquals(LocalTime.of(9, 50), localTimeOf(reminder.triggerAtMillis))
    }

    @Test
    fun reminderLeadIsNormalizedBeforeUse() {
        val data = data(settings = UserSettings(reminderEnabled = true, reminderLeadMinutes = 17))

        val reminder = ReminderPlanner.next(data, millisOf(startDate, 7), zone)!!

        assertEquals(15, reminder.leadMinutes)
    }
}
