package io.github.julardepick.scheduler

import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekRange
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.domain.WeekMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

/* 仓库与存储的行为验证 */
class SchedulerRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /* 构造以同步调度器落盘的仓库,便于断言文件内容 */
    private fun newRepository(): Pair<SchedulerRepository, JsonFileStore> {
        val store = JsonFileStore(folder.newFile("data.json").also { it.delete() })
        val scope = CoroutineScope(Dispatchers.Unconfined)
        return SchedulerRepository(store, scope) to store
    }

    @Test
    fun freshDataStartsFromCurrentWeek() {
        val (repository, _) = newRepository()
        val data = repository.data.value
        assertTrue(data.courses.isEmpty())
        assertEquals(WeekMath.startOfWeek(LocalDate.now()).toEpochDay(), data.term.startEpochDay)
    }

    @Test
    fun courseSurvivesReload() {
        val (repository, store) = newRepository()
        val course = Course(
            id = "c1",
            name = "高等数学",
            teacher = "张老师",
            location = "A101",
            weekday = 1,
            startSection = 1,
            endSection = 2,
            weeks = WeekRange(1, 16, WeekParity.ODD),
        )
        repository.upsertCourse(course)

        val reloaded = SchedulerRepository(store, CoroutineScope(Dispatchers.Unconfined))
        assertEquals(1, reloaded.data.value.courses.size)
        assertEquals("高等数学", reloaded.data.value.courses.first().name)
        assertTrue(reloaded.data.value.courses.first().weeks.contains(3))
        assertFalse(reloaded.data.value.courses.first().weeks.contains(4))
    }

    @Test
    fun deletingCourseClearsEventLink() {
        val (repository, _) = newRepository()
        repository.upsertCourse(Course(id = "c1", name = "线性代数", weekday = 2, startSection = 3, endSection = 4))
        repository.upsertEvent(ScheduleEvent(id = "e1", title = "交作业", epochDay = 0L, courseId = "c1"))

        repository.deleteCourse("c1")

        val data = repository.data.value
        assertTrue(data.courses.isEmpty())
        assertNull(data.events.first().courseId)
    }

    @Test
    fun eventDoneStateToggles() {
        val (repository, _) = newRepository()
        repository.upsertEvent(ScheduleEvent(id = "e1", title = "复习", epochDay = 100L))

        repository.setEventDone("e1", true)
        assertTrue(repository.data.value.events.first().done)

        repository.setEventDone("e1", false)
        assertFalse(repository.data.value.events.first().done)
    }

    @Test
    fun termUpdateKeepsOtherData() = runBlocking {
        val (repository, _) = newRepository()
        repository.upsertCourse(Course(id = "c1", name = "物理", weekday = 3, startSection = 1, endSection = 1))

        repository.updateTerm { it.copy(name = "春季学期", totalWeeks = 18) }

        val data = repository.data.value
        assertEquals("春季学期", data.term.name)
        assertEquals(18, data.term.totalWeeks)
        assertEquals(1, data.courses.size)
    }
}