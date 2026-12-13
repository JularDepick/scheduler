package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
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

/* 五段解析、缺段、脏行、多课表过滤、时间覆盖与节点不连续 */
class WakeupParserTest {

    private val today: LocalDate = LocalDate.of(2026, 9, 7)

    @Test
    fun sampleSplitsFiveSegments() {
        val document = WakeupParser.parse(readResource("/wakeup/sample.wakeup_schedule"))

        assertTrue(document.usable)
        assertTrue(document.blocking.isEmpty())
        assertEquals("默认", document.timeTable?.name)
        assertEquals("2026 秋", document.table?.name)
        assertEquals(4, document.nodes.size)
        assertEquals(2, document.courses.size)
        assertEquals(4, document.details.size)
    }

    @Test
    fun sampleMapsCoursesSessionsAndWeeks() {
        val diagnostics = mutableListOf<Diagnostic>()
        val data = WakeupMapper.toDraft(
            WakeupParser.parse(readResource("/wakeup/sample.wakeup_schedule")),
            today,
            diagnostics,
        )

        assertNotNull(data)
        val timetable = data!!.timetables.single()
        assertEquals("2026 秋", timetable.name)
        assertEquals(16, timetable.totalWeeks)
        assertEquals(LocalDate.of(2026, 9, 7).toEpochDay(), timetable.startEpochDay)
        assertEquals(4, timetable.sections.size)
        assertEquals(480, timetable.sections.first().startMinute)

        assertEquals(listOf("数据结构", "操作系统"), data.courses.map { it.name })
        assertEquals(CourseColorKey.INDIGO, data.courses.first().colorKey)
        assertEquals(CourseColorKey.GREEN, data.courses.last().colorKey)

        assertEquals(3, data.sessions.size)
        val merged = data.sessions.first()
        assertEquals(1, merged.weekday)
        assertEquals(1, merged.startSection)
        assertEquals(2, merged.endSection)
        assertEquals(WeekSet(1, 16, WeekParity.ALL), merged.weeks)
        assertEquals("A101", merged.location)
        assertEquals("王老师", merged.teacher)
    }

    @Test
    fun customTimeBecomesOverride() {
        val data = WakeupMapper.toDraft(
            WakeupParser.parse(readResource("/wakeup/sample.wakeup_schedule")),
            today,
            mutableListOf(),
        )

        val custom = data!!.sessions.first { it.weekday == 5 }
        assertEquals(ClockRange(840, 930), custom.timeOverride)
        assertEquals(4, custom.startSection)
        assertEquals(4, custom.endSection)
    }

    @Test
    fun brokenFileReportsLineCountAndJson() {
        val document = WakeupParser.parse(readResource("/wakeup/broken.wakeup_schedule"))

        assertFalse(document.usable)
        val codes = document.blocking.map { it.code }
        assertTrue(codes.toString(), DiagnosticCodes.WAKEUP_LINE_COUNT in codes)
        assertTrue(codes.toString(), DiagnosticCodes.WAKEUP_JSON_INVALID in codes)
    }

    @Test
    fun emptySectionSegmentBlocksImport() {
        val text = lines(
            "{\"id\":1,\"name\":\"默认\"}",
            "[]",
            "{\"id\":1,\"tableName\":\"样例\",\"startDate\":\"2026-09-07\",\"maxWeek\":16}",
            "[{\"id\":1,\"courseName\":\"数据结构\",\"tableId\":1}]",
            "[{\"id\":1,\"day\":1,\"startNode\":1,\"step\":1,\"startWeek\":1,\"endWeek\":16,\"tableId\":1}]",
        )

        val document = WakeupParser.parse(text)

        assertFalse(document.usable)
        assertTrue(document.blocking.any { it.code == DiagnosticCodes.WAKEUP_SECTION_EMPTY })
    }

    @Test
    fun bareNumberHeaderFallsBackToPosition() {
        val text = lines(
            "1",
            "[{\"node\":1,\"startTime\":\"08:00\",\"endTime\":\"08:45\",\"timeTable\":1}]",
            "{\"id\":1,\"tableName\":\"样例\",\"startDate\":\"2026-09-07\",\"maxWeek\":16}",
            "[{\"id\":1,\"courseName\":\"数据结构\",\"tableId\":1}]",
            "[{\"id\":1,\"day\":1,\"startNode\":1,\"step\":1,\"startWeek\":1,\"endWeek\":16,\"tableId\":1}]",
        )

        val document = WakeupParser.parse(text)

        assertTrue(document.usable)
        assertNull(document.timeTable)
        assertTrue(document.diagnostics.any { it.level == DiagnosticLevel.INFO })
    }

    @Test
    fun otherTableRowsAreFiltered() {
        val diagnostics = mutableListOf<Diagnostic>()
        val document = WakeupParser.parse(readResource("/wakeup/multi-table.wakeup_schedule"))
        assertEquals(3, document.courses.size)
        assertEquals(3, document.details.size)

        val data = WakeupMapper.toDraft(document, today, diagnostics)

        assertNotNull(data)
        assertEquals(listOf("数据结构", "操作系统"), data!!.courses.map { it.name })
        assertEquals(2, data.sessions.size)
        assertTrue(diagnostics.any { it.code == DiagnosticCodes.WAKEUP_TABLE_FILTERED })
    }

    @Test
    fun nonContiguousNodesMapByPosition() {
        val text = lines(
            "{\"id\":1,\"name\":\"默认\"}",
            "[{\"node\":1,\"startTime\":\"08:00\",\"endTime\":\"08:45\",\"timeTable\":1}," +
                "{\"node\":2,\"startTime\":\"08:55\",\"endTime\":\"09:40\",\"timeTable\":1}," +
                "{\"node\":5,\"startTime\":\"14:00\",\"endTime\":\"14:45\",\"timeTable\":1}]",
            "{\"id\":1,\"tableName\":\"样例\",\"startDate\":\"2026-09-07\",\"maxWeek\":16}",
            "[{\"id\":1,\"courseName\":\"数据结构\",\"tableId\":1}]",
            "[{\"id\":1,\"day\":2,\"startNode\":5,\"step\":1,\"startWeek\":1,\"endWeek\":16,\"tableId\":1}]",
        )

        val data = WakeupMapper.toDraft(WakeupParser.parse(text), today, mutableListOf())

        val session = data!!.sessions.single()
        assertEquals(3, session.startSection)
        assertEquals(3, session.endSection)
    }

    @Test
    fun unknownWeekTypeFallsBackToEveryWeek() {
        val text = lines(
            "{\"id\":1,\"name\":\"默认\"}",
            "[{\"node\":1,\"startTime\":\"08:00\",\"endTime\":\"08:45\",\"timeTable\":1}]",
            "{\"id\":1,\"tableName\":\"样例\",\"startDate\":\"2026-09-07\",\"maxWeek\":16}",
            "[{\"id\":1,\"courseName\":\"数据结构\",\"tableId\":1}]",
            "[{\"id\":1,\"day\":1,\"startNode\":1,\"step\":1,\"startWeek\":1,\"endWeek\":16,\"type\":9,\"tableId\":1}]",
        )
        val diagnostics = mutableListOf<Diagnostic>()

        val data = WakeupMapper.toDraft(WakeupParser.parse(text), today, diagnostics)

        assertEquals(WeekSet(1, 16, WeekParity.ALL), data!!.sessions.single().weeks)
        assertTrue(diagnostics.any { it.code == DiagnosticCodes.WAKEUP_DETAIL_WEEK })
    }

    @Test
    fun missingStartDateFallsBackToCurrentWeek() {
        val text = lines(
            "{\"id\":1,\"name\":\"默认\"}",
            "[{\"node\":1,\"startTime\":\"08:00\",\"endTime\":\"08:45\",\"timeTable\":1}]",
            "{\"id\":1,\"tableName\":\"样例\",\"maxWeek\":16}",
            "[{\"id\":1,\"courseName\":\"数据结构\",\"tableId\":1}]",
            "[{\"id\":1,\"day\":1,\"startNode\":1,\"step\":1,\"startWeek\":1,\"endWeek\":16,\"tableId\":1}]",
        )
        val diagnostics = mutableListOf<Diagnostic>()

        val data = WakeupMapper.toDraft(WakeupParser.parse(text), today, diagnostics)

        assertEquals(LocalDate.of(2026, 9, 7).toEpochDay(), data!!.timetables.single().startEpochDay)
        assertTrue(diagnostics.any { it.code == DiagnosticCodes.WAKEUP_STARTDATE_WEEKDAY })
    }

    private fun lines(vararg values: String): String = values.joinToString("\n")

    private fun readResource(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }
}
