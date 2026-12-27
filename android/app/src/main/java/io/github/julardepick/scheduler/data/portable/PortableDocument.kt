package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.model.UserSettings

/* 导出信封,成员顺序即渲染顺序,主文件只保存其中的内容区 */
data class PortableDocument(
    val format: String = PortableCodec.FORMAT_NAME,
    val formatVersion: Int = PortableCodec.CURRENT_FORMAT_VERSION,
    val generator: PortableGenerator = PortableGenerator(),
    val exportedAt: String = "",
    val content: PortableContent = PortableContent(),
)

/* 生成方信息 */
data class PortableGenerator(
    val app: String = "",
    val appVersion: String = "",
    val platform: String = "",
)

/* 内容区,导出文件与主文件共用同一结构 */
data class PortableContent(
    val schemaVersion: Int = 0,
    val activeTimetableId: String = "",
    val timetables: List<PortableTimetable> = emptyList(),
    val events: List<PortableEvent> = emptyList(),
    val settings: PortableSettings = PortableSettings(),
    val adjustments: List<PortableAdjustment> = emptyList(),
)

/* 课表项,课程与课次按层级内嵌,读取时由层级回填所属标识 */
data class PortableTimetable(
    val id: String = "",
    val name: String = "",
    /* 第一周周一,格式 yyyy-MM-dd */
    val startDate: String = "",
    val totalWeeks: Int = 0,
    val sections: List<PortableSection> = emptyList(),
    val courses: List<PortableCourse> = emptyList(),
)

/* 节次时间,起止为 HH:mm */
data class PortableSection(
    val index: Int = 0,
    val start: String = "",
    val end: String = "",
)

/* 课程项,课次挂在其下 */
data class PortableCourse(
    val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val teacher: String = "",
    val note: String = "",
    val colorKey: String = "",
    val sessions: List<PortableSession> = emptyList(),
)

/* 课次项,所属课程由层级表达,不重复存 courseId */
data class PortableSession(
    val id: String = "",
    val weekday: Int = 0,
    val startSection: Int = 0,
    val endSection: Int = 0,
    val weeks: PortableWeeks = PortableWeeks(),
    val location: String = "",
    val teacher: String = "",
    val note: String = "",
    val timeOverride: PortableClockRange? = null,
)

/* 周次,区间与奇偶约束加区间外补充周次 */
data class PortableWeeks(
    val start: Int = 0,
    val end: Int = 0,
    val parity: String = "",
    val extra: List<Int> = emptyList(),
)

/* 课次级时间覆盖 */
data class PortableClockRange(
    val start: String = "",
    val end: String = "",
)

/* 日程项,note 与 done 缺省省略以保全模型字段 */
data class PortableEvent(
    val id: String = "",
    val title: String = "",
    val date: String = "",
    val start: String? = null,
    val end: String? = null,
    val courseId: String? = null,
    val note: String = "",
    val done: Boolean = false,
)

/* 日期级调课/停课,日期为 yyyy-MM-dd,时间为 HH:mm,节次可选 */
data class PortableAdjustment(
    val id: String = "",
    val sessionId: String = "",
    val originalDate: String = "",
    val kind: String = "",
    val targetDate: String? = null,
    val targetStartSection: Int? = null,
    val targetEndSection: Int? = null,
    val targetStart: String? = null,
    val targetEnd: String? = null,
    val note: String = "",
)

/* 界面偏好,枚举以大写字符串承载 */
data class PortableSettings(
    val dynamicColor: Boolean = true,
    val followSystemDark: Boolean = true,
    val darkTheme: Boolean = false,
    val showWeekend: Boolean = true,
    val density: String = "",
    val reminderEnabled: Boolean = false,
    val reminderLeadMinutes: Int = UserSettings.DEFAULT_REMINDER_LEAD_MINUTES,
)
