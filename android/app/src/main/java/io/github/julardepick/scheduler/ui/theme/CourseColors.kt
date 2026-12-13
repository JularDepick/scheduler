package io.github.julardepick.scheduler.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.github.julardepick.scheduler.data.model.CourseColorKey

/* 单键课程色的三层取值: container 底色、border 边框、content 文字 */
@Immutable
data class CourseColorSet(
    val container: Color,
    val border: Color,
    val content: Color,
)

/* 课程色原始取值,纯数值,供对比度单测直接读取 */
data class CourseColorArgb(
    val container: Long,
    val border: Long,
    val content: Long,
)

/* 十个配色键在深浅两套主题下的 ARGB,键集合与 CourseColorKey.all 一致 */
object CourseColorValues {

    /* 浅色主题: 浅底、深一档边框、深色文字 */
    val light: Map<String, CourseColorArgb> = mapOf(
        CourseColorKey.BLUE to CourseColorArgb(0xFFE3F2FDL, 0xFF64B5F6L, 0xFF0D47A1L),
        CourseColorKey.TEAL to CourseColorArgb(0xFFE0F2F1L, 0xFF4DB6ACL, 0xFF004D40L),
        CourseColorKey.GREEN to CourseColorArgb(0xFFE8F5E9L, 0xFF81C784L, 0xFF1B5E20L),
        CourseColorKey.AMBER to CourseColorArgb(0xFFFFF8E1L, 0xFFE6A700L, 0xFF6D4C00L),
        CourseColorKey.ORANGE to CourseColorArgb(0xFFFFF3E0L, 0xFFFFA726L, 0xFFBF360CL),
        CourseColorKey.RED to CourseColorArgb(0xFFFFEBEEL, 0xFFE57373L, 0xFFB71C1CL),
        CourseColorKey.PINK to CourseColorArgb(0xFFFCE4ECL, 0xFFF06292L, 0xFF880E4FL),
        CourseColorKey.PURPLE to CourseColorArgb(0xFFF3E5F5L, 0xFFBA68C8L, 0xFF4A148CL),
        CourseColorKey.INDIGO to CourseColorArgb(0xFFE8EAF6L, 0xFF7986CBL, 0xFF1A237EL),
        CourseColorKey.BROWN to CourseColorArgb(0xFFEFEBE9L, 0xFFA1887FL, 0xFF3E2723L),
    )

    /* 深色主题: 深底、亮一档边框、浅色文字 */
    val dark: Map<String, CourseColorArgb> = mapOf(
        CourseColorKey.BLUE to CourseColorArgb(0xFF1E2F45L, 0xFF3E6B9EL, 0xFF9CC7F0L),
        CourseColorKey.TEAL to CourseColorArgb(0xFF12332FL, 0xFF2E7F72L, 0xFF8FD8CCL),
        CourseColorKey.GREEN to CourseColorArgb(0xFF1B3320L, 0xFF3E7F4EL, 0xFF9BD8A6L),
        CourseColorKey.AMBER to CourseColorArgb(0xFF3A2E12L, 0xFF8A6D1FL, 0xFFF0CE7AL),
        CourseColorKey.ORANGE to CourseColorArgb(0xFF3B2412L, 0xFF8F5A22L, 0xFFF5BE8AL),
        CourseColorKey.RED to CourseColorArgb(0xFF3B1D1EL, 0xFF8F4648L, 0xFFF2AFB0L),
        CourseColorKey.PINK to CourseColorArgb(0xFF3A1E2BL, 0xFF8C4463L, 0xFFF0AFC5L),
        CourseColorKey.PURPLE to CourseColorArgb(0xFF2E2140L, 0xFF6F4E9BL, 0xFFCDB6F0L),
        CourseColorKey.INDIGO to CourseColorArgb(0xFF202442L, 0xFF4E5A9EL, 0xFFB0BAF0L),
        CourseColorKey.BROWN to CourseColorArgb(0xFF2E2622L, 0xFF7A6055L, 0xFFD8C0B4L),
    )

    fun of(darkTheme: Boolean): Map<String, CourseColorArgb> = if (darkTheme) dark else light
}

/* 课程色查询入口,未知键归一到默认键 */
@Immutable
class CourseColors private constructor(private val sets: Map<String, CourseColorSet>) {

    /* 键清单顺序与 CourseColorKey.all 一致,供配色选择器按序展示 */
    val keys: List<String> = CourseColorKey.all

    operator fun get(key: String): CourseColorSet =
        sets.getValue(CourseColorKey.normalize(key))

    companion object {
        val light: CourseColors = build(darkTheme = false)
        val dark: CourseColors = build(darkTheme = true)

        fun of(darkTheme: Boolean): CourseColors = if (darkTheme) dark else light

        private fun build(darkTheme: Boolean): CourseColors = CourseColors(
            CourseColorValues.of(darkTheme).mapValues { (_, argb) ->
                CourseColorSet(
                    container = Color(argb.container),
                    border = Color(argb.border),
                    content = Color(argb.content),
                )
            }
        )
    }
}
