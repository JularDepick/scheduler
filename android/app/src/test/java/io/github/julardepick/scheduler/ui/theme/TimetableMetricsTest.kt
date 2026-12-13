package io.github.julardepick.scheduler.ui.theme

import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.GridDensity
import org.junit.Assert.assertTrue
import org.junit.Test

/* 网格度量派生: 竖屏可读性与系统字号放大后的兜底 */
class TimetableMetricsTest {

    private val scales = listOf(1f, 1.3f, 1.5f, 2f)

    @Test
    fun nameLinesStayReadableAtEveryScale() {
        for (density in GridDensity.entries) {
            for (scale in scales) {
                val metrics = TimetableMetrics.of(density, DefaultAppTypography, scale)
                assertTrue(
                    "名称行数不足: $density @ $scale",
                    metrics.blockNameLines >= 2,
                )
            }
        }
    }

    @Test
    fun sectionHeightGrowsWithFontScale() {
        for (density in GridDensity.entries) {
            val base = TimetableMetrics.of(density, DefaultAppTypography, 1f)
            val large = TimetableMetrics.of(density, DefaultAppTypography, 2f)
            assertTrue(
                "字号放大后行高应随之增长: $density",
                large.sectionHeight > base.sectionHeight,
            )
            assertTrue(
                "字号放大后节次列应随之变宽: $density",
                large.sectionColumnWidth >= base.sectionColumnWidth,
            )
        }
    }

    @Test
    fun standardFiveDayFitsPhoneWidth() {
        val metrics = TimetableMetrics.of(GridDensity.STANDARD, DefaultAppTypography, 1f)
        val fiveDays = metrics.sectionColumnWidth + metrics.dayColumnWidth * 5
        assertTrue("五个工作日应能在一屏内排下, 实际 $fiveDays", fiveDays <= 360.dp)
    }

    @Test
    fun sevenDaysNeedHorizontalScroll() {
        val metrics = TimetableMetrics.of(GridDensity.STANDARD, DefaultAppTypography, 1f)
        val sevenDays = metrics.sectionColumnWidth + metrics.dayColumnWidth * 7
        assertTrue("七列不应被压进 360dp, 实际 $sevenDays", sevenDays > 360.dp)
    }

    @Test
    fun dayColumnReachesReadableWidth() {
        for (density in listOf(GridDensity.STANDARD, GridDensity.RELAXED)) {
            val metrics = TimetableMetrics.of(density, DefaultAppTypography, 1f)
            assertTrue(
                "单日列应达到可读下限: $density",
                metrics.dayColumnWidth >= metrics.readableDayColumnWidth,
            )
        }
    }
}