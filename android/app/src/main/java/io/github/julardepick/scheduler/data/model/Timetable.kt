package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 课表,同时作为学期展示,持有本表的节次时间表 */
@Serializable
data class Timetable(
    val id: String,
    val name: String,
    /* 第一周周一的纪元日 */
    val startEpochDay: Long,
    val totalWeeks: Int = DEFAULT_TOTAL_WEEKS,
    /* 节次时间表,序号从 1 起连续 */
    val sections: List<SectionSlot> = defaultSections(),
) {
    companion object {
        const val MIN_TOTAL_WEEKS: Int = 1
        const val MAX_TOTAL_WEEKS: Int = 30
        const val DEFAULT_TOTAL_WEEKS: Int = 20
    }
}

/* 单个节次的时间定义,取值为当天分钟数 */
@Serializable
data class SectionSlot(
    val index: Int,
    val startMinute: Int,
    val endMinute: Int,
)

/* 默认节次时间表,上午四节、下午四节、晚上四节 */
fun defaultSections(): List<SectionSlot> = listOf(
    SectionSlot(1, 480, 525),
    SectionSlot(2, 535, 580),
    SectionSlot(3, 600, 645),
    SectionSlot(4, 655, 700),
    SectionSlot(5, 840, 885),
    SectionSlot(6, 895, 940),
    SectionSlot(7, 960, 1005),
    SectionSlot(8, 1015, 1060),
    SectionSlot(9, 1140, 1185),
    SectionSlot(10, 1195, 1240),
    SectionSlot(11, 1250, 1295),
    SectionSlot(12, 1305, 1350),
)

/* 星期名称,下标 0 对应周一 */
val weekdayNames: List<String> = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/* 星期短名称,用于网格表头 */
val weekdayShortNames: List<String> = listOf("一", "二", "三", "四", "五", "六", "日")
