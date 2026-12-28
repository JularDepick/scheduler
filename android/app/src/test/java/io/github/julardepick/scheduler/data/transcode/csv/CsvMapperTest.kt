package io.github.julardepick.scheduler.data.transcode.csv

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.Timetable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/* CSV 字段映射: 表头别名、课程分组、周次展开、跳过非法行与默认学期 */
class CsvMapperTest {

    /* 2026-03-05 为周四,所在周周一为 2026-03-02 */
    private val today: LocalDate = LocalDate.of(2026, 3, 5)
    private val monday: LocalDate = LocalDate.of(2026, 3, 2)

    private fun map(csv: String): Pair<AppData?, List<Diagnostic>> {
        val parsed = CsvParser.parse(csv)
        assertNull(parsed.error)
        val diagnostics = mutableListOf<Diagnostic>()
        val data = CsvMapper.toDraft(parsed.records, today, diagnostics)
        return data to diagnostics
    }

    @Test
    fun normalizesHeadersAndRecognizesHeaderRow() {
        assertEquals("课程名称", CsvMapper.normalizeHeader(" 课程名称 "))
        assertEquals("startsection", CsvMapper.normalizeHeader("Start_Section"))
        assertTrue(CsvMapper.looksLikeHeader(listOf("课程名", "星期", "开始节")))
        assertTrue(CsvMapper.looksLikeHeader(listOf("Course Name", "Weekday", "Start")))
        assertFalse(CsvMapper.looksLikeHeader(listOf("地点", "教师")))
    }

    @Test
    fun mapsCoursesSessionsAndWeeks() {
        val csv = """
            课程名,别名,星期,开始节,结束节,周次,教师,地点,备注
            高等数学,高数,周一,1,2,1-16周,张老师,A101,带书
            高等数学,,周三,3,4,1-15周(单),,B203,
            线性代数,线代,星期二,5,6,,李老师,C301,
        """.trimIndent()

        val (data, diagnostics) = map(csv)

        assertNotNull(data)
        assertFalse(diagnostics.any { it.isBlocking })
        val draft = data!!
        val table = draft.timetables.single()
        assertEquals(CsvMapper.TIMETABLE_ID, table.id)
        assertEquals(CsvMapper.FALLBACK_NAME, table.name)
        assertEquals(monday.toEpochDay(), table.startEpochDay)
        assertEquals(16, table.totalWeeks)
        assertEquals(table.id, draft.activeTimetableId)
        assertEquals(listOf("高等数学", "线性代数"), draft.courses.map { it.name })
        assertEquals(listOf("高数", "线代"), draft.courses.map { it.shortName })
        assertEquals(listOf("张老师", "李老师"), draft.courses.map { it.teacher })
        assertEquals(listOf("c-csv-1", "c-csv-2"), draft.courses.map { it.id })
        assertEquals(3, draft.sessions.size)

        val first = draft.sessions[0]
        assertEquals("sn-csv-1", first.id)
        assertEquals("c-csv-1", first.courseId)
        assertEquals(1, first.weekday)
        assertEquals(1, first.startSection)
        assertEquals(2, first.endSection)
        assertEquals((1..16).toList(), first.weeks.weeks())
        assertEquals("A101", first.location)
        assertEquals("带书", first.note)
        assertEquals("", first.teacher)

        val second = draft.sessions[1]
        assertEquals(3, second.weekday)
        assertEquals((1..15 step 2).toList(), second.weeks.weeks())

        val third = draft.sessions[2]
        assertEquals(2, third.weekday)
        assertEquals((1..16).toList(), third.weeks.weeks())
        assertEquals("C301", third.location)
        assertEquals("", third.teacher)

        assertTrue(diagnostics.any { it.code == CsvCodes.TERM && it.level == DiagnosticLevel.INFO })
        assertTrue(diagnostics.any { it.code == CsvCodes.WEEK && it.level == DiagnosticLevel.INFO })
    }

    @Test
    fun missingWeeksColumnDefaultsToDefaultTermLength() {
        val csv = "课程名,星期,开始节,结束节\n大学物理,周三,3,4"

        val (data, diagnostics) = map(csv)

        assertNotNull(data)
        val draft = data!!
        assertEquals(Timetable.DEFAULT_TOTAL_WEEKS, draft.timetables.single().totalWeeks)
        assertEquals((1..Timetable.DEFAULT_TOTAL_WEEKS).toList(), draft.sessions.single().weeks.weeks())
        assertTrue(diagnostics.any { it.code == CsvCodes.WEEK && it.level == DiagnosticLevel.INFO })
    }

    @Test
    fun supportsCombinedSectionColumnAndMissingEnd() {
        val combined = "课程名,星期,节次\n大学物理,3,1-2\n英语,周二,第5节"
        val startOnly = "课程名,星期,开始节\n化学,周一,7"

        val (combinedData, _) = map(combined)
        val (startOnlyData, _) = map(startOnly)

        assertNotNull(combinedData)
        val combinedDraft = combinedData!!
        assertEquals(1, combinedDraft.sessions[0].startSection)
        assertEquals(2, combinedDraft.sessions[0].endSection)
        assertEquals(5, combinedDraft.sessions[1].startSection)
        assertEquals(5, combinedDraft.sessions[1].endSection)
        assertNotNull(startOnlyData)
        val startOnlyDraft = startOnlyData!!
        assertEquals(7, startOnlyDraft.sessions.single().startSection)
        assertEquals(7, startOnlyDraft.sessions.single().endSection)
    }

    @Test
    fun acceptsWeekdayAliases() {
        val csv = """
            课程名,星期,开始节
            课程一,星期一,1
            课程二,礼拜三,2
            课程三,五,3
            课程四,6,4
            课程五,Sun,5
            课程六,周天,6
        """.trimIndent()

        val (data, _) = map(csv)

        assertNotNull(data)
        assertEquals(
            listOf(1, 3, 5, 6, 7, 7),
            data!!.sessions.map { it.weekday },
        )
    }

    @Test
    fun skipsInvalidRowsWithWarnings() {
        val csv = """
            课程名,星期,开始节,结束节,周次
            ,周一,1,2,1-16
            高数,周八,1,2,1-16
            英语,周一,5,3,1-16
            物理,周三,1,2,0-3
            化学,周四,3,4,1-16
        """.trimIndent()

        val (data, diagnostics) = map(csv)

        assertNotNull(data)
        val draft = data!!
        assertEquals(listOf("化学"), draft.courses.map { it.name })
        assertEquals(1, draft.sessions.size)
        assertFalse(diagnostics.any { it.isBlocking })
        assertTrue(diagnostics.count { it.code == CsvCodes.FIELD && it.level == DiagnosticLevel.WARNING } >= 3)
        assertTrue(diagnostics.any { it.code == CsvCodes.WEEK && it.level == DiagnosticLevel.WARNING })
    }

    @Test
    fun missingRequiredColumnsReturnNull() {
        val missingWeekday = map("课程名,开始节\n高数,1")
        val missingSections = map("课程名,星期\n高数,周一")

        assertNull(missingWeekday.first)
        assertTrue(missingWeekday.second.any { it.code == CsvCodes.COLUMN && it.isBlocking })
        assertNull(missingSections.first)
        assertTrue(missingSections.second.any { it.code == CsvCodes.COLUMN && it.isBlocking })
    }

    @Test
    fun emptyRecordsOrHeaderOnlyReturnNull() {
        val diagnostics = mutableListOf<Diagnostic>()
        val empty = CsvMapper.toDraft(emptyList(), today, diagnostics)
        val (headerOnly, headerDiagnostics) = map("课程名,星期,开始节")

        assertNull(empty)
        assertTrue(diagnostics.any { it.code == CsvCodes.EMPTY && it.isBlocking })
        assertNull(headerOnly)
        assertTrue(headerDiagnostics.any { it.code == CsvCodes.EMPTY && it.isBlocking })
    }
}
