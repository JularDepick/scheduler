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

/* 圆角刻度,课程块小于面板小于弹层,形成块小于面的层次 */
object Radii {
    /* 紧凑档课程块 */
    val xs = 4.dp
    /* 标准档课程块与小控件 */
    val sm = 6.dp
    /* 宽松档课程块 */
    val md = 8.dp
    /* 分组面板与卡片 */
    val panel = 12.dp
    /* 对话框与大控件 */
    val lg = 16.dp
    /* 底部弹层 */
    val sheet = 24.dp
}

/* 描边宽度,不随密度变化 */
object StrokeWidth {
    val hairline = 1.dp
    /* 当前节次竖条 */
    val accentBar = 2.dp
}

/* 虚线描边度量,虚线表达状态而非装饰 */
@Immutable
data class DashPattern(
    val width: Dp,
    val dashLength: Dp,
    val gapLength: Dp,
)

/* 非本周虚线: 宽 1dp,虚 4dp,隔 3dp;颜色取 SemanticColors.outOfWeekOutline */
object DashedStroke {
    val outOfWeek: DashPattern = DashPattern(width = 1.dp, dashLength = 4.dp, gapLength = 3.dp)
}

/* 状态透明度,状态用透明度与描边双通道表达,不改色相 */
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
    /* 当前节次竖条宽度 */
    val currentBarWidth: Dp = StrokeWidth.accentBar,
    /* 非本周虚线描边,与透明度共同构成第二通道 */
    val outOfWeekDash: DashPattern = DashedStroke.outOfWeek,
) {
    companion object {
        /* 节次列与单日列压到 36 + 46 后,七列在 360dp 屏上恰好铺满一屏 */
        private val SECTION_COLUMN_WIDTH = 36.dp
        private val DAY_COLUMN_WIDTH = 46.dp
        /* 块间隙表达网格缝,固定 2dp,不随密度放大 */
        private val BLOCK_GAP = 2.dp

        /* RELAXED 档在 label 基础上加一档行高 */
        private val RELAXED_LINE_HEIGHT_STEP = 2.sp

        /* 单一入口: 网格与编辑预览按同一密度取度量 */
        fun of(
            density: GridDensity,
            typography: AppTypography = DefaultAppTypography,
        ): TimetableMetrics = when (density) {
            GridDensity.COMPACT -> TimetableMetrics(
                sectionHeight = 52.dp,
                headerHeight = 44.dp,
                blockTextStyle = typography.caption,
                blockPadding = Spacing.xxs,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = Radii.xs,
            )

            GridDensity.STANDARD -> TimetableMetrics(
                sectionHeight = 60.dp,
                headerHeight = 46.dp,
                blockTextStyle = typography.label,
                blockPadding = Spacing.xs,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = Radii.sm,
            )

            GridDensity.RELAXED -> TimetableMetrics(
                sectionHeight = 68.dp,
                headerHeight = 48.dp,
                blockTextStyle = typography.label.copy(
                    lineHeight = (typography.label.lineHeight.value + RELAXED_LINE_HEIGHT_STEP.value).sp,
                ),
                blockPadding = 6.dp,
                sectionColumnWidth = SECTION_COLUMN_WIDTH,
                dayColumnWidth = DAY_COLUMN_WIDTH,
                blockGap = BLOCK_GAP,
                blockCorner = Radii.md,
            )
        }
    }
}
