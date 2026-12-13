package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.ui.theme.CourseColorArgb
import io.github.julardepick.scheduler.ui.theme.CourseColorValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* 课程色三层在深浅两套主题下的全部组合,以及对比度与色相计算本身 */
class ColorContrastTest {

    @Test
    fun bothThemesCoverEveryKey() {
        assertEquals(CourseColorKey.all.toSet(), CourseColorValues.light.keys)
        assertEquals(CourseColorKey.all.toSet(), CourseColorValues.dark.keys)
    }

    @Test
    fun everyLayerIsOpaque() {
        for ((themeName, palette) in themes()) {
            for (key in CourseColorKey.all) {
                for ((layerName, value) in layers(palette.getValue(key))) {
                    assertEquals(
                        "$themeName/$key/$layerName alpha",
                        0xFFL,
                        (value shr 24) and 0xFFL,
                    )
                }
            }
        }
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
    fun contentAndBorderStayDistinct() {
        for ((themeName, palette) in themes()) {
            for (key in CourseColorKey.all) {
                val argb = palette.getValue(key)
                val ratio = ColorContrast.contrastRatio(argb.content, argb.border)
                assertTrue(
                    "$themeName/$key content border contrast $ratio",
                    ratio >= ColorContrast.MIN_BORDER_RATIO,
                )
            }
        }
    }

    @Test
    fun lightLayersSitInTheirLightnessBands() {
        assertLightnessBands(
            themeName = "light",
            palette = CourseColorValues.light,
            container = 92.0..96.0,
            border = 60.0..70.0,
            content = 30.0..40.0,
        )
    }

    @Test
    fun darkLayersSitInTheirLightnessBands() {
        assertLightnessBands(
            themeName = "dark",
            palette = CourseColorValues.dark,
            container = 22.0..28.0,
            border = 38.0..46.0,
            content = 72.0..76.0,
        )
    }

    @Test
    fun sameKeyKeepsHueAcrossThemes() {
        for (key in CourseColorKey.all) {
            val light = ColorContrast.hueAngle(CourseColorValues.light.getValue(key).content)
            val dark = ColorContrast.hueAngle(CourseColorValues.dark.getValue(key).content)
            val distance = ColorContrast.hueDistance(
                CourseColorValues.light.getValue(key).content,
                CourseColorValues.dark.getValue(key).content,
            )
            assertTrue(
                "$key hue $light to $dark distance $distance",
                distance <= MAX_HUE_DISTANCE,
            )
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

    @Test
    fun lightnessBoundsOfBlackAndWhite() {
        assertEquals(0.0, ColorContrast.lightness(0xFF000000L), 0.01)
        assertEquals(100.0, ColorContrast.lightness(0xFFFFFFFFL), 0.01)
    }

    @Test
    fun hueDistanceIsSymmetricAndBounded() {
        assertEquals(
            ColorContrast.hueDistance(0xFFFF0000L, 0xFF0000FFL),
            ColorContrast.hueDistance(0xFF0000FFL, 0xFFFF0000L),
            1e-9,
        )
        assertTrue(ColorContrast.hueDistance(0xFF808080L, 0xFF808080L) <= MAX_HUE_DISTANCE)
    }

    /* 单套主题下三层的明度必须落在既定区间 */
    private fun assertLightnessBands(
        themeName: String,
        palette: Map<String, CourseColorArgb>,
        container: ClosedFloatingPointRange<Double>,
        border: ClosedFloatingPointRange<Double>,
        content: ClosedFloatingPointRange<Double>,
    ) {
        for (key in CourseColorKey.all) {
            val argb = palette.getValue(key)
            val containerLightness = ColorContrast.lightness(argb.container)
            val borderLightness = ColorContrast.lightness(argb.border)
            val contentLightness = ColorContrast.lightness(argb.content)
            assertTrue(
                "$themeName/$key container lightness $containerLightness",
                containerLightness in container,
            )
            assertTrue(
                "$themeName/$key border lightness $borderLightness",
                borderLightness in border,
            )
            assertTrue(
                "$themeName/$key content lightness $contentLightness",
                contentLightness in content,
            )
        }
    }

    private fun layers(argb: CourseColorArgb): List<Pair<String, Long>> = listOf(
        "container" to argb.container,
        "border" to argb.border,
        "content" to argb.content,
    )

    private fun themes(): List<Pair<String, Map<String, CourseColorArgb>>> = listOf(
        "light" to CourseColorValues.light,
        "dark" to CourseColorValues.dark,
    )

    private companion object {
        /* 同一配色键在深浅两套主题下的色相角差上限 */
        const val MAX_HUE_DISTANCE: Double = 8.0
    }
}
