package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate

/* 日历解析: 折行、转义、嵌套组件跳过、重复规则与映射结果 */
class IcsParserTest {

    @Test
    fun looksLikeRequiresCalendarMarker() {
        assertTrue(IcsParser.looksLike(readResource("/ics/sample.ics")))
        assertFalse(IcsParser.looksLike("hello"))
    }

    @Test
    fun parsesProductIdAndEvents() {
        val document = IcsParser.parse(readResource("/ics/sample.ics"))

        assertTrue(document.usable)
        assertTrue(document.productId.contains("WakeUpSchedule"))
        assertEquals(3, document.events.size)
    }

    @Test
    fun parsesTimesAndRecurrence() {
        val document = IcsParser.parse(readResource("/ics/sample.ics"))
        val first = document.events.first()
        val second = document.events[1]

        assertEquals(IcsDateTime(LocalDate.of(2026, 9, 7), 480), first.start)
        assertEquals(580, first.end?.minuteOfDay)
        assertEquals(1, first.rule?.interval)
        assertEquals(LocalDate.of(2026, 12, 20), first.rule?.until)
        assertEquals(2, second.rule?.interval)
        assertEquals(LocalDate.of(2026, 12, 21), second.rule?.until)
    }

    @Test
    fun foldedLineIsJoined() {
        val document = IcsParser.parse(readResource("/ics/sample.ics"))

        assertEquals("C305 赵老师", document.events[2].location)
    }

    @Test
    fun escapedTextIsUnescaped() {
        val document = IcsParser.parse(readResource("/ics/sample.ics"))

        assertEquals("大学物理,甲班", document.events[2].summary)
        assertEquals("第1 - 2节\nA101\n王老师", document.events.first().description)
    }

    @Test
    fun alarmDescriptionIsIgnored() {
        val document = IcsParser.parse(readResource("/ics/sample.ics"))

        assertFalse(document.events.first().description.contains("@"))
    }

    @Test
    fun calendarWithoutEventsIsBlocking() {
        val document = IcsParser.parse("BEGIN:VCALENDAR\nVERSION:2.0\nEND:VCALENDAR")

        assertFalse(document.usable)
        assertTrue(document.blocking.any { it.code == IcsCodes.CALENDAR })
    }

    @Test
    fun mapperBuildsSingleTimetable() {
        val diagnostics = mutableListOf<Diagnostic>()

        val data = IcsMapper.toDraft(IcsParser.parse(readResource("/ics/sample.ics")), diagnostics)

        assertNotNull(data)
        val timetable = data!!.timetables.single()
        assertEquals(6, timetable.sections.size)
        assertEquals(16, timetable.totalWeeks)
        assertEquals(LocalDate.of(2026, 9, 7).toEpochDay(), timetable.startEpochDay)
        assertEquals(listOf("数据结构", "操作系统", "大学物理,甲班"), data.courses.map { it.name })
        assertEquals(3, data.sessions.size)
        assertTrue(diagnostics.any { it.code == IcsCodes.START_DATE })
    }

    @Test
    fun intervalTwoBecomesOddWeeks() {
        val data = IcsMapper.toDraft(
            IcsParser.parse(readResource("/ics/sample.ics")),
            mutableListOf(),
        )

        val weekly = data!!.sessions.first { it.weekday == 1 }
        val biweekly = data.sessions.first { it.weekday == 2 }
        assertEquals(WeekSet(1, 15, WeekParity.ALL), weekly.weeks)
        assertEquals(WeekSet(1, 15, WeekParity.ODD), biweekly.weeks)
        assertNull(weekly.timeOverride)
        assertEquals("A101", weekly.location)
        assertEquals("王老师", weekly.teacher)
    }

    @Test
    fun byDayIsParsedIntoWeekdays() {
        val document = IcsParser.parse(calendarWith("FREQ=WEEKLY;BYDAY=MO,WE,FR;UNTIL=20261231T000000Z"))

        assertEquals(listOf(1, 3, 5), document.events.single().rule?.byDay)
    }

    @Test
    fun byDayExpandsToOneSessionPerWeekday() {
        val data = IcsMapper.toDraft(
            IcsParser.parse(calendarWith("FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260930T000000Z")),
            mutableListOf(),
        )

        assertNotNull(data)
        assertEquals(setOf(1, 3), data!!.sessions.map { it.weekday }.toSet())
    }

    @Test
    fun ruleWithoutUntilKeepsWholeSemester() {
        val data = IcsMapper.toDraft(
            IcsParser.parse(calendarWith("FREQ=WEEKLY")),
            mutableListOf(),
        )

        assertEquals(20, data!!.timetables.single().totalWeeks)
    }

    @Test
    fun eventWithoutRuleKeepsSingleWeek() {
        val calendar = listOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "BEGIN:VEVENT",
            "SUMMARY:单次讲座",
            "DTSTART:20260907T080000",
            "DTEND:20260907T094000",
            "LOCATION:A101",
            "DESCRIPTION:第1 - 2节",
            "END:VEVENT",
            "END:VCALENDAR",
        ).joinToString("\n")
        val data = IcsMapper.toDraft(IcsParser.parse(calendar), mutableListOf())

        assertNotNull(data)
        assertEquals(1, data!!.timetables.single().totalWeeks)
        assertEquals(listOf(1), data.sessions.single().weeks.weeks())
    }

    @Test
    fun maliciousCountAndSectionAreBounded() {
        val hugeCount = IcsMapper.toDraft(
            IcsParser.parse(calendarWith("FREQ=WEEKLY;COUNT=2147483647;INTERVAL=100000")),
            mutableListOf(),
        )
        assertNotNull(hugeCount)
        assertTrue(hugeCount!!.timetables.single().totalWeeks <= io.github.julardepick.scheduler.data.model.Timetable.MAX_TOTAL_WEEKS)
        assertTrue(hugeCount.sessions.single().weeks.weeks().size <= io.github.julardepick.scheduler.data.model.Timetable.MAX_TOTAL_WEEKS)

        val calendar = calendarWith("FREQ=WEEKLY;COUNT=2").replace(
            "DESCRIPTION:第1 - 2节",
            "DESCRIPTION:第1 - 2147483647节",
        )
        val hugeSections = IcsMapper.toDraft(IcsParser.parse(calendar), mutableListOf())
        assertNotNull(hugeSections)
        assertTrue(hugeSections!!.timetables.single().sections.size <= 50)
    }

    /* 最小可解析日历,事件落在 2026-09-07 周一上午 */
    private fun calendarWith(rule: String): String = listOf(
        "BEGIN:VCALENDAR",
        "VERSION:2.0",
        "BEGIN:VEVENT",
        "SUMMARY:高等数学",
        "DTSTART:20260907T080000",
        "DTEND:20260907T094000",
        "LOCATION:A101",
        "DESCRIPTION:第1 - 2节",
        "RRULE:" + rule,
        "END:VEVENT",
        "END:VCALENDAR",
    ).joinToString("\n")

    private fun readResource(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }
}
