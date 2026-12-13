package io.github.julardepick.scheduler.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.julardepick.scheduler.data.model.GridDensity

/* 间距刻度,界面取此处,不写裸数值 */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/* 圆角刻度 */
object Radii {
    val sm = 6.dp
    val md = 10.dp
    val lg = 16.dp
    val sheet = 24.dp
}

/* 描边宽度 */
object StrokeWidth {
    val hairline = 1.dp
    /* 当前节次竖条 */
    val accentBar = 2.dp
}

/* 状态透明度,状态只用透明度与描边表达,不改色相 */
object StateOpacity {
    /* 非本周课程块 */
    const val OUT_OF_WEEK = 0.5f
    /* 已结束课程块 */
    const val ENDED = 0.6f
}

/* 密度档位派生的网格度量,网格与编辑预览读同一份 */
@Immutable
data class TimetableMetrics(
    /* 单节行高 */
    val sectionHeight: Dp,
    /* 星期表头高度 */
    val headerHeight: Dp,
    /* 课程块文字样式 */
    val blockTextStyle: TextStyle,
    /* 课程块内边距 */
    val blockPadding: Dp,
    /* 左侧节次栏宽度 */
    val sectionColumnWidth: Dp,
    /* 单日列最小宽度 */
    val dayColumnWidth: Dp,
    /* 相邻课程块间隙 */
    val blockGap: Dp,
    /* 课程块圆角 */
    val blockCorner: Dp,
) {
    companion object {
        private val SECTION_COLUMN_WIDTH = 44.dp
        private val DAY_COLUMN_WIDTH = 84.dp
        private val BLOCK_GAP = 2.dp
        private val BLOCK_CORNER = 8.dp

        /* RELAXED 档在 label 基础上加一档行高 */
        private val RELAXED_LINE_HEIGHT_STEP = 4.sp

        /* 单一入口: 网格与编辑预览按同一密度取度量 */
        fun of(
            density: GridDensity,
            typography: AppTypography = DefaultAppTypography,
        ): TimetableMetrics = when (density) {
            GridDensity.COMPACT -> TimetableMetrics(
                sectionHeight = 48.dp,
                headerHeight = 44.dp,
                blockTextStyle = typography.caption,
                blockPadding = 2.dp,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = BLOCK_CORNER,
            )

            GridDensity.STANDARD -> TimetableMetrics(
                sectionHeight = 58.dp,
                headerHeight = 52.dp,
                blockTextStyle = typography.label,
                blockPadding = 4.dp,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = BLOCK_CORNER,
            )

            GridDensity.RELAXED -> TimetableMetrics(
                sectionHeight = 68.dp,
                headerHeight = 60.dp,
                blockTextStyle = typography.label.copy(
                    lineHeight = (typography.label.lineHeight.value + RELAXED_LINE_HEIGHT_STEP.value).sp,
                ),
                blockPadding = 6.dp,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = BLOCK_CORNER,
            )
        }
    }
}
