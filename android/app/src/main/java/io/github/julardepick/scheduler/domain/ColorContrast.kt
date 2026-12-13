package io.github.julardepick.scheduler.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/* 相对亮度与对比度按 WCAG 2.1 计算,入参为 0xAARRGGBB,忽略 alpha */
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

    /* 取 0.0 到 1.0 的 sRGB 分量 */
    private fun channel(argb: Long, shift: Int): Double =
        ((argb shr shift) and 0xFFL).toDouble() / 255.0

    /* sRGB 分量线性化 */
    private fun linearize(component: Double): Double =
        if (component <= 0.03928) component / 12.92 else ((component + 0.055) / 1.055).pow(2.4)
}
