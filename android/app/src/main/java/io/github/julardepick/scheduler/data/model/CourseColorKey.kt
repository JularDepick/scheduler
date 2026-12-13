package io.github.julardepick.scheduler.data.model

/* 课程配色键,只承载键名,色值由界面主题提供 */
object CourseColorKey {
    const val BLUE: String = "blue"
    const val TEAL: String = "teal"
    const val GREEN: String = "green"
    const val AMBER: String = "amber"
    const val ORANGE: String = "orange"
    const val RED: String = "red"
    const val PINK: String = "pink"
    const val PURPLE: String = "purple"
    const val INDIGO: String = "indigo"
    const val BROWN: String = "brown"

    /* 未知或废弃键的归一目标 */
    const val DEFAULT: String = BLUE

    /* 键清单顺序即同占用次数下的分配顺序 */
    val all: List<String> = listOf(BLUE, TEAL, GREEN, AMBER, ORANGE, RED, PINK, PURPLE, INDIGO, BROWN)

    /* 未知键归一到默认键 */
    fun normalize(key: String): String = if (key in all) key else DEFAULT
}
