package io.github.julardepick.scheduler.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/* 课程块配色,按调色板索引取用 */
object CoursePalette {

    private val containerColors = listOf(
        Color(0xFF5C6BC0),
        Color(0xFF26A69A),
        Color(0xFFEF6C00),
        Color(0xFFAB47BC),
        Color(0xFF42A5F5),
        Color(0xFF66BB6A),
        Color(0xFFEC407A),
        Color(0xFF8D6E63),
    )

    /* 可选的调色板数量 */
    val size: Int
        get() = containerColors.size

    /* 取课程块底色 */
    fun container(index: Int): Color = containerColors[Math.floorMod(index, containerColors.size)]

    /* 取课程块文字颜色 */
    fun content(index: Int): Color = Color.White
}

/* 课程表网格尺寸 */
object TimetableMetrics {

    /* 单节行高 */
    val sectionHeight = 58.dp

    /* 表头高度 */
    val headerHeight = 52.dp

    /* 左侧节次栏宽度 */
    val sectionColumnWidth = 44.dp

    /* 单日列最小宽度 */
    val dayColumnWidth = 84.dp

    /* 课程块之间的间隙 */
    val blockGap = 2.dp

    /* 课程块圆角 */
    val blockCorner = 8.dp
}