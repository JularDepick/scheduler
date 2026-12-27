package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * 字号阶梯: 30 / 24 / 19 / 16 / 13 / 12,系统字体配字重与字距。
 * 正文 16sp 保证列表与表单的阅读舒适度,最小字号保持 12sp。
 */
@Immutable
data class AppTypography(
    /* 页面主数字与日期大字,30sp,行高 36sp */
    val display: TextStyle,
    /* 页面标题,24sp,行高 30sp */
    val title: TextStyle,
    /* 分区标题、顶部栏与对话框标题,19sp,行高 25sp */
    val heading: TextStyle,
    /* 正文、列表主信息与表单内容,16sp,行高 24sp */
    val body: TextStyle,
    /* 按钮、表头与导航标签,13sp Medium,行高 18sp */
    val label: TextStyle,
    /* 辅助信息,12sp Normal,行高 16sp */
    val caption: TextStyle,
) {
    /* 时间与数字列,等宽数字保证纵向对齐 */
    val numeric: TextStyle
        get() = caption.copy(fontFeatureSettings = TABULAR_FIGURES)

    /* 主数字与统计值,等宽数字保持列对齐 */
    val numericDisplay: TextStyle
        get() = display.copy(fontFeatureSettings = TABULAR_FIGURES)
}

/* 等宽数字特性,只影响数字字形 */
private const val TABULAR_FIGURES = "tnum"

val DefaultAppTypography: AppTypography = AppTypography(
    display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    heading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.1).sp,
    ),
    body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    caption = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

/* Material 组件排版与阶梯对齐,遗留组件不另带字号 */
val Typography: Typography = Typography(
    displayLarge = DefaultAppTypography.display,
    displayMedium = DefaultAppTypography.display,
    displaySmall = DefaultAppTypography.title,
    headlineLarge = DefaultAppTypography.title,
    headlineMedium = DefaultAppTypography.title,
    headlineSmall = DefaultAppTypography.heading,
    titleLarge = DefaultAppTypography.title,
    titleMedium = DefaultAppTypography.heading,
    titleSmall = DefaultAppTypography.body,
    bodyLarge = DefaultAppTypography.body,
    bodyMedium = DefaultAppTypography.body,
    bodySmall = DefaultAppTypography.caption,
    labelLarge = DefaultAppTypography.label,
    labelMedium = DefaultAppTypography.label,
    labelSmall = DefaultAppTypography.caption,
)
