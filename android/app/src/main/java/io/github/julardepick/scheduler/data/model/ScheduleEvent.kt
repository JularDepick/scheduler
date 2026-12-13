package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 日程或待办,以标识关联课程 */
@Serializable
data class ScheduleEvent(
    val id: String,
    val title: String,
    /* 日期,取距 1970-01-01 的天数 */
    val epochDay: Long,
    /* 当天起始分钟,为空表示全天事项 */
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val note: String = "",
    val done: Boolean = false,
    /* 关联课程标识,可为空 */
    val courseId: String? = null,
) {
    val isAllDay: Boolean
        get() = startMinute == null
}
