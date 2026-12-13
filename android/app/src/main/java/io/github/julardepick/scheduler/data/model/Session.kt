package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 课次级时间覆盖,取值为当天分钟数 */
@Serializable
data class ClockRange(
    val startMinute: Int,
    val endMinute: Int,
) {
    val durationMinutes: Int
        get() = endMinute - startMinute

    /* 要求起点早于终点且都落在一天之内 */
    val isValid: Boolean
        get() = startMinute in 0..1440 && endMinute in 0..1440 && endMinute > startMinute
}

/* 课次,渲染、详情与后续提醒的最小单位 */
@Serializable
data class Session(
    val id: String,
    val courseId: String,
    /* 星期,1 为周一,7 为周日 */
    val weekday: Int,
    /* 起始节次,从 1 开始 */
    val startSection: Int,
    /* 结束节次,含两端 */
    val endSection: Int,
    val weeks: WeekSet,
    val location: String = "",
    /* 非空时覆盖课程教师 */
    val teacher: String = "",
    val note: String = "",
    /* 非空时覆盖节次表时间 */
    val timeOverride: ClockRange? = null,
) {
    val sectionCount: Int
        get() = endSection - startSection + 1
}
