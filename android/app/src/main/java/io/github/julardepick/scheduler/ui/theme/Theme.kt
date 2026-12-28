package io.github.julardepick.scheduler.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import io.github.julardepick.scheduler.data.model.GridDensity

/* 深色配色,暖炭底配浅橙强调,靠面差与浅描边区分层次 */
private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = Color(0xFF382B20),
    secondaryContainer = Color(0xFF4A3D31),
    onSecondaryContainer = Color(0xFFF3E3D5),
    tertiary = TertiaryDark,
    onTertiary = Color(0xFF0A3732),
    tertiaryContainer = Color(0xFF1D4F49),
    onTertiaryContainer = Color(0xFFCBECE6),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = GroupDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceTint = PrimaryDark,
    surfaceBright = Color(0xFF3B332A),
    surfaceDim = Color(0xFF0F0D0B),
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    inverseSurface = OnSurfaceDark,
    inverseOnSurface = Color(0xFF2A2520),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = DangerDark,
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/* 亮色配色,暖白纸面配近白卡片面,低对比但层次清楚 */
private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1E4D8),
    onSecondaryContainer = Color(0xFF251A11),
    tertiary = TertiaryLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFECE6),
    onTertiaryContainer = Color(0xFF12332F),
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = GroupLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceTint = PrimaryLight,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE8E0D4),
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    inverseSurface = Color(0xFF2A2520),
    inverseOnSurface = Color(0xFFF7F1E8),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = DangerLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/* 动态取色只替换主色系,纸面底、卡片面与描边仍取固定基调 */
private fun ColorScheme.withBaseNeutrals(darkTheme: Boolean): ColorScheme = if (darkTheme) {
    copy(
        surface = SurfaceDark,
        background = SurfaceDark,
        onSurface = OnSurfaceDark,
        onBackground = OnSurfaceDark,
        surfaceVariant = GroupDark,
        onSurfaceVariant = OnSurfaceVariantDark,
        outline = OutlineDark,
        outlineVariant = OutlineVariantDark,
        surfaceContainerLowest = SurfaceContainerLowestDark,
        surfaceContainerLow = SurfaceContainerLowDark,
        surfaceContainer = SurfaceContainerDark,
        surfaceContainerHigh = SurfaceContainerHighDark,
        surfaceContainerHighest = SurfaceContainerHighestDark,
    )
} else {
    copy(
        surface = SurfaceLight,
        background = SurfaceLight,
        onSurface = OnSurfaceLight,
        onBackground = OnSurfaceLight,
        surfaceVariant = GroupLight,
        onSurfaceVariant = OnSurfaceVariantLight,
        outline = OutlineLight,
        outlineVariant = OutlineVariantLight,
        surfaceContainerLowest = SurfaceContainerLowestLight,
        surfaceContainerLow = SurfaceContainerLowLight,
        surfaceContainer = SurfaceContainerLight,
        surfaceContainerHigh = SurfaceContainerHighLight,
        surfaceContainerHighest = SurfaceContainerHighestLight,
    )
}

/* 语义色,含今天、当前节次、冲突、危险与非本周虚线 */
val LocalSemanticColors = staticCompositionLocalOf { SemanticColors.of(LightColorScheme, darkTheme = false) }

/* 课程色查询,按配色键取三层色值 */
val LocalCourseColors = staticCompositionLocalOf { CourseColors.light }

/* 当前密度派生的网格度量 */
val LocalTimetableMetrics = staticCompositionLocalOf { TimetableMetrics.of(GridDensity.STANDARD) }

/*
 * 按当前系统字号派生的网格度量,行高与列宽随字号放大而增长,
 * 页面取这一份可保证系统字号 1.0 至 2.0 倍时网格文字不裁切。
 */
@Composable
fun rememberTimetableMetrics(density: GridDensity): TimetableMetrics {
    val typography = LocalAppTypography.current
    val fontScale = LocalDensity.current.fontScale
    return remember(density, typography, fontScale) {
        TimetableMetrics.of(density, typography, fontScale)
    }
}

/* 字体阶梯 */
val LocalAppTypography = staticCompositionLocalOf { DefaultAppTypography }

@Composable
fun SchedulerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /* 品牌主题为默认,动态取色需在设置中显式开启 */
    dynamicColor: Boolean = false,
    density: GridDensity = GridDensity.STANDARD,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) {
                dynamicDarkColorScheme(context).withBaseNeutrals(darkTheme = true)
            } else {
                dynamicLightColorScheme(context).withBaseNeutrals(darkTheme = false)
            }
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val typography = DefaultAppTypography
    val fontScale = LocalDensity.current.fontScale
    /* 令牌只在装配参数变化时重建,避免整棵子树重复组合 */
    val semanticColors = remember(colorScheme, darkTheme) {
        SemanticColors.of(colorScheme, darkTheme)
    }
    val courseColors = remember(darkTheme) { CourseColors.of(darkTheme) }
    val metrics = remember(density, typography, fontScale) {
        TimetableMetrics.of(density, typography, fontScale)
    }

    CompositionLocalProvider(
        LocalSemanticColors provides semanticColors,
        LocalCourseColors provides courseColors,
        LocalTimetableMetrics provides metrics,
        LocalAppTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
