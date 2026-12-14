package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Timetable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* 一条待触发的课前提醒,时间均为 epoch 毫秒,分钟字段为当天墙钟 */
data class ClassReminder(
    val triggerAtMillis: Long,
    val startAtMillis: Long,
    val endAtMillis: Long,
    val sessionId: String,
    val courseId: String,
    val courseName: String,
    val location: String,
    val weekday: Int,
    val startSection: Int,
    val endSection: Int,
    val startMinute: Int,
    val endMinute: Int,
    val leadMinutes: Int,
)

/* 课前提醒的纯计算: 从当前时刻起找下一条未过期的课程提醒 */
object ReminderPlanner {

    /* 无活动课表、提醒关闭、不在学期内或已无后续课次时为空 */
    fun next(
        data: AppData,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ClassReminder? {
        val settings = data.settings.normalized()
        if (!settings.reminderEnabled) return null
        val timetable = activeTimetable(data) ?: return null
        val termStart = LocalDate.ofEpochDay(timetable.startEpochDay)
        val termEnd = termStart.plusDays(timetable.totalWeeks.toLong() * DAYS_PER_WEEK - 1)
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        if (nowDate.isAfter(termEnd)) return null
        val courses = data.courses
            .filter { it.timetableId == timetable.id }
            .associateBy { it.id }
        if (courses.isEmpty()) return null
        val sessionsById = data.sessions.associateBy { it.id }
        val lead = settings.reminderLeadMinutes.coerceAtLeast(0)
        var date = if (nowDate.isBefore(termStart)) termStart else nowDate
        var best: ClassReminder? = null
        while (!date.isAfter(termEnd)) {
            val week = WeekMath.weekOf(timetable, date)
            if (week in 1..timetable.totalWeeks) {
                val daySessions = data.sessions.filter {
                    it.courseId in courses && it.weekday == date.dayOfWeek.value && it.weeks.contains(week)
                }
                ScheduleClock.spansOfDay(timetable, daySessions, date.toEpochDay()).forEach { span ->
                    val triggerAt = date.atStartOfDay(zone)
                        .plusMinutes((span.startMinute - lead).toLong())
                        .toInstant()
                        .toEpochMilli()
                    if (triggerAt <= nowMillis) return@forEach
                    val session = sessionsById[span.sessionId] ?: return@forEach
                    val course = courses[span.courseId] ?: return@forEach
                    val candidate = ClassReminder(
                        triggerAtMillis = triggerAt,
                        startAtMillis = date.atStartOfDay(zone)
                            .plusMinutes(span.startMinute.toLong())
                            .toInstant()
                            .toEpochMilli(),
                        endAtMillis = date.atStartOfDay(zone)
                            .plusMinutes(span.endMinute.toLong())
                            .toInstant()
                            .toEpochMilli(),
                        sessionId = span.sessionId,
                        courseId = span.courseId,
                        courseName = course.name,
                        location = session.location,
                        weekday = span.weekday,
                        startSection = session.startSection,
                        endSection = session.endSection,
                        startMinute = span.startMinute,
                        endMinute = span.endMinute,
                        leadMinutes = lead,
                    )
                    val current = best
                    if (current == null || candidate.triggerAtMillis < current.triggerAtMillis ||
                        (candidate.triggerAtMillis == current.triggerAtMillis &&
                            candidate.sessionId < current.sessionId)
                    ) {
                        best = candidate
                    }
                }
            }
            date = date.plusDays(1)
        }
        return best
    }

    private fun activeTimetable(data: AppData): Timetable? =
        data.timetables.firstOrNull { it.id == data.activeTimetableId } ?: data.timetables.firstOrNull()

    private const val DAYS_PER_WEEK: Long = 7L
}
