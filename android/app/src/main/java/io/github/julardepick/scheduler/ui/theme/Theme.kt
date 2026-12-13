package io.github.julardepick.scheduler.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import io.github.julardepick.scheduler.data.model.GridDensity

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    secondary = SecondaryDark,
    tertiary = TertiaryDark,
    error = DangerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    secondary = SecondaryLight,
    tertiary = TertiaryLight,
    error = DangerLight,
)

/* 语义色,含今天、当前节次、冲突与危险 */
val LocalSemanticColors = staticCompositionLocalOf { SemanticColors.of(LightColorScheme, darkTheme = false) }

/* 课程色查询,按配色键取三层色值 */
val LocalCourseColors = staticCompositionLocalOf { CourseColors.light }

/* 当前密度派生的网格度量 */
val LocalTimetableMetrics = staticCompositionLocalOf { TimetableMetrics.of(GridDensity.STANDARD) }

/* 六档字体 */
val LocalAppTypography = staticCompositionLocalOf { DefaultAppTypography }

@Composable
fun SchedulerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /* 动态取色自 Android 12 起可用 */
    dynamicColor: Boolean = true,
    density: GridDensity = GridDensity.STANDARD,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(
        LocalSemanticColors provides SemanticColors.of(colorScheme, darkTheme),
        LocalCourseColors provides CourseColors.of(darkTheme),
        LocalTimetableMetrics provides TimetableMetrics.of(density),
        LocalAppTypography provides DefaultAppTypography,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
