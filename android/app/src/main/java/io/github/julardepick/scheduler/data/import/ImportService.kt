package io.github.julardepick.scheduler.data.import

import io.github.julardepick.scheduler.data.import.ics.IcsMapper
import io.github.julardepick.scheduler.data.import.ics.IcsParser
import io.github.julardepick.scheduler.data.import.wakeup.WakeupMapper
import io.github.julardepick.scheduler.data.import.wakeup.WakeupParser
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.portable.PortableCodec
import io.github.julardepick.scheduler.data.portable.PortableMapper
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.charset.StandardCharsets
import java.time.LocalDate

/*
 * 导入编排。来源识别后走各自解析通路,统一产出同一份草稿,再经同一套预览与应用;
 * 应用前保存快照供一次撤销,任何后续写操作使快照失效。
 */
class ImportService(private val repository: SchedulerRepository) {

    private var snapshot: AppData? = null

    private var snapshotChange: Long = -1L

    /* 识别来源并解析为草稿,不写入任何数据 */
    suspend fun inspect(bytes: ByteArray, fileName: String?): ImportDraft {
        val decoded = decodeText(bytes)
        val text = decoded.text
        if (text == null) return draftOf(ImportSource.UNKNOWN, null, decoded.diagnostics)
        val base = decoded.diagnostics
        return when (identify(text, fileName)) {
            ImportSource.PORTABLE -> inspectPortable(text, base)
            ImportSource.WAKEUP_BACKUP -> inspectWakeup(text, base)
            ImportSource.WAKEUP_ICS -> inspectIcs(text, base)
            ImportSource.UNKNOWN -> draftOf(
                ImportSource.UNKNOWN,
                null,
                base + failure(CODE_FILE, "无法识别文件来源"),
            )
        }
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

    private fun inspectPortable(text: String, base: List<Diagnostic>): ImportDraft {
        val result = PortableCodec.decodeDocument(text)
        val data = if (result.usable) result.content?.let(PortableMapper::toAppData) else null
        return draftOf(ImportSource.PORTABLE, data, base + result.diagnostics)
    }

    private fun inspectWakeup(text: String, base: List<Diagnostic>): ImportDraft {
        val document = WakeupParser.parse(text)
        val diagnostics = base.toMutableList()
        val data = if (document.usable) {
            WakeupMapper.toDraft(document, LocalDate.now(), diagnostics)
        } else {
            diagnostics += document.diagnostics
            null
        }
        return draftOf(ImportSource.WAKEUP_BACKUP, data, diagnostics)
    }

    private fun inspectIcs(text: String, base: List<Diagnostic>): ImportDraft {
        val document = IcsParser.parse(text)
        val diagnostics = base.toMutableList()
        val data = if (document.usable) {
            IcsMapper.toDraft(document, diagnostics)
        } else {
            diagnostics += document.diagnostics
            null
        }
        return draftOf(ImportSource.WAKEUP_ICS, data, diagnostics)
    }

    private fun identify(text: String, fileName: String?): ImportSource {
        if (PortableCodec.looksLikeDocument(text)) return ImportSource.PORTABLE
        val name = fileName?.lowercase().orEmpty()
        if (name.endsWith(WAKEUP_EXTENSION) || WakeupParser.looksLike(text)) return ImportSource.WAKEUP_BACKUP
        if (IcsParser.looksLike(text)) return ImportSource.WAKEUP_ICS
        return ImportSource.UNKNOWN
    }

    private fun plan(draft: ImportDraft, strategy: ImportStrategy): ImportPlan {
        val incoming = draft.draftData ?: return ImportPlan(null, ImportCounts(), draft.blocking)
        val current = repository.snapshot()
        return when (strategy) {
            ImportStrategy.MERGE -> merge(current, incoming)
            ImportStrategy.OVERWRITE -> overwrite(current, incoming)
            ImportStrategy.REPLACE -> replace(current, incoming, draft.source)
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
            event.copy(id = eventMap.getValue(event.id), courseId = event.courseId?.let { courseMap[it] })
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
        val overwrittenCourseIds = coursesIncoming.map { it.id }.filter { it in courseIds }.toSet()
        val newTimetables = incoming.timetables.filter { it.id !in timetableIds }
        val timetables = current.timetables.map { existing ->
            incoming.timetables.firstOrNull { it.id == existing.id } ?: existing
        } + newTimetables
        val courses = current.courses.map { existing ->
            coursesIncoming.firstOrNull { it.id == existing.id } ?: existing
        } + coursesIncoming.filter { it.id !in courseIds }
        val incomingSessionIds = incoming.sessions.map { it.id }.toSet()
        val staleSessions = current.sessions.filter { it.courseId in overwrittenCourseIds && it.id !in incomingSessionIds }
        val sessions = current.sessions.filterNot { it.courseId in overwrittenCourseIds || it.id in incomingSessionIds } +
            incoming.sessions
        val events = current.events.map { existing ->
            incoming.events.firstOrNull { it.id == existing.id } ?: existing
        } + incoming.events.filter { it.id !in eventIds }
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
        val overwrittenSessions = incoming.sessions.count { it.id in sessionIds || it.courseId in overwrittenCourseIds }
        val addedSessions = incoming.sessions.size - overwrittenSessions
        return ImportPlan(
            data = data,
            counts = ImportCounts(
                added = ImportTally(
                    timetables = newTimetables.size,
                    courses = coursesIncoming.count { it.id !in courseIds },
                    sessions = addedSessions,
                    events = incoming.events.count { it.id !in eventIds },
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

    /* 替换: 现有课表、课程、课次与日程整体清空后写入导入内容 */
    private fun replace(current: AppData, incoming: AppData, source: ImportSource): ImportPlan {
        val settings = if (source == ImportSource.PORTABLE) incoming.settings else current.settings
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

    private fun draftOf(
        source: ImportSource,
        data: AppData?,
        diagnostics: List<Diagnostic>,
    ): ImportDraft = ImportDraft(
        source = source,
        sourceLabel = labelOf(source),
        draftData = data,
        diagnostics = diagnostics,
        blocking = diagnostics.filter { it.isBlocking },
    )

    private fun labelOf(source: ImportSource): String = when (source) {
        ImportSource.PORTABLE -> "Scheduler 私有格式"
        ImportSource.WAKEUP_BACKUP -> "WakeUp 备份文件"
        ImportSource.WAKEUP_ICS -> "WakeUp 日历文件"
        ImportSource.UNKNOWN -> "无法识别的来源"
    }

    private fun decodeText(bytes: ByteArray): TextResult {
        if (bytes.isEmpty()) return TextResult(null, listOf(failure(CODE_FILE, "文件为空")))
        if (bytes.size > MAX_BYTES) {
            return TextResult(null, listOf(failure(CODE_FILE, "文件超过 " + MAX_BYTES + " 字节上限")))
        }
        val text = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")
        if (text.isBlank()) return TextResult(null, listOf(failure(CODE_FILE, "文件为空")))
        return TextResult(text, emptyList())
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

    private data class TextResult(val text: String?, val diagnostics: List<Diagnostic>)

    private class ImportPlan(
        val data: AppData?,
        val counts: ImportCounts,
        val diagnostics: List<Diagnostic>,
    )

    companion object {
        const val MAX_BYTES: Int = 4 * 1024 * 1024

        const val WAKEUP_EXTENSION: String = ".wakeup_schedule"

        const val CODE_FILE: String = "import.file"

        const val CODE_REPLACE: String = "import.replace"

        const val TIMETABLE_PREFIX: String = "tt"

        const val COURSE_PREFIX: String = "c"

        const val SESSION_PREFIX: String = "sn"

        const val EVENT_PREFIX: String = "e"

        private const val WRITE_TIMEOUT_MILLIS: Long = 5000L
    }
}
