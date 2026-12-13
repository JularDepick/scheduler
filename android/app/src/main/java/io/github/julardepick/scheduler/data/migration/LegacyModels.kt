package io.github.julardepick.scheduler.data.migration

import kotlinx.serialization.Serializable

/*
 * 旧格式的只读镜像,字段固定,不随新模型演进。
 * 旧文件缺字段时按默认值读取,越界值由迁移逻辑处理。
 */
@Serializable
data class LegacyAppData(
    val term: LegacyTerm = LegacyTerm(),
    val courses: List<LegacyCourse> = emptyList(),
    val events: List<LegacyEvent> = emptyList(),
    val settings: LegacySettings = LegacySettings(),
)

/* 旧学期设置,节次表为空时由迁移回落为默认节次 */
@Serializable
data class LegacyTerm(
    val name: String = "",
    /* 第一周周一,取距 1970-01-01 的天数 */
    val startEpochDay: Long = 0L,
    val totalWeeks: Int = 20,
    val sections: List<LegacySection> = emptyList(),
)

@Serializable
data class LegacySection(
    val index: Int = 0,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
)

/* 旧课程记录同时是一条时段记录,迁移时按课名与教师分组后拆成课程与课次 */
@Serializable
data class LegacyCourse(
    val id: String = "",
    val name: String = "",
    val teacher: String = "",
    val location: String = "",
    val weekday: Int = 1,
    val startSection: Int = 1,
    val endSection: Int = 1,
    val weeks: LegacyWeekRange = LegacyWeekRange(),
    /* 旧调色板索引,迁移时映射到配色键清单的同余位置 */
    val colorIndex: Int = 0,
    val note: String = "",
)

/* 旧周次三元组,parity 用字符串承载,未知取值按每周生效处理 */
@Serializable
data class LegacyWeekRange(
    val start: Int = 1,
    val end: Int = 20,
    val parity: String = "ALL",
)

@Serializable
data class LegacyEvent(
    val id: String = "",
    val title: String = "",
    val epochDay: Long = 0L,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val note: String = "",
    val done: Boolean = false,
    val courseId: String? = null,
)

@Serializable
data class LegacySettings(
    val dynamicColor: Boolean = true,
    val followSystemDark: Boolean = true,
    val darkTheme: Boolean = false,
    val showWeekend: Boolean = true,
)
