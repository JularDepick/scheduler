package io.github.julardepick.scheduler.data.share

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.defaultSections
import io.github.julardepick.scheduler.data.transcode.ScheduleSelection
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/* 文本口令解码结论: 草稿与诊断,草稿为空表示口令不可用 */
data class PassphraseResult(
    val data: AppData?,
    val diagnostics: List<Diagnostic>,
)

/*
 * 课表文本口令: 课表、课程与课次的压缩编码,带版本前缀与校验和。
 * 不依赖网络与文件系统,编码与解码只在此处维护。
 */
object SchedulePassphrase {

    const val PREFIX: String = "SCHEDULER1:"

    const val FORMAT_VERSION: Int = 1

    const val MAX_TOKEN_LENGTH: Int = 64 * 1024

    const val MAX_PAYLOAD_BYTES: Int = 1024 * 1024

    const val CODE_INVALID: String = "passphrase.invalid"

    const val CODE_FORMAT: String = "passphrase.format"

    const val CODE_CHECKSUM: String = "passphrase.checksum"

    const val CODE_VERSION: String = "passphrase.version"

    const val CODE_REFERENCE: String = "passphrase.reference"

    @Serializable
    private data class Payload(
        val formatVersion: Int = FORMAT_VERSION,
        val timetables: List<Timetable> = emptyList(),
        val courses: List<Course> = emptyList(),
        val sessions: List<Session> = emptyList(),
    )

    private val JSON = Json {
        encodeDefaults = false
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val TOKEN_PATTERN: Regex = Regex("(?i)SCHEDULER1:[0-9a-f]{8}:[A-Za-z0-9_-]+")

    /* 去除复制粘贴引入的空白与零宽字符 */
    fun compact(text: String): String = text.filterNot { char ->
        char.isWhitespace() || char == '\u200B' || char == '\uFEFF'
    }

    /* 从任意文本中提取首个口令,未找到返回空 */
    fun extractToken(text: String): String? {
        val compact = compact(text)
        if (compact.isEmpty()) return null
        val match = TOKEN_PATTERN.find(compact)?.value ?: return null
        return match
    }

    /* 判断文本是否包含本格式口令 */
    fun containsToken(text: String): Boolean = extractToken(text) != null

    /* 生成当前选中范围的口令,标识为空时编码全部课表 */
    fun encode(data: AppData, timetableId: String?): String {
        val selected = ScheduleSelection.select(data, timetableId)
        val payload = Payload(
            formatVersion = FORMAT_VERSION,
            timetables = selected.timetables,
            courses = selected.courses,
            sessions = selected.sessions,
        )
        val json = JSON.encodeToString(Payload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val compressed = deflate(json)
        val body = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return PREFIX + hexOf(checksum(json)) + ":" + body
    }

    /* 解码文本中的首个口令,校验失败或格式不符时返回错误诊断 */
    fun decode(text: String): PassphraseResult {
        val token = extractToken(text)
            ?: return failure(CODE_INVALID, "未找到有效的课表口令")
        if (token.length > MAX_TOKEN_LENGTH) {
            return failure(CODE_INVALID, "口令超过 " + MAX_TOKEN_LENGTH + " 字符上限")
        }
        val parts = token.split(':', limit = 3)
        if (parts.size != 3 || !parts[0].equals("SCHEDULER1", ignoreCase = true)) {
            return failure(CODE_FORMAT, "口令结构不完整")
        }
        val checksumHex = parts[1].lowercase()
        val compressed = runCatching { Base64.getUrlDecoder().decode(parts[2]) }.getOrNull()
            ?: return failure(CODE_FORMAT, "口令编码无法解析")
        val json = runCatching { inflate(compressed) }.getOrNull()
            ?: return failure(CODE_FORMAT, "口令内容无法解压")
        if (hexOf(checksum(json)) != checksumHex) {
            return failure(CODE_CHECKSUM, "口令校验失败,内容可能不完整")
        }
        val payload = runCatching {
            JSON.decodeFromString(Payload.serializer(), String(json, Charsets.UTF_8))
        }.getOrNull() ?: return failure(CODE_FORMAT, "口令内容格式无法解析")
        if (payload.formatVersion != FORMAT_VERSION) {
            return failure(CODE_VERSION, "口令版本不受支持: " + payload.formatVersion)
        }
        return mapPayload(payload)
    }

    /* 归一草稿并剔除断链条目,让预览与写入沿用统一引用规则 */
    private fun mapPayload(payload: Payload): PassphraseResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val tableIds = mutableSetOf<String>()
        val timetables = payload.timetables.mapNotNull { table ->
            if (table.id.isBlank() || !tableIds.add(table.id)) {
                diagnostics += warning(CODE_REFERENCE, "忽略缺少标识或重复的课表")
                return@mapNotNull null
            }
            val weeks = table.totalWeeks.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
            val sections = if (table.sections.isEmpty()) defaultSections() else table.sections
            table.copy(
                name = table.name.trim().ifEmpty { "导入课表" },
                totalWeeks = weeks,
                sections = sections,
            )
        }
        val courseIds = mutableSetOf<String>()
        val courses = payload.courses.mapNotNull { course ->
            if (course.id.isBlank() || !courseIds.add(course.id) || course.timetableId !in tableIds ||
                course.name.isBlank()
            ) {
                diagnostics += warning(CODE_REFERENCE, "忽略无效或重复的课程: " + course.name)
                return@mapNotNull null
            }
            course.copy(
                name = course.name.trim(),
                shortName = course.shortName.trim(),
                teacher = course.teacher.trim(),
                note = course.note.trim(),
                colorKey = CourseColorKey.normalize(course.colorKey),
            )
        }
        val courseById = courses.associateBy { it.id }
        val tableById = timetables.associateBy { it.id }
        val sessionIds = mutableSetOf<String>()
        val sessions = payload.sessions.mapNotNull { session ->
            val course = courseById[session.courseId]
            if (session.id.isBlank() || !sessionIds.add(session.id) || course == null) {
                diagnostics += warning(CODE_REFERENCE, "忽略无效或重复的课次: " + session.id)
                return@mapNotNull null
            }
            val table = tableById[course.timetableId] ?: return@mapNotNull null
            if (session.weekday !in 1..7 || session.startSection < 1 ||
                session.endSection < session.startSection
            ) {
                diagnostics += warning(CODE_REFERENCE, "忽略节次或星期非法的课次: " + session.id)
                return@mapNotNull null
            }
            val weeks = session.weeks.normalize(table.totalWeeks)
            val timeOverride = session.timeOverride?.takeIf { it.isValid }
            session.copy(
                weeks = weeks,
                timeOverride = timeOverride,
                location = session.location.trim(),
                teacher = session.teacher.trim(),
                note = session.note.trim(),
            )
        }
        if (timetables.isEmpty()) {
            diagnostics += error(CODE_INVALID, "口令中没有可导入的课表")
            return PassphraseResult(null, diagnostics)
        }
        val activeId = timetables.first().id
        val data = AppData(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = activeId,
            timetables = timetables,
            courses = courses,
            sessions = sessions,
            events = emptyList(),
            settings = UserSettings(),
            adjustments = emptyList(),
        )
        return PassphraseResult(data, diagnostics)
    }

    private fun deflate(source: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        DeflaterOutputStream(out).use { stream -> stream.write(source) }
        return out.toByteArray()
    }

    /* 解压限制输出大小,防止异常口令在解压阶段耗尽内存 */
    private fun inflate(source: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        InflaterInputStream(ByteArrayInputStream(source)).use { stream ->
            val buffer = ByteArray(INFLATE_BUFFER)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (out.size() + read > MAX_PAYLOAD_BYTES) {
                    throw IllegalArgumentException("payload exceeds limit")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun checksum(bytes: ByteArray): Long {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value
    }

    private fun hexOf(value: Long): String = String.format("%08x", value and 0xFFFFFFFFL)

    private fun failure(code: String, message: String): PassphraseResult =
        PassphraseResult(null, listOf(error(code, message)))

    private fun error(code: String, message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, null)

    private fun warning(code: String, message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, null)

    private const val INFLATE_BUFFER = 4096
}
