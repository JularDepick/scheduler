package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/* 日历生成: 信封、周次折叠、跳周展开、日程、时区写法、折行与回读 */
class IcsWriterTest {

    private val at = OffsetDateTime.of(2026, 12, 13, 20, 16, 37, 0, ZoneOffset.ofHours(8))

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun writesCalendarEnvelope() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone)

        assertTrue(text.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(text.contains("\r\nVERSION:2.0\r\n"))
        assertTrue(text.contains("\r\nPRODID:" + IcsWriter.PRODUCT_ID + "\r\n"))
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
    }

    @Test
    fun weeklySessionBecomesOneRuleEvent() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone)

        assertEquals(1, occurrences(text, "RRULE:FREQ=WEEKLY;INTERVAL=1;UNTIL=20261221T000000Z"))
        assertTrue(text.contains("DTSTART;TZID=Asia/Shanghai:20260907T080000"))
        assertTrue(text.contains("DTEND;TZID=Asia/Shanghai:20260907T094000"))
        assertTrue(text.contains("LOCATION:A101"))
        assertTrue(text.contains("DESCRIPTION:第1 - 2节\\n教师: 张老师"))
    }

    @Test
    fun biweeklySessionKeepsInterval() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone)

        assertEquals(1, occurrences(text, "RRULE:FREQ=WEEKLY;INTERVAL=2;UNTIL=20261223T020000Z"))
        assertTrue(text.contains("DTSTART;TZID=Asia/Shanghai:20260916T100000"))
        assertTrue(text.contains("LOCATION:B203"))
        assertTrue(text.contains("教师: 李老师"))
    }

    @Test
    fun skippedWeeksExpandPerWeek() {
        val data = sampleData().copy(
            sessions = listOf(
                Session(
                    id = "sn-gap",
                    courseId = COURSE_ID,
                    weekday = 1,
                    startSection = 1,
                    endSection = 2,
                    weeks = WeekSet.of(listOf(1, 2, 3, 5, 6, 8), 16),
                    location = "A101",
                ),
            ),
            events = emptyList(),
        )

        val text = IcsWriter.write(data, TIMETABLE_ID, at, zone)

        assertFalse(text.contains("RRULE:"))
        assertEquals(6, occurrences(text, "BEGIN:VEVENT"))
        assertTrue(text.contains("UID:sn-gap-w8@scheduler.local"))
    }

    @Test
    fun regionZoneWritesTzidDefinition() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone)

        assertTrue(text.contains("BEGIN:VTIMEZONE\r\nTZID:Asia/Shanghai\r\n"))
        assertTrue(text.contains("TZOFFSETFROM:+0800"))
        assertTrue(text.contains("TZOFFSETTO:+0800"))
    }

    @Test
    fun fixedOffsetZoneWritesUtcTimes() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, ZoneOffset.ofHours(8))

        assertFalse(text.contains("BEGIN:VTIMEZONE"))
        assertTrue(text.contains("DTSTART:20260907T000000Z"))
        assertTrue(text.contains("DTEND:20260907T014000Z"))
        assertTrue(text.contains("DTSTAMP:20261213T121637Z"))
    }

    @Test
    fun scheduleEventIsExportedAsEvent() {
        val text = IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone)

        assertTrue(text.contains("UID:e-1@scheduler.local"))
        assertTrue(text.contains("SUMMARY:交作业"))
        assertTrue(text.contains("DTSTART;TZID=Asia/Shanghai:20260910T200000"))
        assertTrue(text.contains("DTEND;TZID=Asia/Shanghai:20260910T210000"))
    }

    @Test
    fun allDayEventUsesDateValues() {
        val data = sampleData().copy(
            sessions = emptyList(),
            events = listOf(
                ScheduleEvent(id = "e-2", title = "全天", epochDay = LocalDate.of(2026, 10, 1).toEpochDay()),
            ),
        )

        val text = IcsWriter.write(data, TIMETABLE_ID, at, zone)

        assertTrue(text.contains("DTSTART;VALUE=DATE:20261001"))
        assertTrue(text.contains("DTEND;VALUE=DATE:20261002"))
    }

    @Test
    fun noAlarmIsWritten() {
        assertFalse(IcsWriter.write(sampleData(), TIMETABLE_ID, at, zone).contains("VALARM"))
    }

    @Test
    fun longValuesAreFolded() {
        val data = sampleData().copy(
            courses = listOf(Course(id = COURSE_ID, timetableId = TIMETABLE_ID, name = "超长课程名称".repeat(12))),
            events = emptyList(),
        )

        val text = IcsWriter.write(data, TIMETABLE_ID, at, zone)
        val lines = text.split("\r\n").filter { it.isNotEmpty() }

        lines.forEach { line ->
            assertTrue(line, line.toByteArray(StandardCharsets.UTF_8).size <= MAX_LINE_OCTETS)
        }
        assertTrue(lines.any { it.startsWith(" ") })
    }

    @Test
    fun writtenCalendarRoundTripsThroughParser() {
        val text = IcsWriter.write(sampleData().copy(events = emptyList()), TIMETABLE_ID, at, zone)

        val draft = IcsMapper.toDraft(IcsParser.parse(text), mutableListOf<Diagnostic>())

        assertNotNull(draft)
        val sessions = draft!!.sessions
        assertEquals(2, sessions.size)
        val weekly = sessions.first { it.weekday == 1 }
        assertEquals(WeekSet(1, 16, WeekParity.ALL), weekly.weeks)
        assertEquals("A101", weekly.location)
        assertEquals("张老师", weekly.teacher)
        val biweekly = sessions.first { it.weekday == 3 }
        assertEquals(WeekSet(2, 16, WeekParity.EVEN), biweekly.weeks)
        assertEquals("李老师", biweekly.teacher)
    }

    @Test
    fun codecGivesFileNameAndMimeType() {
        val write = IcsCodec().write(sampleData(), TIMETABLE_ID, at)

        assertEquals("scheduler-2026-秋-20261213-2016.ics", write.fileName)
        assertEquals(IcsWriter.MIME_TYPE, write.mimeType)
    }

    private fun occurrences(text: String, needle: String): Int = text.split(needle).size - 1

    private fun sampleData(): AppData = AppData(
        schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
        activeTimetableId = TIMETABLE_ID,
        timetables = listOf(
            Timetable(
                id = TIMETABLE_ID,
                name = "2026 秋",
                startEpochDay = LocalDate.of(2026, 9, 7).toEpochDay(),
                totalWeeks = 16,
                sections = listOf(
                    SectionSlot(1, 480, 525),
                    SectionSlot(2, 535, 580),
                    SectionSlot(3, 600, 645),
                    SectionSlot(4, 655, 700),
                ),
            ),
        ),
        courses = listOf(
            Course(id = COURSE_ID, timetableId = TIMETABLE_ID, name = "高等数学", teacher = "张老师"),
        ),
        sessions = listOf(
            Session(
                id = "sn-10",
                courseId = COURSE_ID,
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = WeekSet(1, 16, WeekParity.ALL),
                location = "A101",
            ),
            Session(
                id = "sn-11",
                courseId = COURSE_ID,
                weekday = 3,
                startSection = 3,
                endSection = 4,
                weeks = WeekSet(2, 16, WeekParity.EVEN),
                location = "B203",
                teacher = "李老师",
            ),
        ),
        events = listOf(
            ScheduleEvent(
                id = "e-1",
                title = "交作业",
                epochDay = LocalDate.of(2026, 9, 10).toEpochDay(),
                startMinute = 1200,
                endMinute = 1260,
                courseId = COURSE_ID,
            ),
        ),
        settings = UserSettings(),
    )

    private companion object {
        const val TIMETABLE_ID: String = "tt-1"

        const val COURSE_ID: String = "c-10"

        const val MAX_LINE_OCTETS: Int = 75
    }
}
