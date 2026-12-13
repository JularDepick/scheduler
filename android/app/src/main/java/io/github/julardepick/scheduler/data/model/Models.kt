package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 周次奇偶约束 */
@Serializable
enum class WeekParity {
    /* 每周都生效 */
    ALL,
    /* 仅单周生效 */
    ODD,
    /* 仅双周生效 */
    EVEN,
}

/* 课程生效的周次区间,两端含 */
@Serializable
data class WeekRange(
    val start: Int = 1,
    val end: Int = 20,
    val parity: WeekParity = WeekParity.ALL,
) {
    /* 判断指定周是否落在区间内 */
    fun contains(week: Int): Boolean {
        if (week < start || week > end) return false
        return when (parity) {
            WeekParity.ALL -> true
            WeekParity.ODD -> week % 2 != 0
            WeekParity.EVEN -> week % 2 == 0
        }
    }

    /* 以文本形式描述周次,用于列表展示 */
    fun describe(): String {
        val base = if (start == end) "$start 周" else "$start-$end 周"
        return when (parity) {
            WeekParity.ALL -> base
            WeekParity.ODD -> "$base(单)"
            WeekParity.EVEN -> "$base(双)"
        }
    }
}

/* 课程 */
@Serializable
data class Course(
    val id: String,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    /* 星期,1 表示周一,7 表示周日 */
    val weekday: Int,
    /* 起始节次,从 1 开始 */
    val startSection: Int,
    /* 结束节次,含两端 */
    val endSection: Int,
    val weeks: WeekRange = WeekRange(),
    /* 调色板索引,决定课程块底色 */
    val colorIndex: Int = 0,
    val note: String = "",
) {
    /* 课程占用的节次数 */
    val sectionCount: Int
        get() = endSection - startSection + 1
}

/* 节次时间定义 */
@Serializable
data class SectionSlot(
    val index: Int,
    val startMinute: Int,
    val endMinute: Int,
)

/* 日程或待办 */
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
    /* 是否全天事项 */
    val isAllDay: Boolean
        get() = startMinute == null
}

/* 学期设置 */
@Serializable
data class TermSettings(
    val name: String = "默认学期",
    /* 第一周周一,取距 1970-01-01 的天数 */
    val startEpochDay: Long,
    val totalWeeks: Int = 20,
    val sections: List<SectionSlot> = defaultSections(),
) {
    /* 按节次序号取时间定义 */
    fun slotOf(index: Int): SectionSlot? = sections.firstOrNull { it.index == index }
}

/* 界面偏好 */
@Serializable
data class UserSettings(
    val dynamicColor: Boolean = true,
    /* 是否跟随系统深浅色;为否时使用 darkTheme */
    val followSystemDark: Boolean = true,
    val darkTheme: Boolean = false,
    val showWeekend: Boolean = true,
)

/* 全部持久化数据 */
@Serializable
data class AppData(
    val term: TermSettings,
    val courses: List<Course> = emptyList(),
    val events: List<ScheduleEvent> = emptyList(),
    val settings: UserSettings = UserSettings(),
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