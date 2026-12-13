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

    private fun readResource(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }
}
