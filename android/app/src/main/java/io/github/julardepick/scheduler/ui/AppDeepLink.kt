package io.github.julardepick.scheduler.ui

import android.content.Intent

/*
 * 通知与桌面组件使用的深链参数。入口 Intent 只携带轻量标识,
 * 页面加载后按课表口径定位到今日课程、课表周次或日程日期。
 */
data class AppDeepLink(
    val tab: AppTab? = null,
    val courseId: String? = null,
    val sessionId: String? = null,
    val week: Int? = null,
    val epochDay: Long? = null,
) {
    val isEmpty: Boolean
        get() = tab == null && courseId == null && sessionId == null && week == null && epochDay == null

    companion object {

        const val EXTRA_TAB: String = "io.github.julardepick.scheduler.extra.TAB"
        const val EXTRA_COURSE_ID: String = "io.github.julardepick.scheduler.extra.COURSE_ID"
        const val EXTRA_SESSION_ID: String = "io.github.julardepick.scheduler.extra.SESSION_ID"
        const val EXTRA_WEEK: String = "io.github.julardepick.scheduler.extra.WEEK"
        const val EXTRA_EPOCH_DAY: String = "io.github.julardepick.scheduler.extra.EPOCH_DAY"

        const val TAB_TODAY: String = "today"
        const val TAB_TIMETABLE: String = "timetable"
        const val TAB_AGENDA: String = "agenda"
        const val TAB_SETTINGS: String = "settings"

        /* 从 Intent 解析深链,无有效参数时返回空 */
        fun fromIntent(intent: Intent?): AppDeepLink? {
            intent ?: return null
            val tab = when (intent.getStringExtra(EXTRA_TAB)) {
                TAB_TODAY -> AppTab.TODAY
                TAB_TIMETABLE -> AppTab.TIMETABLE
                TAB_AGENDA -> AppTab.AGENDA
                TAB_SETTINGS -> AppTab.SETTINGS
                else -> null
            }
            val courseId = intent.getStringExtra(EXTRA_COURSE_ID)?.ifBlank { null }
            val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)?.ifBlank { null }
            val week = intent.getIntExtra(EXTRA_WEEK, NO_WEEK).takeIf { it > 0 }
            val epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, NO_EPOCH_DAY)
                .takeIf { it != NO_EPOCH_DAY }
            val link = AppDeepLink(
                tab = tab,
                courseId = courseId,
                sessionId = sessionId,
                week = week,
                epochDay = epochDay,
            )
            return link.takeUnless { it.isEmpty }
        }

        private const val NO_WEEK = -1
        private const val NO_EPOCH_DAY = Long.MIN_VALUE
    }
}
