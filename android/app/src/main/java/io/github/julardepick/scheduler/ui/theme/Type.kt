package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * 字号阶梯五档 28 / 22 / 17 / 15 / 12,行高按 1.25 至 1.4 倍配套。
 * 正文下限 12sp,不再保留 10sp 与 11sp 档;同档内靠字重与颜色区分主次。
 */
@Immutable
data class AppTypography(
    /* 页面主数字与周次大字,28sp,行高 36sp */
    val display: TextStyle,
    /* 页面标题,22sp,行高 28sp */
    val title: TextStyle,
    /* 分区标题、顶部栏与对话框标题,17sp,行高 22sp */
    val heading: TextStyle,
    /* 正文、列表主信息与表单内容,15sp,行高 20sp */
    val body: TextStyle,
    /* 按钮、表头与导航标签,12sp Medium,行高 16sp */
    val label: TextStyle,
    /* 辅助信息,12sp Normal,行高 16sp */
    val caption: TextStyle,
) {
    /* 时间与数字列,等宽数字保证纵向对齐 */
    val numeric: TextStyle
        get() = caption.copy(fontFeatureSettings = TABULAR_FIGURES)
}

/* 等宽数字特性,只影响数字字形 */
private const val TABULAR_FIGURES = "tnum"

val DefaultAppTypography: AppTypography = AppTypography(
    display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    heading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    ),
    body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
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