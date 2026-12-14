package io.github.julardepick.scheduler.data.repository

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.defaultSections
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.data.store.LoadResult
import io.github.julardepick.scheduler.data.store.SaveResult
import io.github.julardepick.scheduler.domain.WeekMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

/* 课程删除的撤销快照,课程、课次与引用该课程的日程一并留存 */
data class CourseDeletion(
    val course: Course,
    val sessions: List<Session>,
    val events: List<ScheduleEvent>,
)

/*
 * 全部业务数据的唯一写入口。内存状态先行更新,随后经同一把互斥锁与同一条落盘通路持久化;
 * 密集编辑只落最新状态,写入失败保留内存状态并暴露失败标记。
 */
class SchedulerRepository(
    private val store: JsonFileStore,
    private val scope: CoroutineScope,
) {

    /* 单一写锁,所有落盘经同一通路 */
    private val writeGate = Mutex()

    /* 只保留最新待写状态,队列不堆积中间版本 */
    private val pending = AtomicReference<AppData?>(null)

    private val _data = MutableStateFlow(withDefaultTimetable(emptyData()))

    /* 界面与组件订阅的数据流 */
    val data: StateFlow<AppData> = _data.asStateFlow()

    private val _changeCount = MutableStateFlow(0L)

    /* 每次成功落盘后递增,供组件与提醒触发刷新 */
    val changeCount: StateFlow<Long> = _changeCount.asStateFlow()

    private val _loadResult = MutableStateFlow<LoadResult?>(null)

    /* 最近一次加载结论,界面据此提示回退与拒收 */
    val loadResult: StateFlow<LoadResult?> = _loadResult.asStateFlow()

    private val _writeError = MutableStateFlow<String?>(null)

    /* 最近一次落盘失败原因,成功后清空 */
    val writeError: StateFlow<String?> = _writeError.asStateFlow()

    private val _readOnly = MutableStateFlow(false)

    /* 主文件版本高于本应用时为真,期间拒绝一切写入,避免覆盖用户在新版本中的数据 */
    val readOnly: StateFlow<Boolean> = _readOnly.asStateFlow()

    /* 被拒收文件的版本号,清空数据时据此命名另存副本 */
    private var rejectedVersion: Int? = null

    /* 读取主文件并发布加载结论,不可读时以空数据启动 */
    suspend fun load(): LoadResult = writeGate.withLock {
        val result = store.load()
        _loadResult.value = result
        rejectedVersion = (result as? LoadResult.UnsupportedVersion)?.version
        _readOnly.value = rejectedVersion != null
        _data.value = withDefaultTimetable(dataOf(result))
        result
    }

    /* 等待写入空闲,供测试断言文件内容,界面不得调用 */
    suspend fun awaitIdle() {
        writeGate.withLock { store.awaitIdle() }
    }

    /* 按需备份当前主文件,供导入替换等需要留档的场景使用 */
    suspend fun backupNow(version: Int = AppData.CURRENT_SCHEMA_VERSION): File? =
        writeGate.withLock { store.backupNow(version) }

    /*
     * 版本过高时的唯一出路: 先把原文件另存到损坏目录,再以空数据重新开始;
     * 另存失败时保持只读,宁可不可用也不覆盖用户数据。
     */
    suspend fun resetRejectedData(): File? {
        val version = rejectedVersion ?: return null
        val archived = store.archiveRejected(version)
        if (archived == null) {
            _writeError.value = READ_ONLY_MESSAGE
            return null
        }
        writeGate.withLock {
            _readOnly.value = false
            rejectedVersion = null
            _loadResult.value = LoadResult.Missing(null)
            _writeError.value = null
            _data.value = withDefaultTimetable(emptyData())
        }
        return archived
    }

    /* 只读快照,供非界面消费者一次性读取 */
    fun snapshot(): AppData = _data.value

    /* 生成实体标识,前缀固定为 tt、c、sn、e */
    fun newId(prefix: String): String = prefix + ID_SEPARATOR + UUID.randomUUID()

    /* 当前课表,界面只操作活动课表 */
    fun activeTimetable(): Timetable? = activeTimetableOf(_data.value)

    /* 更新活动课表,并把总周数与节次表收敛到合法范围 */
    fun updateTimetable(transform: (Timetable) -> Timetable) = mutate { data ->
        val current = activeTimetableOf(data) ?: return@mutate data
        val updated = sanitizeTimetable(transform(current)).copy(id = current.id)
        val timetables = data.timetables.map { if (it.id == current.id) updated else it }
        val sessions = if (updated.totalWeeks == current.totalWeeks) {
            data.sessions
        } else {
            val courseIds = data.courses.filter { it.timetableId == current.id }.map { it.id }.toSet()
            data.sessions.map { session ->
                if (session.courseId in courseIds) {
                    session.copy(weeks = session.weeks.normalize(updated.totalWeeks))
                } else {
                    session
                }
            }
        }
        data.copy(timetables = timetables, sessions = sessions)
    }

    /* 删除课表,连带删除其课程与课次并清空相关日程引用 */
    fun deleteTimetable(timetableId: String) = mutate { data ->
        if (data.timetables.none { it.id == timetableId }) return@mutate data
        val courseIds = data.courses.filter { it.timetableId == timetableId }.map { it.id }.toSet()
        withDefaultTimetable(
            data.copy(
                timetables = data.timetables.filterNot { it.id == timetableId },
                courses = data.courses.filterNot { it.timetableId == timetableId },
                sessions = data.sessions.filterNot { it.courseId in courseIds },
                events = data.events.map { event ->
                    val courseId = event.courseId
                    if (courseId != null && courseId in courseIds) event.copy(courseId = null) else event
                },
            ),
        )
    }

    /* 新增或替换课程,未知配色键归一到默认键 */
    fun upsertCourse(course: Course) = mutate { data ->
        val normalized = course.copy(colorKey = CourseColorKey.normalize(course.colorKey))
        val courses = if (data.courses.any { it.id == normalized.id }) {
            data.courses.map { if (it.id == normalized.id) normalized else it }
        } else {
            data.courses + normalized
        }
        data.copy(courses = courses)
    }

    /* 删除课程,连带删除其课次并清空日程的课程引用 */
    fun deleteCourse(courseId: String) = mutate { data ->
        data.copy(
            courses = data.courses.filterNot { it.id == courseId },
            sessions = data.sessions.filterNot { it.courseId == courseId },
            events = data.events.map { if (it.courseId == courseId) it.copy(courseId = null) else it },
        )
    }

    /* 删除课程并返回撤销快照,供界面接撤销提示 */
    fun deleteCourseWithUndo(courseId: String): CourseDeletion? {
        val current = _data.value
        val course = current.courses.firstOrNull { it.id == courseId } ?: return null
        val deletion = CourseDeletion(
            course = course,
            sessions = current.sessions.filter { it.courseId == courseId },
            events = current.events.filter { it.courseId == courseId },
        )
        deleteCourse(courseId)
        return deletion
    }

    /* 撤销课程删除: 课程、课次与日程的课程引用一并还原,已存在的不重复写入 */
    fun restoreCourse(deletion: CourseDeletion) = mutate { data ->
        data.copy(
            courses = if (data.courses.any { it.id == deletion.course.id }) {
                data.courses
            } else {
                data.courses + deletion.course
            },
            sessions = data.sessions + deletion.sessions.filterNot { kept ->
                data.sessions.any { it.id == kept.id }
            },
            events = data.events.map { event ->
                deletion.events.firstOrNull { it.id == event.id } ?: event
            },
        )
    }

    /* 新增或替换课次,取值收敛到合法范围 */
    fun upsertSession(session: Session) = mutate { data ->
        val normalized = sanitizeSession(data, session)
        val sessions = if (data.sessions.any { it.id == normalized.id }) {
            data.sessions.map { if (it.id == normalized.id) normalized else it }
        } else {
            data.sessions + normalized
        }
        data.copy(sessions = sessions)
    }

    /* 删除课次,无连带 */
    fun deleteSession(sessionId: String) = mutate { data ->
        data.copy(sessions = data.sessions.filterNot { it.id == sessionId })
    }

    /* 以给定列表替换某课程的全部课次,供整门课一次提交 */
    fun replaceSessions(courseId: String, sessions: List<Session>) = mutate { data ->
        val kept = data.sessions.filterNot { it.courseId == courseId }
        val replaced = sessions.map { sanitizeSession(data, it.copy(courseId = courseId)) }
        data.copy(sessions = kept + replaced)
    }

    /* 新增或替换日程 */
    fun upsertEvent(event: ScheduleEvent) = mutate { data ->
        val events = if (data.events.any { it.id == event.id }) {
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

    /* 更新界面偏好 */
    fun updateSettings(transform: (UserSettings) -> UserSettings) = mutate { data ->
        data.copy(settings = transform(data.settings))
    }

    /* 整表替换,供导入与撤销使用,一次原子落盘 */
    fun replaceAll(data: AppData) = mutate {
        withDefaultTimetable(data.copy(schemaVersion = AppData.CURRENT_SCHEMA_VERSION))
    }

    /* 内存先行更新并提交落盘,内容未变化时不产生写入 */
    private fun mutate(transform: (AppData) -> AppData) {
        if (_readOnly.value) {
            _writeError.value = READ_ONLY_MESSAGE
            return
        }
        val current = _data.value
        val updated = transform(current)
        if (updated == current) return
        _data.value = updated
        pending.set(updated)
        flush()
    }

    /* 落盘失败后由提示条的重试动作触发,重新提交当前内存状态 */
    fun retryWrite() {
        if (_readOnly.value) {
            _writeError.value = READ_ONLY_MESSAGE
            return
        }
        pending.set(_data.value)
        flush()
    }

    /* 串行落盘,队列中只保留最新状态;失败时保留内存状态并暴露原因 */
    private fun flush() {
        scope.launch {
            writeGate.withLock {
                while (true) {
                    val next = pending.getAndSet(null) ?: break
                    when (val result = store.save(next)) {
                        is SaveResult.Written -> {
                            _writeError.value = null
                            _changeCount.value += 1
                        }

                        is SaveResult.Failed -> {
                            _writeError.value = result.message
                            break
                        }
                    }
                }
            }
        }
    }

    private fun dataOf(result: LoadResult): AppData = when (result) {
        is LoadResult.Loaded -> result.data
        is LoadResult.Recovered -> result.data
        is LoadResult.UnsupportedVersion -> emptyData()
        is LoadResult.Missing -> emptyData()
    }

    private fun emptyData(): AppData = AppData(
        schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
        /* 首次启动按竖屏单屏可容纳的工作日视图展示, 周末可在设置中开启 */
        settings = UserSettings(showWeekend = false),
    )

    /* 至少保留一张课表并让活动标识有效,避免界面无可编辑对象 */
    private fun withDefaultTimetable(data: AppData): AppData {
        if (data.timetables.isEmpty()) {
            val timetable = Timetable(
                id = DEFAULT_TIMETABLE_ID,
                name = DEFAULT_TIMETABLE_NAME,
                startEpochDay = WeekMath.startOfWeek(LocalDate.now()).toEpochDay(),
                sections = defaultSections(),
            )
            return data.copy(activeTimetableId = timetable.id, timetables = listOf(timetable))
        }
        if (data.timetables.any { it.id == data.activeTimetableId }) return data
        return data.copy(activeTimetableId = data.timetables.first().id)
    }

    private fun activeTimetableOf(data: AppData): Timetable? =
        data.timetables.firstOrNull { it.id == data.activeTimetableId } ?: data.timetables.firstOrNull()

    /* 总周数截断到合法范围,节次序号按位置重建 */
    private fun sanitizeTimetable(timetable: Timetable): Timetable {
        val weeks = timetable.totalWeeks.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
        val sections = if (timetable.sections.isEmpty()) {
            defaultSections()
        } else {
            timetable.sections.mapIndexed { index, slot ->
                val start = slot.startMinute.coerceIn(0, MINUTE_LIMIT - 1)
                SectionSlot(index + 1, start, slot.endMinute.coerceIn(start + 1, MINUTE_LIMIT))
            }
        }
        if (weeks == timetable.totalWeeks && sections == timetable.sections) return timetable
        return timetable.copy(totalWeeks = weeks, sections = sections)
    }

    /* 星期与节次收敛到合法范围,周次按所属课表截断 */
    private fun sanitizeSession(data: AppData, session: Session): Session {
        val weekday = session.weekday.coerceIn(1, 7)
        val start = session.startSection.coerceAtLeast(1)
        val end = session.endSection.coerceAtLeast(start)
        val limit = timetableOfCourse(data, session.courseId)?.totalWeeks ?: Timetable.DEFAULT_TOTAL_WEEKS
        val weeks = session.weeks.normalize(limit)
        if (weekday == session.weekday && start == session.startSection &&
            end == session.endSection && weeks == session.weeks
        ) {
            return session
        }
        return session.copy(weekday = weekday, startSection = start, endSection = end, weeks = weeks)
    }

    private fun timetableOfCourse(data: AppData, courseId: String): Timetable? {
        val timetableId = data.courses.firstOrNull { it.id == courseId }?.timetableId ?: return null
        return data.timetables.firstOrNull { it.id == timetableId }
    }

    private companion object {
        const val ID_SEPARATOR: String = "-"
        const val DEFAULT_TIMETABLE_ID: String = "tt-1"
        const val DEFAULT_TIMETABLE_NAME: String = "默认课表"
        const val MINUTE_LIMIT: Int = 1440

        /* 只读态下的写入拒绝文案,由提示条展示 */
        const val READ_ONLY_MESSAGE: String = "数据来自更新版本,当前为只读模式,修改不会保存"
    }
}
