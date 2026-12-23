package io.github.julardepick.scheduler.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* 周次集合的规范化、包含与展示规则 */
class WeekSetTest {

    @Test
    fun fullRangeNormalizesToAll() {
        assertEquals(WeekSet(1, 16, WeekParity.ALL), WeekSet(1, 16, WeekParity.ALL).normalize(16))
    }

    @Test
    fun oddSubsetNormalizesToOdd() {
        val weeks = WeekSet.of(listOf(1, 3, 5, 7), 16)
        assertEquals(WeekParity.ODD, weeks.parity)
        assertEquals(1, weeks.start)
        assertEquals(7, weeks.end)
        assertTrue(weeks.extra.isEmpty())
    }

    @Test
    fun evenSubsetNormalizesToEven() {
        val weeks = WeekSet.of(listOf(2, 4, 6, 8), 16)
        assertEquals(WeekParity.EVEN, weeks.parity)
        assertEquals(2, weeks.start)
        assertEquals(8, weeks.end)
        assertTrue(weeks.extra.isEmpty())
    }

    @Test
    fun normalizeIsIdempotent() {
        val samples = listOf(
            WeekSet(1, 16, WeekParity.ALL),
            WeekSet(1, 15, WeekParity.ODD),
            WeekSet(2, 16, WeekParity.EVEN),
            WeekSet(1, 16, WeekParity.ALL, listOf(7, 9)),
            WeekSet(3, 5, WeekParity.ALL, listOf(7, 8)),
            WeekSet(2, 2, WeekParity.ODD),
            WeekSet(1, 30, WeekParity.ALL, listOf(40)),
        )
        samples.forEach { sample ->
            val once = sample.normalize(16)
            assertEquals(once, once.normalize(16))
        }
    }

    @Test
    fun duplicateAndUnorderedWeeksCollapse() {
        assertEquals(WeekSet(1, 3, WeekParity.ALL, listOf(7)), WeekSet.of(listOf(3, 1, 2, 1, 7, 3), 16))
    }

    @Test
    fun gapKeepsLongestRunAsRange() {
        assertEquals(WeekSet(1, 3, WeekParity.ALL, listOf(7, 9)), WeekSet.of(listOf(1, 2, 3, 7, 9), 16))
    }

    @Test
    fun extraTouchingRangeMergesIntoRun() {
        assertEquals(WeekSet(1, 17, WeekParity.ALL), WeekSet(1, 16, WeekParity.ALL, listOf(17)).normalize(20))
        assertEquals(WeekSet(1, 6, WeekParity.ALL), WeekSet(1, 5, WeekParity.ALL, listOf(6)).normalize(20))
    }

    @Test
    fun unionMergesOddAndEvenIntoFullRange() {
        val odd = WeekSet(1, 15, WeekParity.ODD)
        val even = WeekSet(2, 16, WeekParity.EVEN)
        assertEquals(WeekSet(1, 16, WeekParity.ALL), odd.union(even))
        assertEquals(odd, odd.union(odd))
    }

    @Test
    fun unionKeepsSeparatedRuns() {
        val first = WeekSet(1, 5, WeekParity.ALL)
        val second = WeekSet(8, 10, WeekParity.ALL)
        assertEquals(WeekSet(1, 5, WeekParity.ALL, listOf(8, 9, 10)), first.union(second))
    }

    @Test
    fun weeksBeyondTotalAreTruncated() {
        assertEquals(WeekSet(1, 16, WeekParity.ALL), WeekSet(1, 30, WeekParity.ALL).normalize(16))
        assertEquals(WeekSet(3, 5, WeekParity.ALL), WeekSet(3, 5, WeekParity.ALL, listOf(20)).normalize(16))
        assertEquals(WeekSet(1, 4, WeekParity.ALL), WeekSet(1, 4, WeekParity.ALL).normalize(0))
    }

    @Test
    fun emptySetFallsBackToFirstWeek() {
        val empty = WeekSet(2, 2, WeekParity.ODD)
        assertTrue(empty.isEmpty())
        assertEquals(0, empty.count())
        assertEquals(WeekSet(1, 1, WeekParity.ALL), empty.normalize(16))
    }

    @Test
    fun extremeRangeIsBounded() {
        val weeks = WeekSet(1, Int.MAX_VALUE, WeekParity.ALL)
        assertTrue(weeks.weeks().size <= Timetable.MAX_TOTAL_WEEKS)
        assertTrue(weeks.union(WeekSet(1, 1)).weeks().size <= Timetable.MAX_TOTAL_WEEKS)
    }

    @Test
    fun containsFollowsParityAndExtra() {
        val weeks = WeekSet(1, 9, WeekParity.ODD, listOf(10))
        assertTrue(weeks.contains(1))
        assertTrue(weeks.contains(9))
        assertFalse(weeks.contains(2))
        assertTrue(weeks.contains(10))
        assertFalse(weeks.contains(11))
    }

    @Test
    fun describeRendersReadableText() {
        assertEquals("1-16 周", WeekSet(1, 16, WeekParity.ALL).describe())
        assertEquals("1-15 周(单)", WeekSet(1, 16, WeekParity.ODD).describe())
        assertEquals("2-16 周(双)", WeekSet(2, 16, WeekParity.EVEN).describe())
        assertEquals("3-5,7 周", WeekSet(3, 5, WeekParity.ALL, listOf(7)).describe())
        assertEquals("3 周", WeekSet(3, 3, WeekParity.ALL).describe())
    }
}
