package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekSet

/* 显示块,相邻且同课程、同地点、同周次的课次合并后的渲染单位 */
data class SessionBlock(
    val course: Course,
    val weekday: Int,
    val startSection: Int,
    val endSection: Int,
    val location: String,
    val weeks: WeekSet,
    /* 合并后的成员课次,按节次升序 */
    val sessions: List<Session>,
) {
    val sectionCount: Int
        get() = endSection - startSection + 1

    /* 任一成员存在时间覆盖时,块上需要角标 */
    val timeOverridden: Boolean
        get() = sessions.any { it.timeOverride != null }

    /* 教师优先取课次级覆盖,回落到课程教师 */
    val teacher: String
        get() = sessions.firstOrNull { it.teacher.isNotBlank() }?.teacher ?: course.teacher
}

/* 课程管理页的聚合摘要 */
data class CourseSummary(
    val course: Course,
    val sessionCount: Int,
    /* 全部课次周次的并集 */
    val weeks: WeekSet,
    val weekdays: List<Int>,
    /* 去重后的地点列表,空地点不参与 */
    val locations: List<String>,
)

/* 周视图取数、重叠分组、相邻合并与按课程聚合的纯函数 */
object TimetableQuery {

    /* 按标识取课程 */
    fun courseOf(data: AppData, courseId: String): Course? =
        data.courses.firstOrNull { it.id == courseId }

    /* 某课表的全部课程 */
    fun coursesOf(data: AppData, timetableId: String): List<Course> =
        data.courses.filter { it.timetableId == timetableId }

    /* 某课表在某周生效的课次,按星期、节次与标识排序 */
    fun sessionsOfWeek(data: AppData, timetableId: String, week: Int): List<Session> {
        val courseIds = coursesOf(data, timetableId).map { it.id }.toSet()
        return data.sessions
            .filter { it.courseId in courseIds && it.weeks.contains(week) }
            .sortedWith(compareBy({ it.weekday }, { it.startSection }, { it.endSection }, { it.id }))
    }

    /* 某周的显示块,取数后合并相邻课次 */
    fun weekBlocks(data: AppData, timetableId: String, week: Int): List<SessionBlock> =
        blocks(sessionsOfWeek(data, timetableId, week), data.courses.associateBy { it.id })

    /* 合并相邻且同课程、同地点、同周次的课次,节次必须首尾相接 */
    fun blocks(sessions: Collection<Session>, courses: Map<String, Course>): List<SessionBlock> {
        val ordered = sessions.sortedWith(
            compareBy({ it.weekday }, { it.startSection }, { it.endSection }, { it.id }),
        )
        val runs = mutableListOf<MutableList<Session>>()
        ordered.forEach { session ->
            val run = runs.lastOrNull()
            val tail = run?.lastOrNull()
            if (run != null && tail != null && sameRun(tail, session)) {
                run.add(session)
            } else {
                runs.add(mutableListOf(session))
            }
        }
        return runs.mapNotNull { members -> blockOf(members, courses) }
            .sortedWith(
                compareBy(
                    { it.weekday },
                    { it.startSection },
                    { it.endSection },
                    { it.course.name },
                    { it.course.id },
                ),
            )
    }

    /* 同一天内节次区间相交的课次按传递性归组,只返回成员不少于两条的组 */
    fun overlappingGroups(sessions: Collection<Session>): List<List<Session>> {
        val groups = mutableListOf<List<Session>>()
        sessions.groupBy { it.weekday }.toSortedMap().forEach { (_, sameDay) ->
            val ordered = sameDay.sortedWith(compareBy({ it.startSection }, { it.endSection }, { it.id }))
            var current = mutableListOf<Session>()
            var reach = 0
            ordered.forEach { session ->
                if (current.isEmpty() || session.startSection <= reach) {
                    current.add(session)
                    reach = maxOf(reach, session.endSection)
                } else {
                    if (current.size > 1) groups.add(current.toList())
                    current = mutableListOf(session)
                    reach = session.endSection
                }
            }
            if (current.size > 1) groups.add(current.toList())
        }
        return groups
    }

    /* 按课程聚合课次数、周次并集、星期与地点去重列表 */
    fun summarize(data: AppData, timetableId: String): List<CourseSummary> {
        val limit = data.timetables.firstOrNull { it.id == timetableId }?.totalWeeks
            ?: Timetable.DEFAULT_TOTAL_WEEKS
        val sessionsByCourse = data.sessions.groupBy { it.courseId }
        return coursesOf(data, timetableId).sortedBy { it.name }.map { course ->
            val sessions = sessionsByCourse[course.id].orEmpty()
            CourseSummary(
                course = course,
                sessionCount = sessions.size,
                weeks = WeekSet.of(sessions.flatMap { it.weeks.weeks() }, limit),
                weekdays = sessions.map { it.weekday }.distinct().sorted(),
                locations = sessions.map { it.location }.filter { it.isNotBlank() }.distinct(),
            )
        }
    }

    private fun sameRun(previous: Session, next: Session): Boolean =
        previous.courseId == next.courseId &&
            previous.weekday == next.weekday &&
            previous.location == next.location &&
            previous.weeks == next.weeks &&
            previous.endSection + 1 == next.startSection

    private fun blockOf(members: List<Session>, courses: Map<String, Course>): SessionBlock? {
        val head = members.firstOrNull() ?: return null
        val course = courses[head.courseId] ?: return null
        return SessionBlock(
            course = course,
            weekday = head.weekday,
            startSection = head.startSection,
            endSection = members.last().endSection,
            location = head.location,
            weeks = head.weeks,
            sessions = members.toList(),
        )
    }
}
