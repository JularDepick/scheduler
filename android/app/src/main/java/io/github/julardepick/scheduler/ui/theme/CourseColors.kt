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

    /* 浅色主题: 浅底 L* 94、深一档边框 L* 66、深色文字 L* 34 */
    val light: Map<String, CourseColorArgb> = mapOf(
        CourseColorKey.BLUE to CourseColorArgb(0xFFE3EFFFL, 0xFF6DA5DDL, 0xFF005484L),
        CourseColorKey.TEAL to CourseColorArgb(0xFFD2F5F1L, 0xFF3DB1AAL, 0xFF015A56L),
        CourseColorKey.GREEN to CourseColorArgb(0xFFE2F3DFL, 0xFF7DAC78L, 0xFF015E14L),
        CourseColorKey.AMBER to CourseColorArgb(0xFFFAECD7L, 0xFFBA9D63L, 0xFF654C00L),
        CourseColorKey.ORANGE to CourseColorArgb(0xFFFFEADFL, 0xFFD1926FL, 0xFF873902L),
        CourseColorKey.RED to CourseColorArgb(0xFFFFE9E6L, 0xFFDB8B83L, 0xFF972528L),
        CourseColorKey.PINK to CourseColorArgb(0xFFFFE8F0L, 0xFFD889A7L, 0xFF961A59L),
        CourseColorKey.PURPLE to CourseColorArgb(0xFFFBE8FBL, 0xFFC290C4L, 0xFF7B3182L),
        CourseColorKey.INDIGO to CourseColorArgb(0xFFF0EBFFL, 0xFFA498D5L, 0xFF4A449BL),
        CourseColorKey.BROWN to CourseColorArgb(0xFFF7ECE5L, 0xFFB79B89L, 0xFF6C482FL),
    )

    /* 深色主题: 深底 L* 25、亮一档边框 L* 42、浅色文字 L* 75 */
    val dark: Map<String, CourseColorArgb> = mapOf(
        CourseColorKey.BLUE to CourseColorArgb(0xFF283D53L, 0xFF386791L, 0xFF8FBDEFL),
        CourseColorKey.TEAL to CourseColorArgb(0xFF16423FL, 0xFF026F6AL, 0xFF6AC8C1L),
        CourseColorKey.GREEN to CourseColorArgb(0xFF2E402BL, 0xFF486C45L, 0xFF9AC494L),
        CourseColorKey.AMBER to CourseColorArgb(0xFF453A23L, 0xFF756035L, 0xFFD1B582L),
        CourseColorKey.ORANGE to CourseColorArgb(0xFF4F3628L, 0xFF87583EL, 0xFFE6AC8CL),
        CourseColorKey.RED to CourseColorArgb(0xFF533330L, 0xFF8F534DL, 0xFFEFA69EL),
        CourseColorKey.PINK to CourseColorArgb(0xFF51323EL, 0xFF8C5168L, 0xFFECA5BEL),
        CourseColorKey.PURPLE to CourseColorArgb(0xFF493549L, 0xFF7C567EL, 0xFFD8AAD9L),
        CourseColorKey.INDIGO to CourseColorArgb(0xFF3D3850L, 0xFF655D8BL, 0xFFBDB2E8L),
        CourseColorKey.BROWN to CourseColorArgb(0xFF443932L, 0xFF745F52L, 0xFFCEB4A4L),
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
