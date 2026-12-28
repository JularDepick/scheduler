package io.github.julardepick.scheduler.data.share

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* 课表文本口令: 往返编码、范围筛选、脏文本提取与校验失败 */
class SchedulePassphraseTest {

    private val startEpochDay: Long = 20454L

    private fun timetable(id: String = "tt-1", name: String = "春季学期"): Timetable = Timetable(
        id = id,
        name = name,
        startEpochDay = startEpochDay,
        totalWeeks = 16,
    )

    private fun course(
        id: String = "c1",
        timetableId: String = "tt-1",
        name: String = "高等数学",
        shortName: String = "高数",
        teacher: String = "张老师",
        colorKey: String = CourseColorKey.TEAL,
    ): Course = Course(
        id = id,
        timetableId = timetableId,
        name = name,
        shortName = shortName,
        teacher = teacher,
        colorKey = colorKey,
    )

    private fun session(
        id: String = "sn-1",
        courseId: String = "c1",
        weekday: Int = 1,
        startSection: Int = 1,
        endSection: Int = 2,
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = startSection,
        endSection = endSection,
        weeks = WeekSet(1, 16, WeekParity.ALL),
        location = "A101",
        teacher = "李老师",
        note = "带教材",
    )

    private fun sampleData(timetables: List<Timetable> = listOf(timetable())): AppData = AppData(
        activeTimetableId = timetables.first().id,
        timetables = timetables,
        courses = listOf(course()),
        sessions = listOf(session()),
    )

    @Test
    fun roundTripKeepsTimetableCourseAndSession() {
        val data = sampleData()

        val token = SchedulePassphrase.encode(data, null)
        val result = SchedulePassphrase.decode(token)

        assertTrue(token.startsWith(SchedulePassphrase.PREFIX))
        assertTrue(result.diagnostics.isEmpty())
        val decoded = result.data
        assertNotNull(decoded)
        val draft = decoded!!
        assertEquals(data.timetables, draft.timetables)
        assertEquals(data.courses, draft.courses)
        assertEquals(data.sessions, draft.sessions)
        assertEquals(data.activeTimetableId, draft.activeTimetableId)
    }

    @Test
    fun scopeKeepsOnlySelectedTimetable() {
        val first = timetable()
        val second = timetable(id = "tt-2", name = "秋季学期")
        val data = AppData(
            activeTimetableId = first.id,
            timetables = listOf(first, second),
            courses = listOf(
                course(),
                course(id = "c2", timetableId = second.id, name = "线性代数"),
            ),
            sessions = listOf(
                session(),
                session(id = "sn-2", courseId = "c2", weekday = 2),
            ),
        )

        val scoped = SchedulePassphrase.decode(SchedulePassphrase.encode(data, second.id)).data!!
        val all = SchedulePassphrase.decode(SchedulePassphrase.encode(data, null)).data!!

        assertEquals(listOf(second.id), scoped.timetables.map { it.id })
        assertEquals(listOf("c2"), scoped.courses.map { it.id })
        assertEquals(listOf("sn-2"), scoped.sessions.map { it.id })
        assertEquals(2, all.timetables.size)
        assertEquals(2, all.courses.size)
        assertEquals(2, all.sessions.size)
    }

    @Test
    fun extractsTokenFromPastedText() {
        val token = SchedulePassphrase.encode(sampleData(), null)
        val pasted = "同学发来的课表口令:\n" + token + "\n请用 Scheduler 导入"

        assertTrue(SchedulePassphrase.containsToken(pasted))
        assertEquals(token, SchedulePassphrase.extractToken(pasted))
        assertNotNull(SchedulePassphrase.decode(pasted).data)
    }

    @Test
    fun missingTokenIsReportedAsInvalid() {
        val result = SchedulePassphrase.decode("这里没有课表口令")

        assertNull(result.data)
        assertTrue(result.diagnostics.any { it.code == SchedulePassphrase.CODE_INVALID })
    }

    @Test
    fun checksumMismatchIsRejected() {
        val token = SchedulePassphrase.encode(sampleData(), null)
        val parts = token.split(':', limit = 3)
        val last = parts[1].last()
        val changed = if (last == '0') '1' else '0'
        val corrupted = parts[0] + ":" + parts[1].dropLast(1) + changed + ":" + parts[2]

        val result = SchedulePassphrase.decode(corrupted)

        assertNull(result.data)
        assertTrue(result.diagnostics.any { it.code == SchedulePassphrase.CODE_CHECKSUM })
    }

    @Test
    fun invalidSessionReferenceIsDroppedWithWarning() {
        val data = AppData(
            activeTimetableId = "tt-1",
            timetables = listOf(timetable()),
            courses = listOf(course()),
            sessions = listOf(
                session(id = "sn-ok"),
                session(id = "sn-bad", weekday = 8),
            ),
        )

        val result = SchedulePassphrase.decode(SchedulePassphrase.encode(data, null))

        assertNotNull(result.data)
        assertEquals(listOf("sn-ok"), result.data!!.sessions.map { it.id })
        assertTrue(result.diagnostics.any { it.code == SchedulePassphrase.CODE_REFERENCE })
    }

    @Test
    fun emptyTimetablesCannotBeDecoded() {
        val result = SchedulePassphrase.decode(SchedulePassphrase.encode(AppData(), null))

        assertNull(result.data)
        assertTrue(result.diagnostics.any { it.code == SchedulePassphrase.CODE_INVALID })
    }

    @Test
    fun whitespaceAndZeroWidthCharactersAreStripped() {
        val compact = SchedulePassphrase.compact(" SCHEDULER1:\u200B1234\n5678:abc ")

        assertEquals("SCHEDULER1:12345678:abc", compact)
        assertFalse(SchedulePassphrase.containsToken("SCHEDULER2:12345678:abc"))
    }
}
