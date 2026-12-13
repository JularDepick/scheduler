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

/* 深色配色,页面底与分组面相差约 5 个明度档,靠描边区分层次 */
private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = Color(0xFF0A1D3D),
    primaryContainer = Color(0xFF23406B),
    onPrimaryContainer = Color(0xFFD8E3FF),
    secondary = SecondaryDark,
    onSecondary = Color(0xFF1F2B33),
    secondaryContainer = Color(0xFF2A343B),
    onSecondaryContainer = Color(0xFFDCE6EE),
    tertiary = TertiaryDark,
    onTertiary = Color(0xFF3E2530),
    tertiaryContainer = Color(0xFF4A3038),
    onTertiaryContainer = Color(0xFFF7DDE3),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = GroupDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceTint = PrimaryDark,
    surfaceBright = Color(0xFF232830),
    surfaceDim = Color(0xFF0E1013),
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    inverseSurface = OnSurfaceDark,
    inverseOnSurface = Color(0xFF1B1E22),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = DangerDark,
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/* 亮色配色,近白底加极浅灰分组面,低对比但保留层级 */
private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE5F7),
    onPrimaryContainer = Color(0xFF0A1F45),
    secondary = SecondaryLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E9EE),
    onSecondaryContainer = Color(0xFF12191F),
    tertiary = TertiaryLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6E1E5),
    onTertiaryContainer = Color(0xFF2C141B),
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = GroupLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceTint = PrimaryLight,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE8EAED),
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    inverseSurface = Color(0xFF1B1E22),
    inverseOnSurface = Color(0xFFF2F3F5),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = DangerLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/* 动态取色只替换主色系,页面底、分组面与描边仍取固定基调 */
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
    /* 动态取色自 Android 12 起可用,只影响主色系 */
    dynamicColor: Boolean = true,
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
