package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* 周视图取数、重叠分组、相邻合并与课程聚合 */
class TimetableQueryTest {

    private val timetable = Timetable(id = "tt-1", name = "秋季学期", startEpochDay = 0L, totalWeeks = 16)

    private fun course(id: String, name: String = "课程" + id): Course =
        Course(id = id, timetableId = timetable.id, name = name)

    private fun session(
        id: String,
        courseId: String,
        weekday: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: WeekSet = WeekSet(1, 16, WeekParity.ALL),
        location: String = "A101",
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = start,
        endSection = end,
        weeks = weeks,
        location = location,
    )

    private fun dataOf(courses: List<Course>, sessions: List<Session>): AppData = AppData(
        activeTimetableId = timetable.id,
        timetables = listOf(timetable),
        courses = courses,
        sessions = sessions,
    )

    @Test
    fun sessionsOfWeekKeepsOnlyActiveWeeks() {
        val data = dataOf(
            listOf(course("c1")),
            listOf(
                session("sn1", "c1", weeks = WeekSet(1, 16, WeekParity.ODD)),
                session("sn2", "c1", weekday = 3),
            ),
        )

        assertEquals(listOf("sn1", "sn2"), TimetableQuery.sessionsOfWeek(data, timetable.id, 3).map { it.id })
        assertEquals(listOf("sn2"), TimetableQuery.sessionsOfWeek(data, timetable.id, 2).map { it.id })
        assertTrue(TimetableQuery.sessionsOfWeek(data, timetable.id, 17).isEmpty())
    }

    @Test
    fun weekBlocksMergeAdjacentSessions() {
        val data = dataOf(
            listOf(course("c1")),
            listOf(
                session("sn1", "c1", start = 1, end = 2),
                session("sn2", "c1", start = 3, end = 4),
                session("sn3", "c1", start = 6, end = 6),
            ),
        )

        val blocks = TimetableQuery.weekBlocks(data, timetable.id, 1)

        assertEquals(2, blocks.size)
        assertEquals(1, blocks[0].startSection)
        assertEquals(4, blocks[0].endSection)
        assertEquals(4, blocks[0].sectionCount)
        assertEquals(listOf("sn1", "sn2"), blocks[0].sessions.map { it.id })
        assertEquals(6, blocks[1].startSection)
    }

    @Test
    fun weekBlocksKeepDifferentRunsApart() {
        val data = dataOf(
            listOf(course("c1")),
            listOf(
                session("sn1", "c1", start = 1, end = 2, location = "A101"),
                session("sn2", "c1", start = 3, end = 4, location = "B203"),
                session("sn3", "c1", start = 5, end = 6, weeks = WeekSet(1, 16, WeekParity.EVEN)),
            ),
        )

        assertEquals(3, TimetableQuery.weekBlocks(data, timetable.id, 2).size)
    }

    @Test
    fun blocksSkipSessionsWithoutCourse() {
        assertTrue(TimetableQuery.blocks(listOf(session("sn1", "c9")), emptyMap()).isEmpty())
    }

    @Test
    fun overlappingGroupsMergeTransitively() {
        val sessions = listOf(
            session("a", "c1", start = 1, end = 2),
            session("b", "c1", start = 2, end = 3),
            session("c", "c1", start = 3, end = 4),
            session("d", "c2", start = 6, end = 7),
        )

        val groups = TimetableQuery.overlappingGroups(sessions)

        assertEquals(1, groups.size)
        assertEquals(listOf("a", "b", "c"), groups.first().map { it.id })
    }

    @Test
    fun overlappingGroupsStayPerWeekday() {
        val sessions = listOf(
            session("a", "c1", weekday = 1, start = 1, end = 2),
            session("b", "c2", weekday = 2, start = 1, end = 2),
        )

        assertTrue(TimetableQuery.overlappingGroups(sessions).isEmpty())
    }

    @Test
    fun summarizeAggregatesByCourse() {
        val data = dataOf(
            listOf(course("c1", "高等数学"), course("c2", "大学物理")),
            listOf(
                session("sn1", "c1", weekday = 1, start = 1, end = 2, location = "A101"),
                session("sn2", "c1", weekday = 3, start = 3, end = 4, location = "B203"),
                session("sn3", "c1", weekday = 3, start = 6, end = 7, location = "A101"),
            ),
        )

        val summaries = TimetableQuery.summarize(data, timetable.id)
        val math = summaries.first { it.course.id == "c1" }
        val physics = summaries.first { it.course.id == "c2" }

        assertEquals(3, math.sessionCount)
        assertEquals((1..16).toList(), math.weeks.weeks())
        assertEquals(listOf(1, 3), math.weekdays)
        assertEquals(listOf("A101", "B203"), math.locations)
        assertEquals(0, physics.sessionCount)
        assertTrue(physics.locations.isEmpty())
    }

    @Test
    fun summarizeSkipsOtherTimetables() {
        val foreign = Course(id = "c2", timetableId = "tt-2", name = "外校课程")
        val data = dataOf(listOf(course("c1"), foreign), listOf(session("sn1", "c1")))

        val summaries = TimetableQuery.summarize(data, timetable.id)

        assertEquals(listOf("c1"), summaries.map { it.course.id })
    }
}
