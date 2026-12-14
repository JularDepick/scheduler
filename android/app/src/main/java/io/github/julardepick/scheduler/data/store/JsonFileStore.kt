package io.github.julardepick.scheduler.data.store

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.defaultSections
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

/*
 * 加载结论。仓库与界面据此区分四种情形: 正常、损坏已回退备份、版本过高拒绝与数据缺失;
 * 后两者分别对应拒收与空数据启动。
 */
sealed interface LoadResult {
    /* 当前版本直接读取,诊断来自字段级归一 */
    data class Loaded(
        val data: AppData,
        val diagnostics: List<Diagnostic> = emptyList(),
    ) : LoadResult

    /* 主文件损坏,已回退到备份;主文件不被自动覆盖,留给用户手工修复 */
    data class Recovered(
        val data: AppData,
        val backupFile: File,
        val corruptFile: File?,
        val diagnostics: List<Diagnostic>,
    ) : LoadResult

    /* 版本高于本应用支持的版本,拒绝读取并保留原文件 */
    data class UnsupportedVersion(val version: Int) : LoadResult

    /* 无文件或全部不可读,由仓库以空数据启动 */
    data class Missing(
        val corruptFile: File?,
        val diagnostics: List<Diagnostic> = emptyList(),
    ) : LoadResult
}

/* 写入结论,失败时主文件保持原样 */
sealed interface SaveResult {
    data object Written : SaveResult

    data class Failed(val code: String, val message: String) : SaveResult
}

/*
 * 内容区编解码。主文件与导出文件共用同一份内容区结构,di 可换成便携格式的实现,
 * 使备份即导出、导出即备份只维护一条通路;本包不直接依赖 data.portable。
 */
interface ContentCodec {
    fun encode(data: AppData): String

    /* 解码失败时数据为空,诊断说明原因,由存储层按损坏处理 */
    fun decode(text: String): ContentDecode
}

/* 内容区解码结果 */
data class ContentDecode(
    val data: AppData?,
    val diagnostics: List<Diagnostic> = emptyList(),
)

/* 默认内容区编解码,直接以 AppData 的 JSON 往返 */
class AppDataJsonCodec : ContentCodec {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    override fun encode(data: AppData): String = json.encodeToString(AppData.serializer(), data)

    override fun decode(text: String): ContentDecode {
        val data = runCatching { json.decodeFromString(AppData.serializer(), text) }.getOrNull()
        return ContentDecode(data)
    }
}

/* 存储诊断码,与导入的诊断码分开 */
object StoreCodes {
    const val CORRUPT: String = "store.corrupt"
    const val RECOVERED: String = "store.recovered"
    const val NO_BACKUP: String = "store.backup.missing"
    const val WRITE: String = "store.write"
    const val WEEKS_EMPTY: String = "store.weeks.empty"
    const val WEEKS: String = "store.weeks.truncated"
    const val TOTAL_WEEKS: String = "store.totalWeeks"
    const val SECTIONS: String = "store.sections"
    const val COLOR_KEY: String = "store.colorKey"
    const val REFERENCE: String = "store.reference"
    const val ACTIVE_TIMETABLE: String = "store.activeTimetable"
    const val SETTINGS: String = "store.settings"
}

/*
 * 主文件读写。写入先落同目录临时文件并同步,再重命名覆盖,不先删除主文件;
 * 读取按主文件、最近备份、次近备份的顺序回退,主文件损坏时先另存到损坏目录。
 */
class JsonFileStore(
    private val layout: StorageLayout,
    private val codec: ContentCodec = AppDataJsonCodec(),
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /* 供仓库与界面定位主文件、备份与损坏文件 */
    val storage: StorageLayout
        get() = layout

    /* 只用于版本号等结构探测,内容区编解码交给 codec */
    private val json = Json { ignoreUnknownKeys = true }

    /* 单互斥保证同一时刻只有一个写操作 */
    private val gate = Mutex()

    /* 只保留最新待写状态,密集编辑时丢弃中间状态而不堆积写队列 */
    private val pending = AtomicReference<AppData?>(null)

    private val backups = BackupRotator(layout.backupDir) { layout.timestamp(clock()) }

    /* 最近一次日常备份的日期,用于判定当日首次写入 */
    private var backupDay: Long? = null

    /* 主文件已判定损坏: 回退后的首次写入不得再把它备份进备份目录,否则会挤掉可用备份 */
    private var mainFileSuspect: Boolean = false

    suspend fun load(): LoadResult = gate.withLock { loadLocked() }

    /* 同步读取,只供构造期等无法挂起的场景使用,界面不得调用 */
    fun loadBlocking(): LoadResult = runBlocking { load() }

    /* 串行写入;同一时刻排队的状态只落最新一份,失败时不改变主文件 */
    suspend fun save(data: AppData): SaveResult {
        pending.set(data)
        return gate.withLock {
            var result: SaveResult = SaveResult.Written
            while (true) {
                val next = pending.getAndSet(null) ?: break
                result = writeLocked(next, backupBefore = true)
                if (result != SaveResult.Written) break
            }
            result
        }
    }

    /* 等待写入空闲,供单元测试断言文件内容,界面不得调用 */
    suspend fun awaitIdle() {
        gate.withLock { }
    }

    /* 按需备份当前主文件,供导入替换等需要显式留档的场景使用 */
    suspend fun backupNow(version: Int = AppData.CURRENT_SCHEMA_VERSION): File? = gate.withLock {
        backups.backup(layout.mainFile, version)
    }

    /*
     * 版本过高被拒收时把主文件另存到损坏目录,成功后才允许以空数据开始;
     * 另存为复制后删除,主路径因此不再残留无法读取的文件。
     */
    suspend fun archiveRejected(version: Int): File? = gate.withLock {
        val main = layout.mainFile
        if (!main.isFile) return@withLock null
        if (!layout.ensureDirectories()) return@withLock null
        runCatching {
            var target = layout.rejectedFile(version, layout.timestamp(clock()))
            var attempt = 1
            while (target.exists()) {
                val stamp = layout.timestamp(clock())
                target = File(layout.corruptDir, "${StorageLayout.MAIN_BASE}.v$version-$stamp-$attempt.json")
                attempt++
            }
            main.copyTo(target, overwrite = false)
            main.delete()
            target
        }.getOrNull()
    }

    private fun loadLocked(): LoadResult {
        val main = layout.mainFile
        if (!main.isFile) return LoadResult.Missing(null)
        val text = runCatching { main.readText() }.getOrNull()
        if (text == null) {
            val corrupt = archiveCorrupt()
            return recover(corrupt, mutableListOf(error(StoreCodes.CORRUPT, "主文件无法读取")))
        }
        return classify(text)
    }

    private fun classify(text: String): LoadResult {
        val root = (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject)
            ?: return corruptFallback("主文件不是合法的 JSON 对象")
        val version = (root["schemaVersion"] as? JsonPrimitive)?.content?.toIntOrNull()
        if (version != null) {
            if (version > AppData.CURRENT_SCHEMA_VERSION) return LoadResult.UnsupportedVersion(version)
            if (version < 1) return corruptFallback("内容区版本号非法")
            val decoded = codec.decode(text)
            val data = decoded.data ?: return corruptFallback("内容区结构校验失败")
            val (sanitized, diagnostics) = sanitize(data)
            return LoadResult.Loaded(sanitized, decoded.diagnostics + diagnostics)
        }
        return corruptFallback("无法识别的内容区结构")
    }

    private fun corruptFallback(message: String): LoadResult {
        val corrupt = archiveCorrupt()
        return recover(
            corrupt,
            mutableListOf(error(StoreCodes.CORRUPT, message, layout.mainFile.name)),
        )
    }

    /* 主文件另存到损坏目录,避免回退后被下一次写入覆盖 */
    private fun archiveCorrupt(): File? {
        val main = layout.mainFile
        if (!main.isFile) return null
        if (!layout.ensureDirectories()) return null
        return runCatching {
            var target = layout.corruptFile(layout.timestamp(clock()))
            var attempt = 1
            while (target.exists()) {
                val stamp = layout.timestamp(clock())
                target = File(layout.corruptDir, "${StorageLayout.MAIN_BASE}.$stamp-$attempt.json")
                attempt++
            }
            main.copyTo(target, overwrite = false)
            target
        }.getOrNull()
    }

    /* 回退只读备份,不在失败路径上写主文件 */
    private fun recover(corruptFile: File?, diagnostics: MutableList<Diagnostic>): LoadResult {
        mainFileSuspect = true
        backups.newest(MAX_RECOVERY_CANDIDATES).forEach { file ->
            val text = runCatching { file.readText() }.getOrNull() ?: return@forEach
            val root = (runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject)
                ?: return@forEach
            val version = (root["schemaVersion"] as? JsonPrimitive)?.content?.toIntOrNull()
                ?: return@forEach
            if (version != AppData.CURRENT_SCHEMA_VERSION) return@forEach
            val decoded = codec.decode(text)
            val data = decoded.data ?: return@forEach
            val (sanitized, notes) = sanitize(data)
            val all = diagnostics +
                warning(StoreCodes.RECOVERED, "已从备份恢复: ${file.name}", file.name) +
                decoded.diagnostics + notes
            return LoadResult.Recovered(sanitized, file, corruptFile, all)
        }
        val all = diagnostics + error(StoreCodes.NO_BACKUP, "主文件与备份均不可读,以空数据启动")
        return LoadResult.Missing(corruptFile, all)
    }

    /* 字段级归一: 只修复越界与未知取值,合法数据原样返回 */
    private fun sanitize(data: AppData): Pair<AppData, List<Diagnostic>> {
        val diagnostics = mutableListOf<Diagnostic>()
        val timetables = data.timetables.map { timetable ->
            var result = timetable
            val weeks = timetable.totalWeeks
                .coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
            if (weeks != timetable.totalWeeks) {
                diagnostics += warning(
                    StoreCodes.TOTAL_WEEKS,
                    "课表总周数越界,已截断为 $weeks 周",
                    timetable.id,
                )
                result = result.copy(totalWeeks = weeks)
            }
            val sections = sectionsOf(timetable.sections, diagnostics, timetable.id)
            if (sections != timetable.sections) result = result.copy(sections = sections)
            result
        }
        val timetableIds = timetables.map { it.id }.toSet()
        val weeksByTimetable = timetables.associate { it.id to it.totalWeeks }
        val fallbackTimetableId = timetables.firstOrNull()?.id
        val courses = data.courses.map { course ->
            var result = course
            val colorKey = CourseColorKey.normalize(course.colorKey)
            if (colorKey != course.colorKey) {
                diagnostics += info(
                    StoreCodes.COLOR_KEY,
                    "未知配色键已归一到 $colorKey",
                    course.id,
                )
                result = result.copy(colorKey = colorKey)
            }
            if (course.timetableId !in timetableIds && fallbackTimetableId != null) {
                diagnostics += warning(
                    StoreCodes.REFERENCE,
                    "课程所属课表不存在,已挂到 $fallbackTimetableId",
                    course.id,
                )
                result = result.copy(timetableId = fallbackTimetableId)
            }
            result
        }
        val courseIds = courses.map { it.id }.toSet()
        val timetableOfCourse = courses.associate { it.id to it.timetableId }
        val sessions = data.sessions.map { session ->
            var result = session
            if (result.weeks.isEmpty()) {
                diagnostics += error(
                    StoreCodes.WEEKS_EMPTY,
                    "课次周次为空集,已回退为第 1 周",
                    session.id,
                )
                result = result.copy(weeks = WeekSet(1, 1, WeekParity.ALL))
            }
            val ownerId = timetableOfCourse[result.courseId]
            val limit = ownerId?.let { weeksByTimetable[it] } ?: Timetable.DEFAULT_TOTAL_WEEKS
            val normalized = result.weeks.normalize(limit)
            if (normalized != result.weeks) {
                diagnostics += warning(
                    StoreCodes.WEEKS,
                    "课次周次越界,已截断为 ${normalized.describe()}",
                    session.id,
                )
                result = result.copy(weeks = normalized)
            }
            result
        }
        val events = data.events.map { event ->
            val courseId = event.courseId
            if (courseId != null && courseId !in courseIds) {
                diagnostics += warning(
                    StoreCodes.REFERENCE,
                    "日程引用的课程不存在,已置空",
                    event.id,
                )
                event.copy(courseId = null)
            } else {
                event
            }
        }
        val activeId = if (data.activeTimetableId in timetableIds) {
            data.activeTimetableId
        } else {
            fallbackTimetableId.orEmpty()
        }
        if (activeId != data.activeTimetableId) {
            diagnostics += info(StoreCodes.ACTIVE_TIMETABLE, "当前课表标识无效,已回退为首个课表")
        }
        val settings = data.settings.normalized()
        if (settings != data.settings) {
            diagnostics += info(
                StoreCodes.SETTINGS,
                "提醒提前分钟无效,已归一到 " + settings.reminderLeadMinutes,
            )
        }
        val sanitized = data.copy(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = activeId,
            timetables = timetables,
            courses = courses,
            sessions = sessions,
            events = events,
            settings = settings,
        )
        return sanitized to diagnostics
    }

    private fun sectionsOf(
        sections: List<SectionSlot>,
        diagnostics: MutableList<Diagnostic>,
        timetableId: String,
    ): List<SectionSlot> {
        if (sections.isEmpty()) {
            diagnostics += info(StoreCodes.SECTIONS, "节次表为空,已回落为默认节次", timetableId)
            return defaultSections()
        }
        val normalized = sections.mapIndexed { index, slot ->
            val start = slot.startMinute.coerceIn(0, 1439)
            SectionSlot(index + 1, start, slot.endMinute.coerceIn(start + 1, 1440))
        }
        if (normalized != sections) {
            diagnostics += warning(
                StoreCodes.SECTIONS,
                "节次表越界或序号不连续,已按位置重建",
                timetableId,
            )
        }
        return normalized
    }

    /* 调用方必须已持有 gate,本函数不再加锁 */
    private fun writeLocked(data: AppData, backupBefore: Boolean): SaveResult {
        val text = runCatching { codec.encode(data) }
            .getOrElse { return SaveResult.Failed(StoreCodes.WRITE, it.message ?: "序列化失败") }
        if (!layout.ensureDirectories()) {
            return SaveResult.Failed(StoreCodes.WRITE, "数据目录不可用")
        }
        /* 主文件可疑时跳过备份,先让好数据覆盖它,下一次写入再恢复日常备份节奏 */
        if (backupBefore && !mainFileSuspect && layout.mainFile.isFile && backupDue()) {
            val backup = backups.backup(layout.mainFile, data.schemaVersion)
            if (backup != null) backupDay = today()
        }
        val temp = layout.tempFile
        try {
            FileOutputStream(temp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
        } catch (e: IOException) {
            if (temp.isFile) temp.delete()
            return SaveResult.Failed(StoreCodes.WRITE, e.message ?: "临时文件写入失败")
        }
        if (replaceFile(temp, layout.mainFile)) {
            mainFileSuspect = false
            return SaveResult.Written
        }
        return SaveResult.Failed(StoreCodes.WRITE, "重命名覆盖失败,主文件保持原样")
    }

    /* 重命名直接覆盖目标;改名不可用时退化为复制覆盖,复制失败则恢复原文件 */
    private fun replaceFile(temp: File, target: File): Boolean = try {
        Files.move(
            temp.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
        true
    } catch (e: AtomicMoveNotSupportedException) {
        moveOrCopy(temp, target)
    } catch (e: IOException) {
        moveOrCopy(temp, target)
    }

    private fun moveOrCopy(temp: File, target: File): Boolean = try {
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (e: IOException) {
        copyOver(temp, target)
    }

    private fun copyOver(temp: File, target: File): Boolean {
        val rollback = File(target.parentFile, target.name + ROLLBACK_SUFFIX)
        val hadTarget = target.isFile
        return try {
            if (hadTarget) target.copyTo(rollback, overwrite = true)
            temp.copyTo(target, overwrite = true)
            if (temp.isFile) temp.delete()
            true
        } catch (e: IOException) {
            if (hadTarget && rollback.isFile) runCatching { rollback.copyTo(target, overwrite = true) }
            false
        } finally {
            if (rollback.isFile) rollback.delete()
        }
    }

    private fun backupDue(): Boolean = backupDay != today()

    private fun today(): Long =
        Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private fun error(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun info(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    private companion object {
        /* 读取回退的候选备份份数 */
        const val MAX_RECOVERY_CANDIDATES: Int = BackupRotator.DEFAULT_KEEP
        const val ROLLBACK_SUFFIX: String = ".rollback"
    }
}
