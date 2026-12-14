package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * 字号阶梯: 32 / 26 / 20 / 16 / 13 / 12,行高与中文阅读节奏配套。
 * 正文 16sp 保证列表与表单的阅读舒适度,最小字号保持 12sp。
 */
@Immutable
data class AppTypography(
    /* 页面主数字与日期大字,32sp,行高 40sp */
    val display: TextStyle,
    /* 页面标题,26sp,行高 32sp */
    val title: TextStyle,
    /* 分区标题、顶部栏与对话框标题,20sp,行高 26sp */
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
}

/* 等宽数字特性,只影响数字字形 */
private const val TABULAR_FIGURES = "tnum"

val DefaultAppTypography: AppTypography = AppTypography(
    display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp,
    ),
    title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
    ),
    heading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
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
