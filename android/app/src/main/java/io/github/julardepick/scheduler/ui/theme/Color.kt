package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/* 页面底与分组面,亮色近白,深色不用纯黑;层次由描边承担,不用阴影 */
internal val SurfaceLight = Color(0xFFFBFCFD)
internal val SurfaceDark = Color(0xFF111317)
internal val GroupLight = Color(0xFFF1F3F6)
internal val GroupDark = Color(0xFF1A1D22)

/* 容器层级,由亮到暗或由暗到亮各五档,供组件按层级取面 */
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFF7F8FA)
internal val SurfaceContainerLight = Color(0xFFF4F6F8)
internal val SurfaceContainerHighLight = Color(0xFFEFF2F5)
internal val SurfaceContainerHighestLight = Color(0xFFEAEEF2)
internal val SurfaceContainerLowestDark = Color(0xFF0C0E11)
internal val SurfaceContainerLowDark = Color(0xFF15181C)
internal val SurfaceContainerDark = Color(0xFF191C21)
internal val SurfaceContainerHighDark = Color(0xFF1E2228)
internal val SurfaceContainerHighestDark = Color(0xFF24282F)

/* 主文字与次级文字,次级文字仍守住正文可读下限 */
internal val OnSurfaceLight = Color(0xFF17191C)
internal val OnSurfaceDark = Color(0xFFE7E9EC)
internal val OnSurfaceVariantLight = Color(0xFF565B63)
internal val OnSurfaceVariantDark = Color(0xFFA3A9B1)

/* 描边分两档: outline 用于块边界,outlineVariant 用于极浅分隔 */
internal val OutlineLight = Color(0xFF8A9099)
internal val OutlineDark = Color(0xFF5C626C)
internal val OutlineVariantLight = Color(0xFFE2E5E9)
internal val OutlineVariantDark = Color(0xFF2A2E34)

/* 主色种子,深浅各一套;强调色只由主色派生,不反向影响课程色 */
internal val PrimaryLight = Color(0xFF2E5AAC)
internal val PrimaryDark = Color(0xFF7FA8FF)
internal val SecondaryLight = Color(0xFF4F6272)
internal val SecondaryDark = Color(0xFFB7C9D9)
internal val TertiaryLight = Color(0xFF7D5260)
internal val TertiaryDark = Color(0xFFE3B7C0)

/* 冲突与危险为独立色,不取主色;浅色冲突色对分组面保持 4.5:1 以上 */
internal val ConflictLight = Color(0xFF8A4F00)
internal val ConflictDark = Color(0xFFFFB74D)
internal val DangerLight = Color(0xFFB3261E)
internal val DangerDark = Color(0xFFF2B8B5)

/* 当前节次相对今天的明度偏移,向黑白极点插值,深浅同一系数 */
private const val CURRENT_ACCENT_SHIFT = 0.32f

/* 今天列的浅层底色透明度 */
private const val TODAY_TINT_ALPHA = 0.12f

/* 危险色的浅层底色透明度 */
private const val DANGER_TINT_ALPHA = 0.12f

/* 按下反馈的强调色透明度,替代涟漪 */
private const val PRESSED_ALPHA = 0.08f

/* 对话框遮罩透明度,深色主题加厚以保证面板边界可辨 */
private const val SCRIM_ALPHA_LIGHT = 0.32f
private const val SCRIM_ALPHA_DARK = 0.5f

/* 开关关闭态轨道向次级文字混合的比例 */
private const val TRACK_OFF_MIX = 0.4f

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
    /* 面板与卡片的面,与页面底相差一档 */
    val panel: Color,
    /* 今天与当前周次 */
    val accentToday: Color,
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
            accentToday = scheme.primary,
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
            fieldLine = scheme.outlineVariant,
            fieldLineFocused = scheme.primary,
            trackOff = lerp(scheme.surface, scheme.onSurfaceVariant, TRACK_OFF_MIX),
            thumbOn = scheme.onPrimary,
            thumbOff = if (darkTheme) scheme.onSurfaceVariant else Color.White,
        )
    }
}