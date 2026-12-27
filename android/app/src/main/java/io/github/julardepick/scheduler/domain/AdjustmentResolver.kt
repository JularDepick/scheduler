package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable

/*
 * 日期级调课/停课的校验与索引入口:
 * 记录只有在课次存在、原日期确实是该课次生效日时才算有效,其余一律忽略。
 */
object AdjustmentResolver {

    /* 某课表下全部有效记录,只返回归属于该课表课次的项 */
    fun activeOf(data: AppData, timetableId: String): List<SessionAdjustment> {
        if (data.adjustments.isEmpty()) return emptyList()
        val timetable = data.timetables.firstOrNull { it.id == timetableId } ?: return emptyList()
        val courseIds = data.courses.filter { it.timetableId == timetableId }.map { it.id }.toSet()
        val sessions = data.sessions.filter { it.courseId in courseIds }.associateBy { it.id }
        return data.adjustments.filter { isValid(timetable, sessions[it.sessionId], it) }
    }

    /* 记录是否仍指向有效课次与有效原日期 */
    fun isValid(timetable: Timetable, session: Session?, adjustment: SessionAdjustment): Boolean {
        if (session == null) return false
        val offset = adjustment.originalEpochDay - timetable.startEpochDay
        val weekday = Math.floorMod(offset, WEEK_DAYS).toInt() + 1
        val week = Math.floorDiv(offset, WEEK_DAYS).toInt() + 1
        if (!WeekMath.isWeekInRange(timetable, week)) return false
        if (weekday != session.weekday) return false
        if (!session.weeks.contains(week)) return false
        if (adjustment.kind == AdjustmentKind.RESCHEDULE && adjustment.targetEpochDay == null) return false
        return true
    }

    /* 按课次与原日期建立索引,同一键只保留最后一条 */
    fun indexOf(adjustments: List<SessionAdjustment>): Map<Pair<String, Long>, SessionAdjustment> =
        adjustments.associateBy { it.sessionId to it.originalEpochDay }

    /* 目标日期落在指定日的有效调课记录,同日调整由原日期路径处理 */
    fun movedInOn(adjustments: List<SessionAdjustment>, epochDay: Long): List<SessionAdjustment> =
        adjustments.filter {
            it.kind == AdjustmentKind.RESCHEDULE &&
                it.targetEpochDay == epochDay &&
                it.originalEpochDay != epochDay
        }

    private const val WEEK_DAYS: Long = 7L
}
