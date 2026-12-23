package io.github.julardepick.scheduler.data.import

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * 导入编排。识别交给注册表,读取交给命中的组件,产物统一为同一份草稿,再经同一套预览与应用;
 * 应用前保存快照供一次撤销,任何后续写操作使快照失效。
 */
class ImportService(
    private val repository: SchedulerRepository,
    private val codecs: CodecRegistry,
) {

    private var snapshot: AppData? = null

    private var snapshotChange: Long = -1L

    /* 识别来源并解析为草稿,不写入任何数据 */
    suspend fun inspect(bytes: ByteArray, fileName: String?): ImportDraft {
        fileFailure(bytes)?.let { return unknownDraft(listOf(it)) }
        val codec = codecs.detect(bytes, fileName)
            ?: return unknownDraft(listOf(failure(ScheduleCodec.FILE_CODE, "无法识别文件来源")))
        val read = codec.read(bytes, fileName)
        return ImportDraft(
            sourceId = read.sourceId,
            sourceLabel = read.sourceLabel,
            draftData = read.draft,
            diagnostics = read.diagnostics,
            carriesSettings = codec.carriesSettings,
        )
    }

    /* 按策略计算草稿在本机数据上的结果与计数,不写入任何数据 */
    fun preview(draft: ImportDraft, strategy: ImportStrategy): ImportPreview {
        val plan = plan(draft, strategy)
        return ImportPreview(
            draft = draft,
            strategy = strategy,
            counts = plan.counts,
            diagnostics = draft.diagnostics + plan.diagnostics,
            applicable = draft.usable && plan.data != null,
        )
    }

    /* 以一次整表替换应用预览结果,成功后提供一次撤销 */
    suspend fun apply(preview: ImportPreview): ImportResult {
        if (!preview.applicable) {
            return ImportResult(false, preview.counts, "存在阻断问题,未写入任何数据")
        }
        val plan = plan(preview.draft, preview.strategy)
        val target = plan.data ?: return ImportResult(false, plan.counts, "存在阻断问题,未写入任何数据")
        val previous = repository.snapshot()
        if (target == previous) {
            return ImportResult(true, plan.counts, "数据与现有内容一致,未产生写入")
        }
        val before = repository.changeCount.value
        repository.replaceAll(target)
        if (!awaitWrite(before)) {
            repository.replaceAll(previous)
            repository.awaitIdle()
            val reason = repository.writeError.value ?: "写入失败"
            return ImportResult(false, plan.counts, reason)
        }
        snapshot = previous
        snapshotChange = repository.changeCount.value
        runCatching { repository.backupNow() }
        return ImportResult(true, plan.counts, messageOf(plan.counts))
    }

    /* 撤销导入,快照只保留一次,撤销本身也是一次整表替换 */
    suspend fun undo(): Boolean {
        if (!hasUndo()) return false
        val target = snapshot ?: return false
        val before = repository.changeCount.value
        repository.replaceAll(target)
        if (!awaitWrite(before)) return false
        snapshot = null
        snapshotChange = -1L
        return true
    }

    fun hasUndo(): Boolean = snapshot != null && repository.changeCount.value == snapshotChange

    private fun plan(draft: ImportDraft, strategy: ImportStrategy): ImportPlan {
        val incoming = draft.draftData ?: return ImportPlan(null, ImportCounts(), draft.blocking)
        val current = repository.snapshot()
        return when (strategy) {
            ImportStrategy.MERGE -> merge(current, incoming)
            ImportStrategy.OVERWRITE -> overwrite(current, incoming)
            ImportStrategy.REPLACE -> replace(current, incoming, draft.carriesSettings)
        }
    }

    /* 合并: 冲突标识重新生成并重写内部引用,现有数据全部保留 */
    private fun merge(current: AppData, incoming: AppData): ImportPlan {
        val timetableIds = current.timetables.map { it.id }.toSet()
        val courseIds = current.courses.map { it.id }.toSet()
        val sessionIds = current.sessions.map { it.id }.toSet()
        val eventIds = current.events.map { it.id }.toSet()
        val timetableMap = incoming.timetables.associate { table ->
            table.id to (if (table.id in timetableIds) repository.newId(TIMETABLE_PREFIX) else table.id)
        }
        val courseMap = incoming.courses.associate { course ->
            course.id to (if (course.id in courseIds) repository.newId(COURSE_PREFIX) else course.id)
        }
        val sessionMap = incoming.sessions.associate { session ->
            session.id to (if (session.id in sessionIds) repository.newId(SESSION_PREFIX) else session.id)
        }
        val eventMap = incoming.events.associate { event ->
            event.id to (if (event.id in eventIds) repository.newId(EVENT_PREFIX) else event.id)
        }
        var skippedCourses = 0
        var skippedSessions = 0
        val timetables = incoming.timetables.map { table ->
            table.copy(id = timetableMap.getValue(table.id))
        }
        val courses = incoming.courses.mapNotNull { course ->
            val timetableId = timetableMap[course.timetableId]
            if (timetableId == null || course.name.isBlank()) {
                skippedCourses++
                null
            } else {
                course.copy(id = courseMap.getValue(course.id), timetableId = timetableId)
            }
        }
        val courseIdSet = courses.map { it.id }.toSet()
        val sessions = incoming.sessions.mapNotNull { session ->
            val courseId = courseMap[session.courseId]
            if (courseId == null || courseId !in courseIdSet) {
                skippedSessions++
                null
            } else {
                session.copy(id = sessionMap.getValue(session.id), courseId = courseId)
            }
        }
        val events = incoming.events.map { event ->
            val rewritten = event.courseId?.let { courseMap[it] }
            event.copy(id = eventMap.getValue(event.id), courseId = rewritten?.takeIf { it in courseIdSet })
        }
        val data = current.copy(
            timetables = current.timetables + timetables,
            courses = current.courses + courses,
            sessions = current.sessions + sessions,
            events = current.events + events,
        )
        return ImportPlan(
            data = data,
            counts = ImportCounts(
                added = ImportTally(timetables.size, courses.size, sessions.size, events.size),
                skipped = ImportTally(0, skippedCourses, skippedSessions, 0),
            ),
            diagnostics = emptyList(),
        )
    }

    /* 覆盖: 同标识替换,其余新增;被替换课程的旧课次一并移除 */
    private fun overwrite(current: AppData, incoming: AppData): ImportPlan {
        val timetableIds = current.timetables.map { it.id }.toSet()
        val courseIds = current.courses.map { it.id }.toSet()
        val sessionIds = current.sessions.map { it.id }.toSet()
        val eventIds = current.events.map { it.id }.toSet()
        val coursesIncoming = incoming.courses.filter { it.name.isNotBlank() }
        val validCourseIds = coursesIncoming.map { it.id }.toSet()
        val overwrittenCourseIds = coursesIncoming.map { it.id }.filter { it in courseIds }.toSet()
        val newTimetables = incoming.timetables.filter { it.id !in timetableIds }
        val timetables = current.timetables.map { existing ->
            incoming.timetables.firstOrNull { it.id == existing.id } ?: existing
        } + newTimetables
        val courses = current.courses.map { existing ->
            coursesIncoming.firstOrNull { it.id == existing.id } ?: existing
        } + coursesIncoming.filter { it.id !in courseIds }
        val incomingSessionIds = incoming.sessions.map { it.id }.toSet()
        val sessionsIncoming = incoming.sessions.filter { it.courseId in validCourseIds }
        val staleSessions = current.sessions.filter { it.courseId in overwrittenCourseIds && it.id !in incomingSessionIds }
        val sessions = current.sessions.filterNot { it.courseId in overwrittenCourseIds || it.id in incomingSessionIds } +
            sessionsIncoming
        val validEventCourseIds = validCourseIds + courseIds
        val events = current.events.map { existing ->
            val replacement = incoming.events.firstOrNull { it.id == existing.id }
            if (replacement != null) {
                replacement.copy(courseId = replacement.courseId?.takeIf { it in validEventCourseIds })
            } else {
                existing.copy(courseId = existing.courseId?.takeIf { it in validEventCourseIds })
            }
        } + incoming.events.filter { it.id !in eventIds }.map { event ->
            event.copy(courseId = event.courseId?.takeIf { it in validEventCourseIds })
        }
        val activeId = if (timetables.any { it.id == current.activeTimetableId }) {
            current.activeTimetableId
        } else {
            timetables.firstOrNull()?.id.orEmpty()
        }
        val data = current.copy(
            activeTimetableId = activeId,
            timetables = timetables,
            courses = courses,
            sessions = sessions,
            events = events,
        )
        val overwrittenSessions = sessionsIncoming.count { it.id in sessionIds || it.courseId in overwrittenCourseIds }
        val addedSessions = sessionsIncoming.size - overwrittenSessions
        return ImportPlan(
            data = data,
            counts = ImportCounts(
                added = ImportTally(
                    timetables = newTimetables.size,
                    courses = coursesIncoming.count { it.id !in courseIds },
                    sessions = addedSessions,
                    events = incoming.events.count { it.id !in eventIds && (it.courseId == null || it.courseId in validCourseIds || it.courseId in courseIds) },
                ),
                overwritten = ImportTally(
                    timetables = incoming.timetables.size - newTimetables.size,
                    courses = overwrittenCourseIds.size,
                    sessions = overwrittenSessions,
                    events = incoming.events.count { it.id in eventIds },
                ),
                skipped = ImportTally(0, incoming.courses.size - coursesIncoming.size, 0, 0),
                removed = ImportTally(0, 0, staleSessions.size, 0),
            ),
            diagnostics = emptyList(),
        )
    }

    /* 替换: 现有课表、课程、课次与日程整体清空后写入导入内容;界面偏好按格式是否携带决定 */
    private fun replace(current: AppData, incoming: AppData, carriesSettings: Boolean): ImportPlan {
        val settings = if (carriesSettings) incoming.settings else current.settings
        val activeId = incoming.activeTimetableId.ifEmpty { incoming.timetables.firstOrNull()?.id.orEmpty() }
        val data = incoming.copy(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = activeId,
            settings = settings,
        )
        val removed = ImportTally(
            timetables = current.timetables.size,
            courses = current.courses.size,
            sessions = current.sessions.size,
            events = current.events.size,
        )
        return ImportPlan(
            data = data,
            counts = ImportCounts(added = tallyOf(incoming), removed = removed),
            diagnostics = listOf(
                Diagnostic(
                    DiagnosticLevel.INFO,
                    CODE_REPLACE,
                    "替换将删除现有 " + removed.total + " 条数据",
                ),
            ),
        )
    }

    private fun tallyOf(data: AppData): ImportTally = ImportTally(
        timetables = data.timetables.size,
        courses = data.courses.size,
        sessions = data.sessions.size,
        events = data.events.size,
    )

    /* 等待本次写入落盘,超时或计数未变即视为失败 */
    private suspend fun awaitWrite(previous: Long): Boolean {
        if (repository.changeCount.value > previous) return true
        val reached = withTimeoutOrNull(WRITE_TIMEOUT_MILLIS) {
            repository.changeCount.first { it > previous }
        }
        repository.awaitIdle()
        return reached != null || repository.changeCount.value > previous
    }

    private fun unknownDraft(diagnostics: List<Diagnostic>): ImportDraft = ImportDraft(
        sourceId = UNKNOWN_SOURCE_ID,
        sourceLabel = UNKNOWN_SOURCE_LABEL,
        draftData = null,
        diagnostics = diagnostics,
    )

    /* 文件级前置校验,与具体格式无关 */
    private fun fileFailure(bytes: ByteArray): Diagnostic? = when {
        bytes.isEmpty() -> failure(ScheduleCodec.FILE_CODE, "文件为空")
        bytes.size > CodecText.MAX_BYTES ->
            failure(ScheduleCodec.FILE_CODE, "文件超过 " + CodecText.MAX_BYTES + " 字节上限")
        else -> null
    }

    private fun messageOf(counts: ImportCounts): String {
        val parts = mutableListOf<String>()
        if (counts.added.total > 0) parts += "新增 " + counts.added.total + " 条"
        if (counts.overwritten.total > 0) parts += "覆盖 " + counts.overwritten.total + " 条"
        if (counts.removed.total > 0) parts += "删除 " + counts.removed.total + " 条"
        if (counts.skipped.total > 0) parts += "跳过 " + counts.skipped.total + " 条"
        if (parts.isEmpty()) return "没有需要写入的数据"
        return "已导入: " + parts.joinToString(",")
    }

    private fun failure(code: String, message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, null)

    private class ImportPlan(
        val data: AppData?,
        val counts: ImportCounts,
        val diagnostics: List<Diagnostic>,
    )

    companion object {
        const val CODE_REPLACE: String = "import.replace"

        const val UNKNOWN_SOURCE_ID: String = ""

        const val UNKNOWN_SOURCE_LABEL: String = "无法识别的来源"

        const val TIMETABLE_PREFIX: String = "tt"

        const val COURSE_PREFIX: String = "c"

        const val SESSION_PREFIX: String = "sn"

        const val EVENT_PREFIX: String = "e"

        private const val WRITE_TIMEOUT_MILLIS: Long = 5000L
    }
}
