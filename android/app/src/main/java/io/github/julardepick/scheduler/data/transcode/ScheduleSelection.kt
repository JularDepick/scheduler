package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.AppData

/* 导出范围: 指定课表及其课程与课次,日程按引用过滤;标识为空时取全部 */
object ScheduleSelection {

    fun select(data: AppData, timetableId: String?): AppData {
        val tables = if (timetableId == null) data.timetables else data.timetables.filter { it.id == timetableId }
        val tableIds = tables.map { it.id }.toSet()
        val courses = data.courses.filter { it.timetableId in tableIds }
        val courseIds = courses.map { it.id }.toSet()
        val sessions = data.sessions.filter { it.courseId in courseIds }
        val events = data.events.filter { event ->
            val courseId = event.courseId
            courseId == null || courseIds.contains(courseId)
        }
        return data.copy(
            timetables = tables,
            courses = courses,
            sessions = sessions,
            events = events,
        )
    }
}
