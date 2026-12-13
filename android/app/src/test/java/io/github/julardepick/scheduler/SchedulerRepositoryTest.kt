package io.github.julardepick.scheduler

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.data.store.LoadResult
import io.github.julardepick.scheduler.data.store.StorageLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/* 仓库的写入口、级联、整表替换与加载结论 */
class SchedulerRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var store: JsonFileStore

    /* 以同步调度器构造仓库,断言前写操作已落盘 */
    private fun newRepository(): SchedulerRepository {
        store = JsonFileStore(StorageLayout(folder.newFolder()))
        return SchedulerRepository(store, CoroutineScope(Dispatchers.Unconfined))
    }

    private fun timetableId(repository: SchedulerRepository): String =
        repository.data.value.timetables.first().id

    private fun session(
        id: String,
        courseId: String,
        weekday: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: WeekSet = WeekSet(1, 16, WeekParity.ALL),
        location: String = "",
    ): Session = Session(
        id = id,
        courseId = courseId,
        weekday = weekday,
        startSection = start,
        endSection = end,
        weeks = weeks,
        location = location,
    )

    @Test
    fun missingFileStartsEmptyWithDefaultTimetable() = runBlocking {
        val repository = newRepository()

        assertTrue(repository.load() is LoadResult.Missing)

        val data = repository.data.value
        assertTrue(data.courses.isEmpty())
        assertTrue(data.sessions.isEmpty())
        assertTrue(data.events.isEmpty())
        assertEquals(1, data.timetables.size)
        assertEquals(data.timetables.first().id, data.activeTimetableId)
        assertEquals(Timetable.DEFAULT_TOTAL_WEEKS, data.timetables.first().totalWeeks)
    }

    @Test
    fun courseAndSessionsSurviveReload() = runBlocking {
        val repository = newRepository()
        repository.load()
        repository.upsertCourse(
            Course(id = "c1", timetableId = timetableId(repository), name = "高等数学", teacher = "张老师"),
        )
        repository.upsertSession(
            session(
                id = "sn1",
                courseId = "c1",
                weeks = WeekSet(1, 16, WeekParity.ODD),
                location = "A101",
            ),
        )
        repository.awaitIdle()

        val reloaded = SchedulerRepository(store, CoroutineScope(Dispatchers.Unconfined))
        assertTrue(reloaded.load() is LoadResult.Loaded)

        val data = reloaded.data.value
        assertEquals(1, data.courses.size)
        assertEquals("高等数学", data.courses.first().name)
        assertEquals(1, data.sessions.size)
        assertTrue(data.sessions.first().weeks.contains(3))
        assertFalse(data.sessions.first().weeks.contains(4))
    }

    @Test
    fun deletingCourseRemovesSessionsAndClearsEventLink() {
        val repository = newRepository()
        val timetable = timetableId(repository)
        repository.upsertCourse(Course(id = "c1", timetableId = timetable, name = "线性代数"))
        repository.upsertCourse(Course(id = "c2", timetableId = timetable, name = "大学物理"))
        repository.upsertSession(session("sn1", "c1"))
        repository.upsertSession(session("sn2", "c2"))
        repository.upsertEvent(ScheduleEvent(id = "e1", title = "交作业", epochDay = 0L, courseId = "c1"))

        repository.deleteCourse("c1")

        val data = repository.data.value
        assertEquals(listOf("c2"), data.courses.map { it.id })
        assertEquals(listOf("sn2"), data.sessions.map { it.id })
        assertNull(data.events.single().courseId)
    }

    @Test
    fun replacingSessionsKeepsOtherCourses() {
        val repository = newRepository()
        val timetable = timetableId(repository)
        repository.upsertCourse(Course(id = "c1", timetableId = timetable, name = "高等数学"))
        repository.upsertCourse(Course(id = "c2", timetableId = timetable, name = "大学物理"))
        repository.upsertSession(session("sn2", "c2"))
        repository.upsertSession(session("stale", "c1"))

        repository.replaceSessions("c1", listOf(session("a", "c1"), session("b", "c1", weekday = 3)))

        val ids = repository.data.value.sessions.map { it.id }.toSet()
        assertEquals(setOf("sn2", "a", "b"), ids)
        assertEquals(2, repository.data.value.sessions.count { it.courseId == "c1" })

        repository.replaceSessions("c1", listOf(session("c", "c1")))

        assertEquals(1, repository.data.value.sessions.count { it.courseId == "c1" })
    }

    @Test
    fun updatingTimetableTruncatesWeeks() {
        val repository = newRepository()
        repository.upsertCourse(Course(id = "c1", timetableId = timetableId(repository), name = "高等数学"))
        repository.upsertSession(session("sn1", "c1", weeks = WeekSet(1, 20, WeekParity.ALL)))

        repository.updateTimetable { it.copy(name = "春季学期", totalWeeks = 8) }

        val timetable = repository.data.value.timetables.single()
        assertEquals("春季学期", timetable.name)
        assertEquals(8, timetable.totalWeeks)
        assertEquals((1..8).toList(), repository.data.value.sessions.single().weeks.weeks())

        repository.updateTimetable { it.copy(totalWeeks = 99) }

        assertEquals(Timetable.MAX_TOTAL_WEEKS, repository.data.value.timetables.single().totalWeeks)
    }

    @Test
    fun deletingTimetableRemovesItsCoursesAndSessions() {
        val repository = newRepository()
        val timetable = timetableId(repository)
        repository.upsertCourse(Course(id = "c1", timetableId = timetable, name = "高等数学"))
        repository.upsertSession(session("sn1", "c1"))
        repository.upsertEvent(ScheduleEvent(id = "e1", title = "交作业", epochDay = 0L, courseId = "c1"))

        repository.deleteTimetable(timetable)

        val data = repository.data.value
        assertTrue(data.courses.isEmpty())
        assertTrue(data.sessions.isEmpty())
        assertNull(data.events.single().courseId)
        assertEquals(1, data.timetables.size)
        assertEquals(data.timetables.first().id, data.activeTimetableId)
    }

    @Test
    fun changeCountGrowsOncePerWrite() {
        val repository = newRepository()
        val before = repository.changeCount.value

        repository.upsertEvent(ScheduleEvent(id = "e1", title = "复习", epochDay = 1L))
        assertEquals(before + 1, repository.changeCount.value)

        repository.deleteEvent("missing")
        assertEquals(before + 1, repository.changeCount.value)

        repository.setEventDone("e1", true)
        assertTrue(repository.data.value.events.single().done)
        assertEquals(before + 2, repository.changeCount.value)
    }

    @Test
    fun replaceAllWritesWholeDataAtOnce() = runBlocking {
        val repository = newRepository()
        repository.load()
        val target = AppData(
            activeTimetableId = "tt-9",
            timetables = listOf(Timetable(id = "tt-9", name = "导入课表", startEpochDay = 100L, totalWeeks = 16)),
            courses = listOf(Course(id = "c9", timetableId = "tt-9", name = "无机化学")),
            sessions = listOf(session("sn9", "c9")),
            events = listOf(ScheduleEvent(id = "e9", title = "期末考试", epochDay = 5L)),
        )
        val before = repository.changeCount.value

        repository.replaceAll(target)

        assertEquals(before + 1, repository.changeCount.value)
        assertEquals("导入课表", repository.data.value.timetables.single().name)
        assertEquals(1, repository.data.value.sessions.size)
        repository.awaitIdle()

        val reloaded = SchedulerRepository(store, CoroutineScope(Dispatchers.Unconfined))
        reloaded.load()

        assertEquals(repository.data.value, reloaded.data.value)
    }

    @Test
    fun settingsUpdateKeepsOtherData() {
        val repository = newRepository()
        repository.upsertEvent(ScheduleEvent(id = "e1", title = "复习", epochDay = 1L))

        repository.updateSettings { it.copy(density = GridDensity.COMPACT, showWeekend = false) }

        assertEquals(GridDensity.COMPACT, repository.data.value.settings.density)
        assertFalse(repository.data.value.settings.showWeekend)
        assertEquals(1, repository.data.value.events.size)
    }

    @Test
    fun newIdCarriesPrefixAndStaysUnique() {
        val repository = newRepository()

        listOf("tt", "c", "sn", "e").forEach { prefix ->
            val id = repository.newId(prefix)
            assertTrue(id.startsWith(prefix + "-"))
            assertTrue(id.length > prefix.length + 1)
        }
        assertNotEquals(repository.newId("c"), repository.newId("c"))
    }
}
