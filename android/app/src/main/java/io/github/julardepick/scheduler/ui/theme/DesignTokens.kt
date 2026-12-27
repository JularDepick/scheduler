package io.github.julardepick.scheduler.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.julardepick.scheduler.data.model.GridDensity

/* 间距刻度,语义别名优先: 行内 8dp、页面 16dp、分区 24dp */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    /* 行内纵向内边距 */
    val rowVertical = 8.dp
    /* 页面横向内边距 */
    val pageHorizontal = 16.dp
    /* 分区之间留白,替代分隔线 */
    val sectionGap = 24.dp
}

/*
 * 圆角四档: 控件 10dp、面板 16dp、浮层 24dp、主视觉卡 24dp。
 * 层次由面差与浅描边表达,阴影只留给浮动导航、弹层、对话框与主视觉卡。
 */
object Radii {
    /* 按钮、胶囊、分段选择与课程块 */
    val control = 10.dp
    /* 面板、卡片与文本输入框 */
    val panel = 16.dp
    /* 对话框与底部弹层 */
    val overlay = 24.dp
    /* 页面主视觉卡片 */
    val hero = 24.dp
    /* 完整胶囊 */
    val pill = 100.dp
}

/* 阴影档位,常规面板不使用阴影;主视觉卡与浮动层按档取用 */
object Shadows {
    val card = 0.dp
    val hero = 8.dp
    val floating = 6.dp
    val dialog = 14.dp
}

/* 描边宽度,1dp 表达层次,1.5dp 表达焦点,2dp 表达当前态 */
object StrokeWidth {
    val hairline = 1.dp
    val focus = 1.5.dp
    val accentBar = 2.dp
    /* 自绘图标线宽 */
    val icon = 1.5.dp
}

/*
 * 控件度量。可点元素命中区不小于 48dp,视觉尺寸可小于命中区,
 * 由外层容器把命中区撑到 48dp,视觉与命中分离。
 */
object Control {
    /* 命中区下限 */
    val touchTarget = 48.dp
    /* 文本输入框,含底部下划线 */
    val fieldHeight = 52.dp
    val fieldUnderline = 1.dp
    val fieldUnderlineFocused = 2.dp
    /* 按钮 */
    val buttonHeight = 48.dp
    val buttonPaddingH = 16.dp
    /* 图标视觉尺寸 */
    val iconSize = 24.dp
    /* 顶部栏,标题带 40dp,整条命中区 48dp */
    val topBarTitleBand = 40.dp
    val topBarHeight = 56.dp
    /* 列表行 */
    val rowHeight = 56.dp
    /* 宽屏下列表与表单的内容上限, 超出后居中留白 */
    val contentMaxWidth = 960.dp
    val rowPaddingV = 12.dp
    /* 同排动作间距,破坏性动作与相邻动作再加宽 */
    val actionGap = 8.dp
    val destructiveGap = 12.dp
    /* 开关轨道与滑块,轨道 44x24,滑块 20 */
    val switchWidth = 48.dp
    val switchHeight = 28.dp
    val switchThumb = 22.dp
    val switchInset = 3.dp
    /* 分段选择,视觉 32dp 高,命中 48dp */
    val segmentHeight = 40.dp
    val segmentMinWidth = 48.dp
    val segmentPaddingH = 12.dp
    /* 对话框 */
    val dialogActionHeight = 48.dp
    val dialogMaxWidthRatio = 0.92f
    val dialogMaxHeightRatio = 0.88f
    /* 提示条 */
    val messageBarHeight = 48.dp
    /* 周次与节次点选,视觉 40dp,命中 48dp,间距 4dp 时六列铺满 360dp */
    val gridCell = 48.dp
    val gridCellVisual = 42.dp
    val gridCellGap = 4.dp
    /* 面板内边距 */
    val panelPadding = 20.dp
}

/* 动效时长,按下最短,开关与分段次之,提示条最长 */
object Motion {
    const val PRESS_MILLIS = 90
    const val TOGGLE_MILLIS = 180
    const val SEGMENT_MILLIS = 160
    const val MESSAGE_IN_MILLIS = 120
    const val SCREEN_MILLIS = 180
    const val MESSAGE_HOLD_MILLIS = 4000L
    /* 带撤销动作的提示停留更久,给用户留出反悔时间 */
    const val MESSAGE_UNDO_HOLD_MILLIS = 6000L
}

/*
 * 非本周与已结束只淡化底色与虚线描边,文字保持原色。
 * 整块降透明度会把正文对比度压到 4.5:1 以下,不再使用。
 */
object StateDim {
    /* 底色向 surface 混合的比例 */
    const val CONTAINER_MIX = 0.12f
    /* 虚线描边保留的不透明度 */
    const val OUTLINE_ALPHA = 0.8f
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

/* 由密度与系统字号派生的网格度量,网格与编辑预览读同一份 */
@Immutable
data class TimetableMetrics(
    /* 单节行高 */
    val sectionHeight: Dp,
    /* 星期表头高度 */
    val headerHeight: Dp,
    /* 课程名文字样式 */
    val blockTextStyle: TextStyle,
    /* 课程块次信息文字样式 */
    val blockDetailStyle: TextStyle,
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
    /* 节次列与表头时间样式,等宽数字 */
    val timeTextStyle: TextStyle = DefaultAppTypography.numeric,
    /* 当前节次竖条宽度 */
    val currentBarWidth: Dp = StrokeWidth.accentBar,
    /* 非本周虚线描边,与淡化底色共同构成第二通道 */
    val outOfWeekDash: DashPattern = DashedStroke.outOfWeek,
    /* 派生所用的系统字号倍率 */
    val fontScale: Float = 1f,
    /* 单节行高内可容纳的课程名行数 */
    val blockNameLines: Int = 1,
    /* 名称行之外还能容纳的次信息行数 */
    val blockDetailLines: Int = 0,
    /* 七列时单日列的可读下限 */
    val readableDayColumnWidth: Dp = 56.dp,
    /* 单日列的绝对下限,屏宽不足时压到这里仍放不下才横向滚动 */
    val minDayColumnWidth: Dp = 40.dp,
) {
    companion object {
        /* 单日列基准,紧凑档用于七列概览,标准与宽松档保证三字可读 */
        private val COMPACT_DAY_COLUMN = 44.dp
        private val STANDARD_DAY_COLUMN = 56.dp
        private val RELAXED_DAY_COLUMN = 64.dp
        /* 节次列基准,两行容纳节号与起止时间 */
        private val SECTION_COLUMN = 36.dp
        /* 块间隙表达网格缝 */
        private val BLOCK_GAP = 2.dp
        /* 单日列压缩下限,低于此宽度表头文字已放不下 */
        private val MIN_DAY_COLUMN = 40.dp
        /* 表头上下内边距 */
        private val HEADER_PADDING_V = 4.dp
        /* 列内左右内边距合计 */
        private val COLUMN_PADDING = 2.dp
        /* 课程名保留的行数,决定单节行高的下限 */
        private const val BLOCK_NAME_LINES = 2
        /* 名称两行加一行次信息之外的高度余量 */
        private val BLOCK_HEIGHT_SLACK = 2.dp
        /* 数字字宽相对字号的估算,等宽数字取 0.55 */
        private const val DIGIT_WIDTH_RATIO = 0.55f
        /* HH:mm-HH:mm 共十一个字符 */
        private const val TIME_RANGE_CHARS = 11
        private const val DATE_CHARS = 5
        /* 星期标签两个汉字 */
        private const val WEEKDAY_CHARS = 2
        /* 系统字号低于 1 倍时按 1 倍计算,只放大不缩小 */
        private const val MIN_FONT_SCALE = 1f

        /*
         * 派生规则:
         * 单节行高 = max(档位基准, 内边距 x2 + 名称行高 x2 + 次信息行高 + 余量)
         * 表头高 = max(档位基准, 表头上下内边距 x2 + 名称行高 + 次信息行高)
         * 节次列宽 = max(36dp, 起止时间文本宽 + 列内边距)
         * 单日列宽 = max(档位基准, 日期宽 + 列内边距, 星期宽 + 列内边距)
         * 行高与列宽随 fontScale 线性增长,可容纳行数不足时由 blockNameLines 与
         * blockDetailLines 兜底,页面按这两个值降级而不是裁切文字。
         */
        fun of(
            density: GridDensity,
            typography: AppTypography = DefaultAppTypography,
            fontScale: Float = 1f,
        ): TimetableMetrics {
            val scale = fontScale.coerceAtLeast(MIN_FONT_SCALE)
            val nameStyle = blockNameStyle(density, typography)
            val detailStyle = typography.caption
            val padding = when (density) {
                GridDensity.COMPACT -> 2.dp
                GridDensity.STANDARD -> 3.dp
                GridDensity.RELAXED -> 4.dp
            }
            val nameLine = lineHeightDp(nameStyle, scale)
            val detailLine = lineHeightDp(detailStyle, scale)
            val baseSection = when (density) {
                GridDensity.COMPACT -> 52.dp
                GridDensity.STANDARD -> 60.dp
                GridDensity.RELAXED -> 68.dp
            }
            val sectionHeight = (padding * 2 + nameLine * BLOCK_NAME_LINES + detailLine + BLOCK_HEIGHT_SLACK)
                .coerceAtLeast(baseSection)
            val textArea = sectionHeight - padding * 2
            val blockNameLines = ((textArea - detailLine).value / nameLine.value).toInt().coerceAtLeast(1)
            val blockDetailLines = ((textArea - nameLine * BLOCK_NAME_LINES).value / detailLine.value)
                .toInt()
                .coerceAtLeast(0)
            val baseHeader = when (density) {
                GridDensity.COMPACT -> 44.dp
                GridDensity.STANDARD -> 46.dp
                GridDensity.RELAXED -> 48.dp
            }
            val headerHeight = (HEADER_PADDING_V * 2 + nameLine + detailLine).coerceAtLeast(baseHeader)
            val sectionColumnWidth = digitWidth(typography.caption, TIME_RANGE_CHARS, scale)
                .coerceAtLeast(SECTION_COLUMN)
            val baseDay = when (density) {
                GridDensity.COMPACT -> COMPACT_DAY_COLUMN
                GridDensity.STANDARD -> STANDARD_DAY_COLUMN
                GridDensity.RELAXED -> RELAXED_DAY_COLUMN
            }
            val dayColumnWidth = digitWidth(typography.caption, DATE_CHARS, scale)
                .coerceAtLeast(cjkWidth(typography.label, WEEKDAY_CHARS, scale))
                .coerceAtLeast(baseDay)
            val minDayColumnWidth = digitWidth(typography.caption, DATE_CHARS, scale)
                .coerceAtLeast(cjkWidth(typography.label, WEEKDAY_CHARS, scale))
                .coerceAtLeast(MIN_DAY_COLUMN)
            return TimetableMetrics(
                sectionHeight = sectionHeight,
                headerHeight = headerHeight,
                blockTextStyle = nameStyle,
                blockDetailStyle = detailStyle,
                blockPadding = padding,
                sectionColumnWidth = sectionColumnWidth,
                dayColumnWidth = dayColumnWidth,
                minDayColumnWidth = minDayColumnWidth,
                blockGap = BLOCK_GAP,
                blockCorner = Radii.control,
                timeTextStyle = typography.numeric,
                fontScale = scale,
                blockNameLines = blockNameLines,
                blockDetailLines = blockDetailLines,
            )
        }

        /* 课程名统一 13 至 14sp 半粗,宽松档只增加行高 */
        private fun blockNameStyle(density: GridDensity, typography: AppTypography): TextStyle {
            val compact = typography.label.copy(fontWeight = FontWeight.SemiBold)
            val base = typography.body.copy(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
            )
            return when (density) {
                GridDensity.COMPACT -> compact
                GridDensity.STANDARD -> base
                GridDensity.RELAXED -> base.copy(lineHeight = 21.sp)
            }
        }

        /* 行高由 sp 换算为 dp,随系统字号线性增长 */
        private fun lineHeightDp(style: TextStyle, scale: Float): Dp =
            (style.lineHeight.value * scale).dp

        /* 数字宽度估算,只用于定列宽,渲染仍由文字度量决定 */
        private fun digitWidth(style: TextStyle, chars: Int, scale: Float): Dp {
            val width = chars * DIGIT_WIDTH_RATIO * style.fontSize.value * scale
            return (width + COLUMN_PADDING.value * 2).dp
        }

        /* 汉字宽度按整字宽估算 */
        private fun cjkWidth(style: TextStyle, chars: Int, scale: Float): Dp {
            val width = chars * style.fontSize.value * scale
            return (width + COLUMN_PADDING.value * 2).dp
        }
    }
}
