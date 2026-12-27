package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 持久化根结构,课程与课次平铺存放,靠 timetableId 与 courseId 关联 */
@Serializable
data class AppData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val activeTimetableId: String = "",
    val timetables: List<Timetable> = emptyList(),
    val courses: List<Course> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val events: List<ScheduleEvent> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val adjustments: List<SessionAdjustment> = emptyList(),
) {
    companion object {
        /* 内容区结构版本,语义变化时递增 */
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
