package io.github.julardepick.scheduler.widget

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.color.ColorProviders
import androidx.glance.unit.ColorProvider
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.ui.theme.CourseColorValues
import io.github.julardepick.scheduler.ui.theme.OnPrimaryContainerDark
import io.github.julardepick.scheduler.ui.theme.OnPrimaryContainerLight
import io.github.julardepick.scheduler.ui.theme.OnPrimaryDark
import io.github.julardepick.scheduler.ui.theme.OnPrimaryLight
import io.github.julardepick.scheduler.ui.theme.OnSurfaceDark
import io.github.julardepick.scheduler.ui.theme.OnSurfaceLight
import io.github.julardepick.scheduler.ui.theme.OnSurfaceVariantDark
import io.github.julardepick.scheduler.ui.theme.OnSurfaceVariantLight
import io.github.julardepick.scheduler.ui.theme.PrimaryContainerDark
import io.github.julardepick.scheduler.ui.theme.PrimaryContainerLight
import io.github.julardepick.scheduler.ui.theme.PrimaryDark
import io.github.julardepick.scheduler.ui.theme.PrimaryLight
import io.github.julardepick.scheduler.ui.theme.SurfaceDark
import io.github.julardepick.scheduler.ui.theme.SurfaceLight

/* 课程底色与文字色,取自 ui/theme 的 CourseColorSet,深浅成对 */
data class WidgetCourseColors(
    val container: ColorProvider,
    val content: ColorProvider,
)

/*
 * 组件配色的唯一来源: 课程色取 ui/theme 的 CourseColorValues 深浅两套,
 * 页面底、主文字、次级文字与品牌强调色取 ui/theme/Color.kt 的同名令牌,组件内不得另写色值。
 */
object WidgetPalette {

    /* 与 SemanticColors 的 surface、onSurface、onSurfaceVariant 及主色系同源 */
    private val lightScheme = lightColorScheme(
        primary = PrimaryLight,
        onPrimary = OnPrimaryLight,
        primaryContainer = PrimaryContainerLight,
        onPrimaryContainer = OnPrimaryContainerLight,
        surface = SurfaceLight,
        onSurface = OnSurfaceLight,
        onSurfaceVariant = OnSurfaceVariantLight,
    )

    private val darkScheme = darkColorScheme(
        primary = PrimaryDark,
        onPrimary = OnPrimaryDark,
        primaryContainer = PrimaryContainerDark,
        onPrimaryContainer = OnPrimaryContainerDark,
        surface = SurfaceDark,
        onSurface = OnSurfaceDark,
        onSurfaceVariant = OnSurfaceVariantDark,
    )

    /* 组件主题,深浅由系统夜间模式在渲染时择一 */
    val theme: ColorProviders =
        androidx.glance.material3.ColorProviders(light = lightScheme, dark = darkScheme)

    /* 课程色按键缓存,未知键归一到默认键 */
    private val courses: Map<String, WidgetCourseColors> = CourseColorKey.all.associateWith { key ->
        val light = CourseColorValues.light.getValue(key)
        val dark = CourseColorValues.dark.getValue(key)
        WidgetCourseColors(
            container = ColorProvider(day = Color(light.container), night = Color(dark.container)),
            content = ColorProvider(day = Color(light.content), night = Color(dark.content)),
        )
    }

    fun course(key: String): WidgetCourseColors = courses.getValue(CourseColorKey.normalize(key))
}
