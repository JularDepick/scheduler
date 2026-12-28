package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/* 暖白纸面与暖炭深色底,层级靠面差和浅描边表达 */
internal val SurfaceLight = Color(0xFFFAF7F2)
internal val SurfaceDark = Color(0xFF141210)
internal val GroupLight = Color(0xFFF3EEE5)
internal val GroupDark = Color(0xFF211C17)

/* 容器层级,由亮到暗或由暗到亮各五档,供卡片与分组按层级取面 */
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFFFFDF9)
internal val SurfaceContainerLight = Color(0xFFF7F2EA)
internal val SurfaceContainerHighLight = Color(0xFFF0E9DE)
internal val SurfaceContainerHighestLight = Color(0xFFE9E1D4)
internal val SurfaceContainerLowestDark = Color(0xFF0F0D0B)
internal val SurfaceContainerLowDark = Color(0xFF1A1612)
internal val SurfaceContainerDark = Color(0xFF211C17)
internal val SurfaceContainerHighDark = Color(0xFF2A241D)
internal val SurfaceContainerHighestDark = Color(0xFF332B22)

/* 主文字取墨蓝,次级文字保留暖灰与足够正文对比度 */
internal val OnSurfaceLight = Color(0xFF1B2433)
internal val OnSurfaceDark = Color(0xFFF3EDE4)
internal val OnSurfaceVariantLight = Color(0xFF5D6573)
internal val OnSurfaceVariantDark = Color(0xFFB9B0A4)

/* 描边分两档: outline 用于强边界,outlineVariant 用于极浅分隔 */
internal val OutlineLight = Color(0xFF928C82)
internal val OutlineDark = Color(0xFF5F584F)
internal val OutlineVariantLight = Color(0xFFE4DDD2)
internal val OutlineVariantDark = Color(0xFF3A332B)

/* 品牌主色为暖橙,深浅各一套;强调色只由主色派生,不反向影响课程色 */
internal val PrimaryLight = Color(0xFFB54A12)
internal val PrimaryDark = Color(0xFFFFB27A)
internal val OnPrimaryLight = Color(0xFFFFFFFF)
internal val OnPrimaryDark = Color(0xFF4A1C00)
internal val PrimaryContainerLight = Color(0xFFFFE1CE)
internal val PrimaryContainerDark = Color(0xFF6B2C0B)
internal val OnPrimaryContainerLight = Color(0xFF3A1602)
internal val OnPrimaryContainerDark = Color(0xFFFFDBC8)
internal val SecondaryLight = Color(0xFF6B5B4E)
internal val SecondaryDark = Color(0xFFD8C7B8)
internal val TertiaryLight = Color(0xFF2F6B63)
internal val TertiaryDark = Color(0xFF8FD0C6)

/* 冲突与危险为独立色,不取主色;浅色冲突色对纸面保持 4.5:1 以上 */
internal val ConflictLight = Color(0xFF8A5208)
internal val ConflictDark = Color(0xFFFFC17A)
internal val DangerLight = Color(0xFFB3261E)
internal val DangerDark = Color(0xFFF2B8B5)

/* 当前节次相对今天的明度偏移,向黑白极点插值,深浅同一系数 */
private const val CURRENT_ACCENT_SHIFT = 0.32f

/* 今天列的浅层底色透明度 */
private const val TODAY_TINT_ALPHA = 0.12f

/* 危险色的浅层底色透明度 */
private const val DANGER_TINT_ALPHA = 0.12f

/* 按下反馈的强调色透明度,替代涟漪 */
private const val PRESSED_ALPHA = 0.10f

/* 对话框遮罩透明度,深色主题加厚以保证面板边界可辨 */
private const val SCRIM_ALPHA_LIGHT = 0.32f
private const val SCRIM_ALPHA_DARK = 0.52f

/* 开关关闭态轨道向次级文字混合的比例 */
private const val TRACK_OFF_MIX = 0.42f

/* 输入框默认描边在弱描边与强描边之间的混合比例 */
private const val FIELD_LINE_MIX = 0.6f

/* 非本周虚线描边相对 outline 向次级文字混合的比例,保证淡化后仍可辨 */
private const val OUT_OF_WEEK_DASH_MIX = 0.35f

/*
 * 语义色令牌,只表达界面层级与状态。
 * outline 只用于描边,文字一律取 onSurface 或 onSurfaceVariant。
 */
@Immutable
data class SemanticColors(
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    /* 只用于描边,不用于文字 */
    val outline: Color,
    val outlineVariant: Color,
    /* 面板与卡片的面,比页面底高一档 */
    val panel: Color,
    /* 卡片之上再抬一层的面 */
    val panelHigh: Color,
    /* 今天与主强调色 */
    val accentToday: Color,
    /* 强调色浅底与其中的文字 */
    val accentContainer: Color,
    val onAccentContainer: Color,
    /* 强调底上的文字 */
    val onAccent: Color,
    /* 当前节次,与今天区分明度 */
    val accentCurrent: Color,
    /* 冲突标记 */
    val accentConflict: Color,
    /* 破坏性操作与错误 */
    val danger: Color,
    val onDanger: Color,
    /* 非本周第二通道的虚线描边色,由 outline 向 onSurfaceVariant 混合 */
    val outOfWeekOutline: Color,
    /* 按下反馈,替代涟漪 */
    val pressed: Color,
    /* 对话框遮罩 */
    val scrim: Color,
    /* 文本输入下划线 */
    val fieldLine: Color,
    val fieldLineFocused: Color,
    /* 开关轨道与滑块 */
    val trackOff: Color,
    val thumbOn: Color,
    val thumbOff: Color,
) {
    /* 今天列底色,强调色的浅层 */
    val todayTint: Color
        get() = accentToday.copy(alpha = TODAY_TINT_ALPHA)

    /* 危险色的浅层底色,用于破坏性动作的弱化底 */
    val dangerTint: Color
        get() = danger.copy(alpha = DANGER_TINT_ALPHA)

    /* 非本周与已结束只淡化底色,文字保持原色 */
    fun dimContainer(container: Color): Color =
        lerp(container, surface, StateDim.CONTAINER_MIX)

    /* 虚线描边保留 0.8 不透明度 */
    fun dimOutline(outline: Color): Color = outline.copy(alpha = StateDim.OUTLINE_ALPHA)

    companion object {
        /* 由 Material 配色派生,强调色只用于今天、当前节次、冲突与焦点四处 */
        fun of(scheme: ColorScheme, darkTheme: Boolean): SemanticColors = SemanticColors(
            surface = scheme.surface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceVariant,
            onSurfaceVariant = scheme.onSurfaceVariant,
            outline = scheme.outline,
            outlineVariant = scheme.outlineVariant,
            panel = scheme.surfaceContainerLow,
            panelHigh = scheme.surfaceContainerHigh,
            accentToday = scheme.primary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            onAccent = scheme.onPrimary,
            accentCurrent = if (darkTheme) {
                lerp(scheme.primary, Color.White, CURRENT_ACCENT_SHIFT)
            } else {
                lerp(scheme.primary, Color.Black, CURRENT_ACCENT_SHIFT)
            },
            accentConflict = if (darkTheme) ConflictDark else ConflictLight,
            danger = if (darkTheme) DangerDark else DangerLight,
            onDanger = scheme.onError,
            outOfWeekOutline = lerp(scheme.outline, scheme.onSurfaceVariant, OUT_OF_WEEK_DASH_MIX),
            pressed = scheme.primary.copy(alpha = PRESSED_ALPHA),
            scrim = Color.Black.copy(alpha = if (darkTheme) SCRIM_ALPHA_DARK else SCRIM_ALPHA_LIGHT),
            fieldLine = lerp(scheme.outlineVariant, scheme.outline, FIELD_LINE_MIX),
            fieldLineFocused = scheme.primary,
            trackOff = lerp(scheme.surface, scheme.onSurfaceVariant, TRACK_OFF_MIX),
            thumbOn = scheme.onPrimary,
            thumbOff = if (darkTheme) scheme.onSurfaceVariant else Color.White,
        )
    }
}
