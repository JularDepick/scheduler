package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 网格密度档位,只开放三档 */
@Serializable
enum class GridDensity {
    COMPACT,
    STANDARD,
    RELAXED,
}

/* 界面偏好 */
@Serializable
data class UserSettings(
    val dynamicColor: Boolean = true,
    /* 是否跟随系统深浅色;为否时使用 darkTheme */
    val followSystemDark: Boolean = true,
    val darkTheme: Boolean = false,
    val showWeekend: Boolean = true,
    val density: GridDensity = GridDensity.STANDARD,
)
