package io.github.julardepick.scheduler.data.repository

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.TermSettings
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.domain.WeekMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID

/* 全部业务数据的唯一入口,内存状态先行更新,随后异步落盘 */
class SchedulerRepository(
    private val store: JsonFileStore,
    private val scope: CoroutineScope,
) {

    private val writeMutex = Mutex()

    private val _data = MutableStateFlow(store.read() ?: freshData())

    /* 界面订阅的数据流 */
    val data: StateFlow<AppData> = _data.asStateFlow()

    /* 生成实体标识 */
    fun newId(): String = UUID.randomUUID().toString()

    /* 新增或更新课程 */
    fun upsertCourse(course: Course) = mutate { data ->
        val exists = data.courses.any { it.id == course.id }
        val courses = if (exists) {
            data.courses.map { if (it.id == course.id) course else it }
        } else {
            data.courses + course
        }
        data.copy(courses = courses)
    }

    /* 删除课程,同时解除日程对它的关联 */
    fun deleteCourse(courseId: String) = mutate { data ->
        data.copy(
            courses = data.courses.filterNot { it.id == courseId },
            events = data.events.map { if (it.courseId == courseId) it.copy(courseId = null) else it },
        )
    }

    /* 新增或更新日程 */
    fun upsertEvent(event: ScheduleEvent) = mutate { data ->
        val exists = data.events.any { it.id == event.id }
        val events = if (exists) {
            data.events.map { if (it.id == event.id) event else it }
        } else {
            data.events + event
        }
        data.copy(events = events)
    }

    /* 删除日程 */
    fun deleteEvent(eventId: String) = mutate { data ->
        data.copy(events = data.events.filterNot { it.id == eventId })
    }

    /* 切换日程完成状态 */
    fun setEventDone(eventId: String, done: Boolean) = mutate { data ->
        data.copy(events = data.events.map { if (it.id == eventId) it.copy(done = done) else it })
    }

    /* 更新学期设置 */
    fun updateTerm(transform: (TermSettings) -> TermSettings) = mutate { data ->
        data.copy(term = transform(data.term))
    }

    /* 更新界面偏好 */
    fun updateSettings(transform: (UserSettings) -> UserSettings) = mutate { data ->
        data.copy(settings = transform(data.settings))
    }

    /* 以最新学期开始日期重建节次默认值,供设置页恢复默认使用 */
    fun resetTermStart(date: LocalDate) = updateTerm { it.copy(startEpochDay = date.toEpochDay()) }

    /* 内存更新与异步落盘 */
    private fun mutate(transform: (AppData) -> AppData) {
        val updated = transform(_data.value)
        if (updated == _data.value) return
        _data.value = updated
        scope.launch {
            writeMutex.withLock { store.write(updated) }
        }
    }

    /* 首次启动时的初始数据,学期从本周一开始 */
    private fun freshData(): AppData = AppData(
        term = TermSettings(startEpochDay = WeekMath.startOfWeek(LocalDate.now()).toEpochDay()),
    )
}