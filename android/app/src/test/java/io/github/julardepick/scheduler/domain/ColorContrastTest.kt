package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.ui.theme.CourseColorArgb
import io.github.julardepick.scheduler.ui.theme.CourseColorValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* 课程色三层在深浅两套主题下的对比度下限,以及对比度计算本身 */
class ColorContrastTest {

    @Test
    fun bothThemesCoverEveryKey() {
        assertEquals(CourseColorKey.all.toSet(), CourseColorValues.light.keys)
        assertEquals(CourseColorKey.all.toSet(), CourseColorValues.dark.keys)
    }

    @Test
    fun contentMeetsMinimumContrast() {
        for ((themeName, palette) in themes()) {
            for (key in CourseColorKey.all) {
                val argb = palette.getValue(key)
                val ratio = ColorContrast.contrastRatio(argb.content, argb.container)
                assertTrue(
                    "$themeName/$key content contrast $ratio",
                    ratio >= ColorContrast.MIN_CONTENT_RATIO,
                )
            }
        }
    }

    @Test
    fun borderMeetsMinimumContrast() {
        for ((themeName, palette) in themes()) {
            for (key in CourseColorKey.all) {
                val argb = palette.getValue(key)
                val ratio = ColorContrast.contrastRatio(argb.border, argb.container)
                assertTrue(
                    "$themeName/$key border contrast $ratio",
                    ratio >= ColorContrast.MIN_BORDER_RATIO,
                )
            }
        }
    }

    @Test
    fun whiteOnBlackReachesMaximum() {
        assertEquals(21.0, ColorContrast.contrastRatio(0xFFFFFFFFL, 0xFF000000L), 0.001)
    }

    @Test
    fun sameColorHasUnitContrast() {
        assertEquals(1.0, ColorContrast.contrastRatio(0xFF3366CCL, 0xFF3366CCL), 0.001)
    }

    @Test
    fun contrastIsSymmetric() {
        assertEquals(
            ColorContrast.contrastRatio(0xFF102030L, 0xFFEEDDCCL),
            ColorContrast.contrastRatio(0xFFEEDDCCL, 0xFF102030L),
            1e-9,
        )
    }

    @Test
    fun alphaIsIgnored() {
        assertEquals(
            ColorContrast.contrastRatio(0xFFFFFFFFL, 0xFF000000L),
            ColorContrast.contrastRatio(0x80FFFFFFL, 0x00000000L),
            1e-9,
        )
    }

    @Test
    fun luminanceBoundsOfBlackAndWhite() {
        assertEquals(0.0, ColorContrast.relativeLuminance(0xFF000000L), 0.0001)
        assertEquals(1.0, ColorContrast.relativeLuminance(0xFFFFFFFFL), 0.0001)
    }

    private fun themes(): List<Pair<String, Map<String, CourseColorArgb>>> = listOf(
        "light" to CourseColorValues.light,
        "dark" to CourseColorValues.dark,
    )
}
