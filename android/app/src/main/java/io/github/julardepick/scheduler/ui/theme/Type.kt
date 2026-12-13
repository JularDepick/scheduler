package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/* 字体阶梯,信息优先级由 display 到 micro 递减,课程块内只用 label 与 caption */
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
    /* 课程块主文字、表头与按钮 */
    val label: TextStyle,
    /* 课程块次信息、辅助说明与作者页脚 */
    val caption: TextStyle,
    /* 节次列时间与极窄位置的辅助数字 */
    val micro: TextStyle,
)

/* 默认取值,中文排版不额外增加字距;窄列下压行高,保证一节内放得下三行 */
val DefaultAppTypography: AppTypography = AppTypography(
    display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    heading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    ),
    caption = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
    micro = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 13.sp,
    ),
)

/* Material3 组件排版与字体阶梯对齐,组件内部不再自带另一套字号 */
val Typography: Typography = Typography(
    displayLarge = DefaultAppTypography.display,
    titleLarge = DefaultAppTypography.title,
    titleMedium = DefaultAppTypography.heading,
    bodyLarge = DefaultAppTypography.body,
    bodyMedium = DefaultAppTypography.body,
    labelLarge = DefaultAppTypography.label,
    labelMedium = DefaultAppTypography.label,
    bodySmall = DefaultAppTypography.caption,
    labelSmall = DefaultAppTypography.micro,
)
