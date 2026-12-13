package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/* 六档字体,信息优先级由 display 到 caption 递减 */
@Immutable
data class AppTypography(
    /* 周次大字与页面主数字 */
    val display: TextStyle,
    /* 页面标题与弹层标题 */
    val title: TextStyle,
    /* 分区标题与课程详情主标题 */
    val heading: TextStyle,
    /* 正文与表单内容 */
    val body: TextStyle,
    /* 课程块文字、表头与按钮 */
    val label: TextStyle,
    /* 节次时间、辅助说明与作者页脚 */
    val caption: TextStyle,
)

/* 六档默认取值,中文排版不额外增加字距 */
val DefaultAppTypography: AppTypography = AppTypography(
    display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    heading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    ),
    body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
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
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

/* Material3 组件排版与六档对齐,组件内部不再自带另一套字号 */
val Typography: Typography = Typography(
    displayLarge = DefaultAppTypography.display,
    titleLarge = DefaultAppTypography.title,
    titleMedium = DefaultAppTypography.heading,
    bodyLarge = DefaultAppTypography.body,
    bodyMedium = DefaultAppTypography.body,
    labelLarge = DefaultAppTypography.label,
    labelMedium = DefaultAppTypography.label,
    bodySmall = DefaultAppTypography.caption,
    labelSmall = DefaultAppTypography.caption,
)
