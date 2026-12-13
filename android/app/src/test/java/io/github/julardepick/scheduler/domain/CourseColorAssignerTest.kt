package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import org.junit.Assert.assertEquals
import org.junit.Test

/* 配色键分配: 未占用优先、占用最少与确定性 */
class CourseColorAssignerTest {

    private fun course(id: String, colorKey: String = CourseColorKey.DEFAULT): Course =
        Course(id = id, timetableId = "tt-1", name = id, colorKey = colorKey)

    private fun allKeys(): List<Course> =
        CourseColorKey.all.mapIndexed { index, key -> course("c$index", key) }

    @Test
    fun emptySelectionTakesFirstKey() {
        assertEquals(CourseColorKey.BLUE, CourseColorAssigner.assign(emptyList()))
    }

    @Test
    fun unusedKeyWins() {
        val courses = listOf(course("c1", CourseColorKey.BLUE), course("c2", CourseColorKey.TEAL))

        assertEquals(CourseColorKey.GREEN, CourseColorAssigner.assign(courses))
    }

    @Test
    fun fullOccupationTakesLeastUsed() {
        assertEquals(CourseColorKey.BLUE, CourseColorAssigner.assign(allKeys()))
        assertEquals(
            CourseColorKey.TEAL,
            CourseColorAssigner.assign(allKeys() + course("extra", CourseColorKey.BLUE)),
        )
    }

    @Test
    fun tieKeepsKeyOrder() {
        val courses = allKeys() + listOf(
            course("x", CourseColorKey.GREEN),
            course("y", CourseColorKey.BLUE),
        )

        assertEquals(CourseColorKey.TEAL, CourseColorAssigner.assign(courses))
    }

    @Test
    fun unknownKeyCountsAsDefault() {
        val courses = listOf(course("c1", "unknown"), course("c2", CourseColorKey.BLUE))

        assertEquals(CourseColorKey.TEAL, CourseColorAssigner.assign(courses))
        assertEquals(2, CourseColorAssigner.counts(courses)[CourseColorKey.BLUE])
    }

    @Test
    fun assignmentIsDeterministic() {
        val courses = listOf(course("c1", CourseColorKey.BLUE), course("c2", CourseColorKey.BLUE))

        val first = CourseColorAssigner.assign(courses)

        assertEquals(CourseColorKey.TEAL, first)
        assertEquals(first, CourseColorAssigner.assign(courses))
        assertEquals(first, CourseColorAssigner.assign(courses.reversed()))
    }
}
