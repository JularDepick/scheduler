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
    /* 是否在课前发送本机通知 */
    val reminderEnabled: Boolean = false,
    /* 提前多少分钟提醒,取值为 REMINDER_LEAD_OPTIONS 之一 */
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_LEAD_MINUTES,
) {
    /* 将提醒提前分钟归一到可选项,其余字段原样保留 */
    fun normalized(): UserSettings {
        val lead = normalizeReminderLead(reminderLeadMinutes)
        return if (lead == reminderLeadMinutes) this else copy(reminderLeadMinutes = lead)
    }

    companion object {
        const val DEFAULT_REMINDER_LEAD_MINUTES: Int = 10

        val REMINDER_LEAD_OPTIONS: List<Int> = listOf(5, 10, 15, 30)

        /* 取距离最近的可选项,距离相同时取靠前者 */
        fun normalizeReminderLead(minutes: Int): Int =
            REMINDER_LEAD_OPTIONS.minByOrNull { kotlin.math.abs(it - minutes) } ?: DEFAULT_REMINDER_LEAD_MINUTES
    }
}
