package io.github.julardepick.scheduler.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/* 相对亮度与对比度按 WCAG 2.1 计算,明度与色相按 CIELAB D65 计算,入参为 0xAARRGGBB,忽略 alpha */
object ColorContrast {

    /* 课程块文字与底色的对比度下限 */
    const val MIN_CONTENT_RATIO: Double = 4.5

    /* 课程块边框与底色的对比度下限 */
    const val MIN_BORDER_RATIO: Double = 1.5

    /* 相对亮度,取值 0.0 到 1.0 */
    fun relativeLuminance(argb: Long): Double {
        val red = linearize(channel(argb, 16))
        val green = linearize(channel(argb, 8))
        val blue = linearize(channel(argb, 0))
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    /* 两色对比度,取值 1.0 到 21.0,与入参顺序无关 */
    fun contrastRatio(first: Long, second: Long): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (max(firstLuminance, secondLuminance) + 0.05) /
            (min(firstLuminance, secondLuminance) + 0.05)
    }

    /* CIELAB 明度 L*,取值 0.0 到 100.0 */
    fun lightness(argb: Long): Double = labOf(argb).first

    /* CIELAB 色相角,单位度,取值 0.0 到 360.0;彩度极低时取值不稳定 */
    fun hueAngle(argb: Long): Double {
        val (_, a, b) = labOf(argb)
        val degrees = Math.toDegrees(atan2(b, a))
        return if (degrees < 0.0) degrees + 360.0 else degrees
    }

    /* 两个色相角的最短夹角,取值 0.0 到 180.0 */
    fun hueDistance(first: Long, second: Long): Double {
        val delta = abs(hueAngle(first) - hueAngle(second))
        return min(delta, 360.0 - delta)
    }

    /* 取 0.0 到 1.0 的 sRGB 分量 */
    private fun channel(argb: Long, shift: Int): Double =
        ((argb shr shift) and 0xFFL).toDouble() / 255.0

    /* sRGB 分量线性化 */
    private fun linearize(component: Double): Double =
        if (component <= 0.03928) component / 12.92 else ((component + 0.055) / 1.055).pow(2.4)

    /* D65 白点下的 CIELAB 三元组,依次为 L*、a*、b* */
    private fun labOf(argb: Long): Triple<Double, Double, Double> {
        val red = linearize(channel(argb, 16))
        val green = linearize(channel(argb, 8))
        val blue = linearize(channel(argb, 0))
        val x = (0.4124 * red + 0.3576 * green + 0.1805 * blue) / WHITE_X
        val y = 0.2126 * red + 0.7152 * green + 0.0722 * blue
        val z = (0.0193 * red + 0.1192 * green + 0.9505 * blue) / WHITE_Z
        val fx = pivot(x)
        val fy = pivot(y)
        val fz = pivot(z)
        return Triple(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    /* CIELAB 分段函数 */
    private fun pivot(value: Double): Double =
        if (value > 0.008856) cbrt(value) else (7.787 * value + 16.0 / 116.0)

    /* D65 白点三刺激值,已归一化到 Y 为 1 */
    private const val WHITE_X: Double = 0.95047
    private const val WHITE_Z: Double = 1.08883
}
