package io.github.julardepick.scheduler.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/* 主色种子,深浅各一套;强调色只由主色派生,不反向影响课程色 */
internal val PrimaryLight = Color(0xFF2E5AAC)
internal val PrimaryDark = Color(0xFFAEC6FF)
internal val SecondaryLight = Color(0xFF4F6272)
internal val SecondaryDark = Color(0xFFB7C9D9)
internal val TertiaryLight = Color(0xFF7D5260)
internal val TertiaryDark = Color(0xFFE3B7C0)

/* 冲突与危险为独立色,不取主色,保证两者与强调色可区分 */
internal val ConflictLight = Color(0xFFB26A00)
internal val ConflictDark = Color(0xFFFFB74D)
internal val DangerLight = Color(0xFFB3261E)
internal val DangerDark = Color(0xFFF2B8B5)

/* 当前节次相对今天在主色上偏移的明度比例 */
private const val CURRENT_ACCENT_SHIFT = 0.25f

/* 今天列的浅层底色透明度 */
private const val TODAY_TINT_ALPHA = 0.12f

/* 语义色令牌,只表达界面层级与状态;非本周与已结束不单独取色,以 StateOpacity 表达 */
@Immutable
data class SemanticColors(
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    /* 今天与当前周次 */
    val accentToday: Color,
    /* 当前节次,与今天区分明度 */
    val accentCurrent: Color,
    /* 冲突标记 */
    val accentConflict: Color,
    /* 破坏性操作与错误 */
    val danger: Color,
) {
    /* 今天列底色,强调色的浅层 */
    val todayTint: Color
        get() = accentToday.copy(alpha = TODAY_TINT_ALPHA)

    companion object {
        /* 由 Material 配色派生,强调色只用于今天、当前节次与冲突三处 */
        fun of(scheme: ColorScheme, darkTheme: Boolean): SemanticColors = SemanticColors(
            surface = scheme.surface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceVariant,
            onSurfaceVariant = scheme.onSurfaceVariant,
            outline = scheme.outline,
            outlineVariant = scheme.outlineVariant,
            accentToday = scheme.primary,
            accentCurrent = if (darkTheme) {
                lerp(scheme.primary, Color.White, CURRENT_ACCENT_SHIFT)
            } else {
                lerp(scheme.primary, Color.Black, CURRENT_ACCENT_SHIFT)
            },
            accentConflict = if (darkTheme) ConflictDark else ConflictLight,
            danger = if (darkTheme) DangerDark else DangerLight,
        )
    }
}
