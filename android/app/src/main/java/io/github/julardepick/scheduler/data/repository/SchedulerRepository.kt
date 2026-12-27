package io.github.julardepick.scheduler.data.repository

import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

/* 课程删除的撤销快照,课程、课次与引用该课程的日程一并留存 */
data class CourseDeletion(
    val course: Course,
    val sessions: List<Session>,
    val events: List<ScheduleEvent>,
    val adjustments: List<SessionAdjustment> = emptyList(),
)

/* 课表删除的撤销快照,课表、课程、课次与引用其课程的日程一并留存 */
data class TimetableDeletion(
    val timetable: Timetable,
    val courses: List<Course>,
    val sessions: List<Session>,
    val events: List<ScheduleEvent>,
    val adjustments: List<SessionAdjustment> = emptyList(),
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

    /* 每次失败递增,连续相同错误文案也能触发界面重弹 */
    private val _writeErrorSeq = MutableStateFlow(0L)
    val writeErrorSeq: StateFlow<Long> = _writeErrorSeq.asStateFlow()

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

    /* 等待首次加载结论,供通知接收器等进程外入口读取已加载快照 */
    suspend fun awaitLoaded(timeoutMillis: Long = LOAD_WAIT_TIMEOUT_MILLIS): AppData? =
        withTimeoutOrNull(timeoutMillis) {
            _loadResult.first { it != null }
            _data.value
        }

    /* 按需备份当前主文件,供导入替换等需要留档的场景使用 */
    suspend fun backupNow(version: Int = AppData.CURRENT_SCHEMA_VERSION): File? =
        writeGate.withLock { store.backupNow(version) }

    /*
     * 版本过高时的唯一出路: 先把原文件另存到损坏目录,再以空数据重新开始;
     * 另存失败时保持只读,宁可不可用也不覆盖用户数据。
     */
    suspend fun resetRejectedData(): File? {
        writeGate.withLock {
            val version = rejectedVersion ?: return null
            val archived = store.archiveRejected(version)
            if (archived == null) {
                _writeError.value = READ_ONLY_MESSAGE
                _writeErrorSeq.value += 1
                return null
            }
            _readOnly.value = false
            rejectedVersion = null
            _loadResult.value = LoadResult.Missing(null)
            _writeError.value = null
            _data.value = withDefaultTimetable(emptyData())
            return archived
        }
    }

    /* 只读快照,供非界面消费者一次性读取 */
    fun snapshot(): AppData = _data.value

    /* 生成实体标识,前缀固定为 tt、c、sn、e 与 ad */
    fun newId(prefix: String): String = prefix + ID_SEPARATOR + UUID.randomUUID()

    /* 当前课表,界面只操作活动课表 */
    fun activeTimetable(): Timetable? = activeTimetableOf(_data.value)

    /* 更新活动课表,并把总周数与节次表收敛到合法范围 */
    fun updateTimetable(transform: (Timetable) -> Timetable) = mutate { data ->
        val current = activeTimetableOf(data) ?: return@mutate data
        applyTimetableUpdate(data, current.id, transform)
    }

    /* 按标识更新指定课表,供批量套用节次表与副本配置使用 */
    fun updateTimetableById(timetableId: String, transform: (Timetable) -> Timetable) = mutate { data ->
        if (data.timetables.none { it.id == timetableId }) return@mutate data
        applyTimetableUpdate(data, timetableId, transform)
    }

    private fun applyTimetableUpdate(
        data: AppData,
        timetableId: String,
        transform: (Timetable) -> Timetable,
    ): AppData {
        val current = data.timetables.firstOrNull { it.id == timetableId } ?: return data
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
        return withPrunedAdjustments(data.copy(timetables = timetables, sessions = sessions))
    }

    /* 切换活动课表,标识不存在时保持不变 */
    fun setActiveTimetable(timetableId: String) = mutate { data ->
        if (data.timetables.none { it.id == timetableId }) data else data.copy(activeTimetableId = timetableId)
    }

    /*
     * 新建课表并切换过去。给出复制源时连同其课程与课次生成新标识一并复制;
     * 未给出复制源时创建仅带默认节次表的空课表。只读态下返回空。
     */
    fun addTimetable(duplicateOf: String? = null, name: String = ""): String? {
        if (_readOnly.value) {
            _writeError.value = READ_ONLY_MESSAGE
            return null
        }
        val newTimetableId = newId(TIMETABLE_ID_PREFIX)
        mutate { data ->
            val source = duplicateOf?.let { id -> data.timetables.firstOrNull { it.id == id } }
            val baseName = name.trim().ifEmpty {
                source?.let { it.name + DUPLICATE_NAME_SUFFIX } ?: DEFAULT_NEW_TIMETABLE_NAME
            }
            val uniqueName = uniqueTimetableName(baseName, data.timetables.map { it.name }.toSet())
            val timetable = source?.copy(id = newTimetableId, name = uniqueName) ?: Timetable(
                id = newTimetableId,
                name = uniqueName,
                startEpochDay = WeekMath.startOfWeek(LocalDate.now()).toEpochDay(),
                totalWeeks = Timetable.DEFAULT_TOTAL_WEEKS,
                sections = defaultSections(),
            )
            if (source == null) {
                return@mutate data.copy(
                    activeTimetableId = newTimetableId,
                    timetables = data.timetables + timetable,
                )
            }
            val sourceCourses = data.courses.filter { it.timetableId == source.id }
            val courseIds = sourceCourses.associate { it.id to newId(COURSE_ID_PREFIX) }
            val copiedCourses = sourceCourses.map { course ->
                course.copy(
                    id = courseIds.getValue(course.id),
                    timetableId = newTimetableId,
                )
            }
            val sessionIds = mutableMapOf<String, String>()
            val copiedSessions = data.sessions
                .filter { it.courseId in courseIds }
                .map { session ->
                    val copiedId = newId(SESSION_ID_PREFIX)
                    sessionIds[session.id] = copiedId
                    session.copy(
                        id = copiedId,
                        courseId = courseIds.getValue(session.courseId),
                    )
                }
            val copiedAdjustments = data.adjustments
                .filter { it.sessionId in sessionIds }
                .map { adjustment ->
                    adjustment.copy(
                        id = newId(ADJUSTMENT_ID_PREFIX),
                        sessionId = sessionIds.getValue(adjustment.sessionId),
                    )
                }
            data.copy(
                activeTimetableId = newTimetableId,
                timetables = data.timetables + timetable,
                courses = data.courses + copiedCourses,
                sessions = data.sessions + copiedSessions,
                adjustments = data.adjustments + copiedAdjustments,
            )
        }
        return newTimetableId
    }

    /* 删除课表,连带删除其课程、课次与日期级覆盖并清空相关日程引用 */
    fun deleteTimetable(timetableId: String) = mutate { data ->
        if (data.timetables.none { it.id == timetableId }) return@mutate data
        val courseIds = data.courses.filter { it.timetableId == timetableId }.map { it.id }.toSet()
        val sessionIds = data.sessions.filter { it.courseId in courseIds }.map { it.id }.toSet()
        withDefaultTimetable(
            withPrunedAdjustments(
                data.copy(
                    timetables = data.timetables.filterNot { it.id == timetableId },
                    courses = data.courses.filterNot { it.timetableId == timetableId },
                    sessions = data.sessions.filterNot { it.courseId in courseIds },
                    events = data.events.map { event ->
                        val courseId = event.courseId
                        if (courseId != null && courseId in courseIds) event.copy(courseId = null) else event
                    },
                    adjustments = data.adjustments.filterNot { it.sessionId in sessionIds },
                ),
            ),
        )
    }

    /* 删除课表并返回撤销快照,供界面接撤销提示 */
    fun deleteTimetableWithUndo(timetableId: String): TimetableDeletion? {
        if (_readOnly.value) {
            _writeError.value = READ_ONLY_MESSAGE
            return null
        }
        val current = _data.value
        val timetable = current.timetables.firstOrNull { it.id == timetableId } ?: return null
        val courses = current.courses.filter { it.timetableId == timetableId }
        val courseIds = courses.map { it.id }.toSet()
        val sessions = current.sessions.filter { it.courseId in courseIds }
        val sessionIds = sessions.map { it.id }.toSet()
        val deletion = TimetableDeletion(
            timetable = timetable,
            courses = courses,
            sessions = sessions,
            events = current.events.filter { it.courseId in courseIds },
            adjustments = current.adjustments.filter { it.sessionId in sessionIds },
        )
        deleteTimetable(timetableId)
        return deletion
    }

    /* 撤销课表删除: 课表、课程、课次、日期级覆盖与日程的课程引用一并还原,已存在的不重复写入 */
    fun restoreTimetable(deletion: TimetableDeletion) = mutate { data ->
        if (data.timetables.any { it.id == deletion.timetable.id }) return@mutate data
        val adjustmentKeys = data.adjustments.map { it.sessionId to it.originalEpochDay }.toSet()
        val restoredAdjustments = deletion.adjustments.filterNot {
            it.sessionId to it.originalEpochDay in adjustmentKeys
        }
        data.copy(
            timetables = data.timetables + deletion.timetable,
            courses = data.courses + deletion.courses.filterNot { kept ->
                data.courses.any { it.id == kept.id }
            },
            sessions = data.sessions + deletion.sessions.filterNot { kept ->
                data.sessions.any { it.id == kept.id }
            },
            events = data.events.map { event ->
                deletion.events.firstOrNull { it.id == event.id } ?: event
            },
            adjustments = data.adjustments + restoredAdjustments,
        )
    }

    /* 新增或替换课程,未知配色键归一到默认键 */
    fun upsertCourse(course: Course) = mutate { data ->
        val normalized = sanitizeCourse(data, course)
        val courses = if (data.courses.any { it.id == normalized.id }) {
            data.courses.map { if (it.id == normalized.id) normalized else it }
        } else {
            data.courses + normalized
        }
        data.copy(courses = courses)
    }

    /* 课程与其课次一次提交,避免两次独立写入被中断后出现半成品 */
    fun saveCourse(course: Course, sessions: List<Session>) = mutate { data ->
        val normalized = sanitizeCourse(data, course)
        val courses = if (data.courses.any { it.id == normalized.id }) {
            data.courses.map { if (it.id == normalized.id) normalized else it }
        } else {
            data.courses + normalized
        }
        val kept = data.sessions.filterNot { it.courseId == normalized.id }
        val replaced = sessions.map { session ->
            sanitizeSession(data.copy(courses = courses), session.copy(courseId = normalized.id))
        }
        withPrunedAdjustments(data.copy(courses = courses, sessions = kept + replaced))
    }

    /* 删除课程,连带删除其课次与日期级覆盖并清空日程的课程引用 */
    fun deleteCourse(courseId: String) = mutate { data ->
        val sessionIds = data.sessions.filter { it.courseId == courseId }.map { it.id }.toSet()
        withPrunedAdjustments(
            data.copy(
                courses = data.courses.filterNot { it.id == courseId },
                sessions = data.sessions.filterNot { it.courseId == courseId },
                events = data.events.map { if (it.courseId == courseId) it.copy(courseId = null) else it },
                adjustments = data.adjustments.filterNot { it.sessionId in sessionIds },
            ),
        )
    }

    /* 删除课程并返回撤销快照,供界面接撤销提示 */
    fun deleteCourseWithUndo(courseId: String): CourseDeletion? {
        val current = _data.value
        val course = current.courses.firstOrNull { it.id == courseId } ?: return null
        val sessions = current.sessions.filter { it.courseId == courseId }
        val sessionIds = sessions.map { it.id }.toSet()
        val deletion = CourseDeletion(
            course = course,
            sessions = sessions,
            events = current.events.filter { it.courseId == courseId },
            adjustments = current.adjustments.filter { it.sessionId in sessionIds },
        )
        deleteCourse(courseId)
        return deletion
    }

    /* 撤销课程删除: 课程、课次、日期级覆盖与日程的课程引用一并还原,已存在的不重复写入 */
    fun restoreCourse(deletion: CourseDeletion) = mutate { data ->
        val adjustmentKeys = data.adjustments.map { it.sessionId to it.originalEpochDay }.toSet()
        val restoredAdjustments = deletion.adjustments.filterNot {
            it.sessionId to it.originalEpochDay in adjustmentKeys
        }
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
            adjustments = data.adjustments + restoredAdjustments,
        )
    }

    /* 新增或替换课次,取值收敛到合法范围,失效的日期级覆盖同步清理 */
    fun upsertSession(session: Session) = mutate { data ->
        val normalized = sanitizeSession(data, session)
        val sessions = if (data.sessions.any { it.id == normalized.id }) {
            data.sessions.map { if (it.id == normalized.id) normalized else it }
        } else {
            data.sessions + normalized
        }
        withPrunedAdjustments(data.copy(sessions = sessions))
    }

    /* 删除课次,连带清理其日期级覆盖 */
    fun deleteSession(sessionId: String) = mutate { data ->
        withPrunedAdjustments(
            data.copy(
                sessions = data.sessions.filterNot { it.id == sessionId },
                adjustments = data.adjustments.filterNot { it.sessionId == sessionId },
            ),
        )
    }

    /* 以给定列表替换某课程的全部课次,供整门课一次提交,失效的日期级覆盖同步清理 */
    fun replaceSessions(courseId: String, sessions: List<Session>) = mutate { data ->
        val kept = data.sessions.filterNot { it.courseId == courseId }
        val replaced = sessions.map { sanitizeSession(data, it.copy(courseId = courseId)) }
        withPrunedAdjustments(data.copy(sessions = kept + replaced))
    }

    /* 新增或替换日期级调课/停课,同一课次同原日期只保留一条 */
    fun upsertAdjustment(adjustment: SessionAdjustment) = mutate { data ->
        val normalized = sanitizeAdjustment(data, adjustment) ?: return@mutate data
        val kept = data.adjustments.filterNot {
            it.sessionId == normalized.sessionId && it.originalEpochDay == normalized.originalEpochDay
        }
        data.copy(adjustments = kept + normalized)
    }

    /* 按标识删除日期级覆盖 */
    fun deleteAdjustment(adjustmentId: String) = mutate { data ->
        data.copy(adjustments = data.adjustments.filterNot { it.id == adjustmentId })
    }

    /* 按课次与原日期取消覆盖 */
    fun deleteAdjustmentFor(sessionId: String, originalEpochDay: Long) = mutate { data ->
        data.copy(
            adjustments = data.adjustments.filterNot {
                it.sessionId == sessionId && it.originalEpochDay == originalEpochDay
            },
        )
    }

    /* 读取某课次某日的覆盖记录,不存在时为空 */
    fun adjustmentFor(sessionId: String, originalEpochDay: Long): SessionAdjustment? =
        _data.value.adjustments.firstOrNull {
            it.sessionId == sessionId && it.originalEpochDay == originalEpochDay
        }

    /* 读取某课次的全部覆盖记录,按日期升序 */
    fun adjustmentsFor(sessionId: String): List<SessionAdjustment> =
        _data.value.adjustments.filter { it.sessionId == sessionId }
            .sortedBy { it.originalEpochDay }

    /* 新增或替换日程 */
    fun upsertEvent(event: ScheduleEvent) = mutate { data ->
        val normalized = event.copy(
            startMinute = event.startMinute?.takeIf { it in 0..1440 },
            endMinute = event.endMinute?.takeIf { it in 0..1440 },
        ).let { value ->
            if (value.startMinute != null && value.endMinute != null && value.endMinute <= value.startMinute) {
                value.copy(startMinute = null, endMinute = null)
            } else if (value.startMinute == null && value.endMinute != null) {
                value.copy(endMinute = null)
            } else {
                value
            }
        }
        val events = if (data.events.any { it.id == event.id }) {
            data.events.map { if (it.id == event.id) normalized else it }
        } else {
            data.events + normalized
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
        data.copy(settings = transform(data.settings).normalized())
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
                            _writeErrorSeq.value += 1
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
        /* 首次启动使用品牌主题与工作周视图, 周末与动态取色可在设置中开启 */
        settings = UserSettings(dynamicColor = false, showWeekend = false),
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

    /* 课程所属课表必须存在,未知配色键归一到默认键 */
    private fun sanitizeCourse(data: AppData, course: Course): Course {
        val timetableId = if (data.timetables.any { it.id == course.timetableId }) {
            course.timetableId
        } else {
            data.activeTimetableId.ifEmpty { data.timetables.firstOrNull()?.id.orEmpty() }
        }
        val colorKey = CourseColorKey.normalize(course.colorKey)
        if (timetableId == course.timetableId && colorKey == course.colorKey) return course
        return course.copy(timetableId = timetableId, colorKey = colorKey)
    }

    /* 同名课表追加序号,保证名称可辨认 */
    private fun uniqueTimetableName(base: String, used: Set<String>): String {
        if (base !in used) return base
        var index = 2
        while (base + " " + index in used) index++
        return base + " " + index
    }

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
        val timeOverride = session.timeOverride?.takeIf { it.isValid }
        if (weekday == session.weekday && start == session.startSection &&
            end == session.endSection && weeks == session.weeks && timeOverride == session.timeOverride
        ) {
            return session
        }
        return session.copy(
            weekday = weekday,
            startSection = start,
            endSection = end,
            weeks = weeks,
            timeOverride = timeOverride,
        )
    }

    private fun timetableOfCourse(data: AppData, courseId: String): Timetable? {
        val timetableId = data.courses.firstOrNull { it.id == courseId }?.timetableId ?: return null
        return data.timetables.firstOrNull { it.id == timetableId }
    }

    /* 日期级覆盖收敛: 原日期必须仍是课次生效日,目标字段按类型归一 */
    private fun sanitizeAdjustment(data: AppData, adjustment: SessionAdjustment): SessionAdjustment? {
        val session = data.sessions.firstOrNull { it.id == adjustment.sessionId } ?: return null
        val timetable = timetableOfCourse(data, session.courseId) ?: return null
        val originalWeek = WeekMath.weekOf(
            LocalDate.ofEpochDay(adjustment.originalEpochDay),
            timetable.startEpochDay,
        )
        val offset = adjustment.originalEpochDay - timetable.startEpochDay
        val weekday = Math.floorMod(offset, 7L).toInt() + 1
        if (!WeekMath.isWeekInRange(timetable, originalWeek)) return null
        if (weekday != session.weekday || !session.weeks.contains(originalWeek)) return null
        if (adjustment.kind == AdjustmentKind.RESCHEDULE && adjustment.targetEpochDay == null) return null
        if (adjustment.kind == AdjustmentKind.CANCEL) {
            return adjustment.copy(
                targetEpochDay = null,
                targetStartSection = null,
                targetEndSection = null,
                targetStartMinute = null,
                targetEndMinute = null,
                note = adjustment.note.trim(),
            )
        }
        val startSection = adjustment.targetStartSection?.coerceAtLeast(1)
        val endSection = adjustment.targetEndSection?.coerceAtLeast(1)?.let { end ->
            val start = startSection ?: session.startSection.coerceAtLeast(1)
            maxOf(start, end)
        }
        val explicitRange = adjustment.targetRange
        val startMinute = when {
            explicitRange != null -> explicitRange.startMinute
            adjustment.targetStartMinute != null &&
                adjustment.targetStartMinute in 0..MINUTE_LIMIT -> adjustment.targetStartMinute
            else -> null
        }
        val endMinute = when {
            explicitRange != null -> explicitRange.endMinute
            startMinute != null && adjustment.targetEndMinute != null &&
                adjustment.targetEndMinute in 0..MINUTE_LIMIT &&
                adjustment.targetEndMinute > startMinute -> adjustment.targetEndMinute
            else -> null
        }
        return adjustment.copy(
            targetEpochDay = adjustment.targetEpochDay,
            targetStartSection = startSection,
            targetEndSection = endSection,
            targetStartMinute = startMinute,
            targetEndMinute = endMinute,
            note = adjustment.note.trim(),
        )
    }

    /* 判断已有记录在给定数据下是否仍有效,用于清理失效覆盖 */
    private fun adjustmentIsValid(data: AppData, adjustment: SessionAdjustment): Boolean {
        val session = data.sessions.firstOrNull { it.id == adjustment.sessionId } ?: return false
        val timetable = timetableOfCourse(data, session.courseId) ?: return false
        val originalWeek = WeekMath.weekOf(
            LocalDate.ofEpochDay(adjustment.originalEpochDay),
            timetable.startEpochDay,
        )
        val offset = adjustment.originalEpochDay - timetable.startEpochDay
        val weekday = Math.floorMod(offset, 7L).toInt() + 1
        if (!WeekMath.isWeekInRange(timetable, originalWeek)) return false
        if (weekday != session.weekday || !session.weeks.contains(originalWeek)) return false
        if (adjustment.kind == AdjustmentKind.RESCHEDULE && adjustment.targetEpochDay == null) return false
        return true
    }

    private fun withPrunedAdjustments(data: AppData): AppData {
        if (data.adjustments.isEmpty()) return data
        val kept = data.adjustments.filter { adjustmentIsValid(data, it) }
        return if (kept.size == data.adjustments.size) data else data.copy(adjustments = kept)
    }

    private companion object {
        const val ID_SEPARATOR: String = "-"
        const val TIMETABLE_ID_PREFIX: String = "tt"
        const val COURSE_ID_PREFIX: String = "c"
        const val SESSION_ID_PREFIX: String = "sn"
        const val ADJUSTMENT_ID_PREFIX: String = "ad"
        const val DEFAULT_TIMETABLE_ID: String = "tt-1"
        const val DEFAULT_TIMETABLE_NAME: String = "默认课表"
        const val DEFAULT_NEW_TIMETABLE_NAME: String = "新课程表"
        const val DUPLICATE_NAME_SUFFIX: String = " 副本"
        const val MINUTE_LIMIT: Int = 1440
        const val LOAD_WAIT_TIMEOUT_MILLIS: Long = 5000L

        /* 只读态下的写入拒绝文案,由提示条展示 */
        const val READ_ONLY_MESSAGE: String = "数据来自更新版本,当前为只读模式,修改不会保存"
    }
}
