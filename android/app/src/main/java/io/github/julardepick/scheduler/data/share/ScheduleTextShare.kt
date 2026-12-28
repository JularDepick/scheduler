package io.github.julardepick.scheduler.data.share

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.weekdayNames
import io.github.julardepick.scheduler.data.transcode.ScheduleSelection
import io.github.julardepick.scheduler.domain.TimeFormat
import java.time.LocalDate

/* 课表文本摘要与口令的统一生成入口,范围语义与导出保持一致 */
object ScheduleTextShare {

    /* 判断选中范围是否存在可分享或可编码的课程 */
    fun hasContent(data: AppData, timetableId: String?): Boolean {
        val selected = ScheduleSelection.select(data, timetableId)
        return selected.timetables.any { table -> selected.courses.any { it.timetableId == table.id } }
    }

    /* 生成按课表与课程分组的可读摘要,包含课次、教师、地点与周次 */
    fun summary(data: AppData, timetableId: String?): String {
        val selected = ScheduleSelection.select(data, timetableId)
        val builder = StringBuilder()
        builder.append("Scheduler 课表摘要\n")
        if (selected.timetables.isEmpty()) {
            builder.append("暂无课表")
            return builder.toString()
        }
        builder.append("课表 ").append(selected.timetables.size)
            .append(" 张 · 课程 ").append(selected.courses.size)
            .append(" 门 · 课次 ").append(selected.sessions.size).append(" 条\n")
        selected.timetables.forEach { table ->
            builder.append("\n【").append(table.name.ifBlank { "未命名课表" }).append("】\n")
            val start = LocalDate.ofEpochDay(table.startEpochDay)
            builder.append("开学 ").append(TimeFormat.date(start)).append(" ")
                .append(TimeFormat.weekDay(start)).append(" · 共 ")
                .append(table.totalWeeks).append(" 周\n")
            val tableCourses = selected.courses
                .filter { it.timetableId == table.id }
                .sortedBy { it.name }
            if (tableCourses.isEmpty()) {
                builder.append("暂无课程\n")
                return@forEach
            }
            tableCourses.forEach { course ->
                builder.append("\n").append(course.name)
                if (course.shortName.isNotBlank() && course.shortName != course.name) {
                    builder.append(" (").append(course.shortName).append(")")
                }
                builder.append("\n")
                if (course.teacher.isNotBlank()) {
                    builder.append("  教师: ").append(course.teacher).append("\n")
                }
                val sessions = selected.sessions
                    .filter { it.courseId == course.id }
                    .sortedWith(compareBy({ it.weekday }, { it.startSection }, { it.endSection }))
                if (sessions.isEmpty()) {
                    builder.append("  暂未安排课次\n")
                }
                sessions.forEach { session ->
                    builder.append("  ")
                        .append(weekdayNames.getOrElse(session.weekday - 1) { "星期 " + session.weekday })
                        .append(" 第").append(session.startSection)
                    if (session.endSection != session.startSection) {
                        builder.append("-").append(session.endSection)
                    }
                    builder.append("节 · ").append(session.weeks.describe())
                    if (session.location.isNotBlank()) {
                        builder.append(" · ").append(session.location)
                    }
                    if (session.teacher.isNotBlank() && session.teacher != course.teacher) {
                        builder.append(" · ").append(session.teacher)
                    }
                    session.timeOverride?.let { range ->
                        builder.append(" · ").append(
                            TimeFormat.clockRange(range.startMinute, range.endMinute),
                        )
                    }
                    builder.append("\n")
                    if (session.note.isNotBlank()) {
                        builder.append("    备注: ").append(session.note).append("\n")
                    }
                }
                if (course.note.isNotBlank()) {
                    builder.append("  备注: ").append(course.note).append("\n")
                }
            }
        }
        return builder.toString().trimEnd()
    }

    /* 生成压缩口令,标识为空时编码全部课表 */
    fun passphrase(data: AppData, timetableId: String?): String =
        SchedulePassphrase.encode(data, timetableId)
}
