package io.github.julardepick.scheduler.data.transcode.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* CSV 周数写法: 范围、列表、单双周、全角数字与非法输入 */
class CsvWeekParserTest {

    private fun weeksOf(raw: String): List<Int> {
        val parsed = CsvWeekParser.parse(raw)
        assertNull(parsed.error)
        return parsed.weeks
    }

    private fun assertError(raw: String) {
        val parsed = CsvWeekParser.parse(raw)
        assertNotNull("应拒绝输入: " + raw, parsed.error)
        assertTrue(parsed.weeks.isEmpty())
    }

    @Test
    fun parsesRangesAndLists() {
        assertEquals(listOf(1, 2, 3, 4), weeksOf("1-4"))
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12),
            weeksOf("1-8,10-12"),
        )
        assertEquals(listOf(1, 2, 3, 4, 7), weeksOf("1-4周，7"))
        assertEquals(listOf(1, 3), weeksOf("周1/周3"))
    }

    @Test
    fun filtersOddAndEvenWeeks() {
        assertEquals((1..15 step 2).toList(), weeksOf("1-15周(单)"))
        assertEquals((2..16 step 2).toList(), weeksOf("1-16双周"))
        assertEquals((1..6).toList(), weeksOf("1-6单,1-6双"))
        assertEquals(listOf(1, 3, 10), weeksOf("1-4周(奇),10"))
    }

    @Test
    fun supportsFullWidthDigitsAndDashes() {
        assertEquals(listOf(1, 2, 3), weeksOf("１－３周"))
        assertEquals(listOf(1, 2), weeksOf("第1至2周"))
    }

    @Test
    fun reachesMaximumWeekLimit() {
        assertEquals((1..30).toList(), weeksOf("1-30"))
    }

    @Test
    fun rejectsMalformedInputs() {
        assertError("")
        assertError("abc")
        assertError("单")
        assertError("1-0")
        assertError("1-31")
        assertError("5-2")
        assertError("1-")
        assertError("1--3")
        assertError("1,,3")
        assertError("1-3-5")
        assertError("1-3单双")
    }

    @Test
    fun reportsSpecificConflictReason() {
        val parsed = CsvWeekParser.parse("1-3单双")

        assertTrue(parsed.error!!.contains("冲突"))
    }
}
