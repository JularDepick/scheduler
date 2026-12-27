package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.UserSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/* 解码结论,内容为空表示文件不可用 */
data class PortableResult(
    val content: PortableContent?,
    val diagnostics: List<Diagnostic>,
    val formatVersion: Int? = null,
) {
    val usable: Boolean
        get() = content != null && diagnostics.none { it.isBlocking }

    val blocking: List<Diagnostic>
        get() = diagnostics.filter { it.isBlocking }
}

/* 私有格式的编码与解码,含版本分支与容错读取 */
object PortableCodec {

    const val FORMAT_NAME: String = "scheduler.schedule"

    const val CURRENT_FORMAT_VERSION: Int = 1

    const val CURRENT_SCHEMA_VERSION: Int = AppData.CURRENT_SCHEMA_VERSION

    /* 读取层文件大小上限 */
    const val MAX_BYTES: Int = 4 * 1024 * 1024

    val SUPPORTED_FORMAT_VERSIONS: IntRange = 1..CURRENT_FORMAT_VERSION

    private val TIMESTAMP_PATTERN: Regex = Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}([+-]\\d{2}:\\d{2}|Z)?")

    /* 来源识别: 信封格式标识是否匹配 */
    fun looksLikeDocument(text: String): Boolean {
        val element = runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")) }.getOrNull()
        val obj = element as? JsonObject ?: return false
        val format = obj["format"] as? JsonPrimitive ?: return false
        return format.isString && format.content == FORMAT_NAME
    }

    /* 编码完整信封文档 */
    fun encode(document: PortableDocument): String = CompactRenderer.render(documentJson(document))

    /* 编码内容区,主文件只保存这一段 */
    fun encodeContent(content: PortableContent): String = CompactRenderer.render(contentJson(content))

    /* 解码完整信封文档 */
    fun decodeDocument(text: String): PortableResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val root = parseObject(text, "$", diagnostics) ?: return PortableResult(null, diagnostics)
        val format = readString(root, "format", "$.format", true, "", diagnostics)
        if (format.isNotEmpty() && format != FORMAT_NAME) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "信封格式标识不支持: " + format, "$.format")
        }
        val formatVersion = readInt(root, "formatVersion", "$.formatVersion", true, 0, diagnostics)
        val generator = root["generator"]
        if (generator == null || generator is JsonNull) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少生成方信息", "$.generator")
        } else if (generator !is JsonObject) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "生成方信息不是对象", "$.generator")
        } else {
            readString(generator, "app", "$.generator.app", true, "", diagnostics)
            readString(generator, "appVersion", "$.generator.appVersion", true, "", diagnostics)
            readString(generator, "platform", "$.generator.platform", true, "", diagnostics)
        }
        val exportedAt = readString(root, "exportedAt", "$.exportedAt", true, "", diagnostics)
        if (exportedAt.isNotEmpty() && !TIMESTAMP_PATTERN.matches(exportedAt)) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "导出时间格式不符: " + exportedAt,
                "$.exportedAt",
            )
        }
        diagnostics += PortableValidator.validateFormatVersion(formatVersion)
        if (diagnostics.any { it.isBlocking }) return PortableResult(null, diagnostics, formatVersion)
        val content = readContent(root["content"], "$.content", diagnostics)
        if (content == null || diagnostics.any { it.isBlocking }) {
            return PortableResult(null, diagnostics, formatVersion)
        }
        diagnostics += PortableValidator.validateSchemaVersion(content.schemaVersion)
        if (diagnostics.any { it.isBlocking }) return PortableResult(null, diagnostics, formatVersion)
        diagnostics += PortableValidator.validateContent(content, "$.content")
        return PortableResult(content, diagnostics, formatVersion)
    }

    /* 解码内容区,主文件走此入口 */
    fun decodeContent(text: String): PortableResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val root = parseObject(text, "$", diagnostics) ?: return PortableResult(null, diagnostics)
        val content = readContent(root, "$", diagnostics)
        if (content == null || diagnostics.any { it.isBlocking }) return PortableResult(null, diagnostics)
        diagnostics += PortableValidator.validateSchemaVersion(content.schemaVersion)
        if (diagnostics.any { it.isBlocking }) return PortableResult(null, diagnostics)
        diagnostics += PortableValidator.validateContent(content, "$")
        return PortableResult(content, diagnostics)
    }

    /* 读取层: 大小上限、UTF-8 与 BOM,再走信封解码 */
    fun decodeDocument(bytes: ByteArray): PortableResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val text = readText(bytes, diagnostics) ?: return PortableResult(null, diagnostics)
        return decodeDocument(text)
    }

    /* 读取层: 主文件内容区入口 */
    fun decodeContent(bytes: ByteArray): PortableResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val text = readText(bytes, diagnostics) ?: return PortableResult(null, diagnostics)
        return decodeContent(text)
    }

    fun documentJson(document: PortableDocument): JsonObject = buildJsonObject {
        putText("format", document.format, explicit = true)
        putNumber("formatVersion", document.formatVersion, explicit = true)
        putNested(
            "generator",
            buildJsonObject {
                putText("app", document.generator.app, explicit = true)
                putText("appVersion", document.generator.appVersion, explicit = true)
                putText("platform", document.generator.platform, explicit = true)
            },
        )
        putText("exportedAt", document.exportedAt, explicit = true)
        putNested("content", contentJson(document.content))
    }

    fun contentJson(content: PortableContent): JsonObject = buildJsonObject {
        putNumber("schemaVersion", content.schemaVersion, explicit = true)
        putText("activeTimetableId", content.activeTimetableId, explicit = true)
        putNested("timetables", JsonArray(content.timetables.map { timetableJson(it) }))
        putNested("events", JsonArray(content.events.map { eventJson(it) }))
        putNested("settings", settingsJson(content.settings))
        if (content.adjustments.isNotEmpty()) {
            putNested("adjustments", JsonArray(content.adjustments.map { adjustmentJson(it) }))
        }
    }

    private fun timetableJson(timetable: PortableTimetable): JsonObject = buildJsonObject {
        putText("id", timetable.id, explicit = true)
        putText("name", timetable.name)
        putText("startDate", timetable.startDate)
        putNumber("totalWeeks", timetable.totalWeeks)
        putNested("sections", JsonArray(timetable.sections.map { sectionJson(it) }))
        putNested("courses", JsonArray(timetable.courses.map { courseJson(it) }))
    }

    private fun sectionJson(section: PortableSection): JsonObject = buildJsonObject {
        putNumber("index", section.index)
        putText("start", section.start)
        putText("end", section.end)
    }

    private fun courseJson(course: PortableCourse): JsonObject = buildJsonObject {
        putText("id", course.id, explicit = true)
        putText("name", course.name)
        putText("shortName", course.shortName)
        putText("teacher", course.teacher)
        putText("note", course.note)
        putText("colorKey", course.colorKey, explicit = true)
        putNested("sessions", JsonArray(course.sessions.map { sessionJson(it) }))
    }

    private fun sessionJson(session: PortableSession): JsonObject = buildJsonObject {
        putText("id", session.id, explicit = true)
        putNumber("weekday", session.weekday)
        putNumber("startSection", session.startSection)
        putNumber("endSection", session.endSection)
        putNested(
            "weeks",
            buildJsonObject {
                putNumber("start", session.weeks.start)
                putNumber("end", session.weeks.end)
                putText("parity", session.weeks.parity, explicit = true)
                putNested("extra", JsonArray(session.weeks.extra.map { JsonPrimitive(it) }))
            },
        )
        putText("location", session.location)
        putText("teacher", session.teacher)
        putText("note", session.note)
        putNested(
            "timeOverride",
            session.timeOverride?.let { range ->
                buildJsonObject {
                    putText("start", range.start)
                    putText("end", range.end)
                }
            } ?: JsonObject(emptyMap()),
        )
    }

    private fun eventJson(event: PortableEvent): JsonObject = buildJsonObject {
        putText("id", event.id, explicit = true)
        putText("title", event.title)
        putText("date", event.date)
        event.start?.let { put("start", JsonPrimitive(it)) }
        event.end?.let { put("end", JsonPrimitive(it)) }
        event.courseId?.let { if (it.isNotEmpty()) put("courseId", JsonPrimitive(it)) }
        putText("note", event.note)
        putFlag("done", event.done)
    }

    private fun adjustmentJson(item: PortableAdjustment): JsonObject = buildJsonObject {
        putText("id", item.id, explicit = true)
        putText("sessionId", item.sessionId, explicit = true)
        putText("originalDate", item.originalDate)
        putText("kind", item.kind, explicit = true)
        item.targetDate?.let { putText("targetDate", it) }
        item.targetStartSection?.let { putNumber("targetStartSection", it) }
        item.targetEndSection?.let { putNumber("targetEndSection", it) }
        item.targetStart?.let { putText("targetStart", it) }
        item.targetEnd?.let { putText("targetEnd", it) }
        putText("note", item.note)
    }

    private fun settingsJson(settings: PortableSettings): JsonObject = buildJsonObject {
        putFlag("dynamicColor", settings.dynamicColor, explicit = true)
        putFlag("followSystemDark", settings.followSystemDark, explicit = true)
        putFlag("darkTheme", settings.darkTheme)
        putFlag("showWeekend", settings.showWeekend, explicit = true)
        putText("density", settings.density, explicit = settings.density.isNotEmpty())
        if (settings.reminderEnabled) putFlag("reminderEnabled", true)
        if (settings.reminderLeadMinutes != UserSettings.DEFAULT_REMINDER_LEAD_MINUTES) {
            putNumber("reminderLeadMinutes", settings.reminderLeadMinutes)
        }
    }

    private fun parseObject(text: String, path: String, diagnostics: MutableList<Diagnostic>): JsonObject? {
        val body = text.removePrefix("\uFEFF")
        if (body.isBlank()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "文件为空", path)
            return null
        }
        val element = try {
            Json.parseToJsonElement(body)
        } catch (error: Exception) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "JSON 解析失败: " + (error.message ?: "未知错误"),
                path,
            )
            return null
        }
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "根节点不是对象", path)
        }
        return obj
    }

    private fun readText(bytes: ByteArray, diagnostics: MutableList<Diagnostic>): String? {
        if (bytes.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "文件为空", "bytes")
            return null
        }
        if (bytes.size > MAX_BYTES) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "文件超过 4 MiB 上限: " + bytes.size + " 字节",
                "bytes",
            )
            return null
        }
        if (bytes.any { it == 0.toByte() }) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "文件含二进制内容", "bytes")
            return null
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (error: Exception) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "文件不是有效的 UTF-8 文本", "bytes")
            return null
        }
        return text.removePrefix("\uFEFF")
    }

    private fun readContent(
        element: JsonElement?,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableContent? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少内容区对象", path)
            return null
        }
        val schemaVersion = readInt(obj, "schemaVersion", path + ".schemaVersion", true, 0, diagnostics)
        if (schemaVersion > CURRENT_SCHEMA_VERSION) {
            return PortableContent(schemaVersion = schemaVersion)
        }
        val tables = readArray(obj, "timetables", path + ".timetables", false, diagnostics)
            .mapIndexedNotNull { index, item -> readTimetable(item, path + ".timetables[" + index + "]", diagnostics) }
        val events = readArray(obj, "events", path + ".events", false, diagnostics)
            .mapIndexedNotNull { index, item -> readEvent(item, path + ".events[" + index + "]", diagnostics) }
        val adjustments = readArray(obj, "adjustments", path + ".adjustments", false, diagnostics)
            .mapIndexedNotNull { index, item ->
                readAdjustment(item, path + ".adjustments[" + index + "]", diagnostics)
            }
        return PortableContent(
            schemaVersion = schemaVersion,
            activeTimetableId = readString(obj, "activeTimetableId", path + ".activeTimetableId", false, "", diagnostics),
            timetables = tables,
            events = events,
            settings = readSettings(obj["settings"], path + ".settings", diagnostics),
            adjustments = adjustments,
        )
    }

    private fun readAdjustment(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableAdjustment? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "日期覆盖项不是对象", path)
            return null
        }
        return PortableAdjustment(
            id = readString(obj, "id", path + ".id", true, "", diagnostics),
            sessionId = readString(obj, "sessionId", path + ".sessionId", true, "", diagnostics),
            originalDate = readString(obj, "originalDate", path + ".originalDate", true, "", diagnostics),
            kind = readString(obj, "kind", path + ".kind", true, "", diagnostics),
            targetDate = readOptionalString(obj, "targetDate", path + ".targetDate", diagnostics),
            targetStartSection = readOptionalInt(obj, "targetStartSection", path + ".targetStartSection", diagnostics),
            targetEndSection = readOptionalInt(obj, "targetEndSection", path + ".targetEndSection", diagnostics),
            targetStart = readOptionalString(obj, "targetStart", path + ".targetStart", diagnostics),
            targetEnd = readOptionalString(obj, "targetEnd", path + ".targetEnd", diagnostics),
            note = readString(obj, "note", path + ".note", false, "", diagnostics),
        )
    }

    private fun readOptionalInt(
        obj: JsonObject,
        key: String,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): Int? {
        val element = obj[key]
        if (element == null || element is JsonNull) return null
        val value = if (element is JsonPrimitive && !element.isString) element.content.toIntOrNull() else null
        if (value == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是整数", path)
        }
        return value
    }

    private fun readTimetable(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableTimetable? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "课表项不是对象", path)
            return null
        }
        return PortableTimetable(
            id = readString(obj, "id", path + ".id", true, "", diagnostics),
            name = readString(obj, "name", path + ".name", false, "", diagnostics),
            startDate = readString(obj, "startDate", path + ".startDate", true, "", diagnostics),
            totalWeeks = readInt(obj, "totalWeeks", path + ".totalWeeks", true, 0, diagnostics),
            sections = readArray(obj, "sections", path + ".sections", true, diagnostics)
                .mapIndexedNotNull { index, item ->
                    readSection(item, path + ".sections[" + index + "]", diagnostics)
                },
            courses = readArray(obj, "courses", path + ".courses", false, diagnostics)
                .mapIndexedNotNull { index, item ->
                    readCourse(item, path + ".courses[" + index + "]", diagnostics)
                },
        )
    }

    private fun readSection(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableSection? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "节次项不是对象", path)
            return null
        }
        return PortableSection(
            index = readInt(obj, "index", path + ".index", true, 0, diagnostics),
            start = readString(obj, "start", path + ".start", true, "", diagnostics),
            end = readString(obj, "end", path + ".end", true, "", diagnostics),
        )
    }

    private fun readCourse(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableCourse? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "课程项不是对象", path)
            return null
        }
        return PortableCourse(
            id = readString(obj, "id", path + ".id", true, "", diagnostics),
            name = readString(obj, "name", path + ".name", false, "", diagnostics),
            shortName = readString(obj, "shortName", path + ".shortName", false, "", diagnostics),
            teacher = readString(obj, "teacher", path + ".teacher", false, "", diagnostics),
            note = readString(obj, "note", path + ".note", false, "", diagnostics),
            colorKey = readString(obj, "colorKey", path + ".colorKey", false, "", diagnostics),
            sessions = readArray(obj, "sessions", path + ".sessions", false, diagnostics)
                .mapIndexedNotNull { index, item ->
                    readSession(item, path + ".sessions[" + index + "]", diagnostics)
                },
        )
    }

    private fun readSession(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableSession? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "课次项不是对象", path)
            return null
        }
        val rawOverride = obj["timeOverride"]
        val overrideRange = rawOverride as? JsonObject
        if (rawOverride != null && rawOverride !is JsonNull && overrideRange == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 timeOverride 不是对象", path + ".timeOverride")
        }
        return PortableSession(
            id = readString(obj, "id", path + ".id", true, "", diagnostics),
            weekday = readInt(obj, "weekday", path + ".weekday", true, 0, diagnostics),
            startSection = readInt(obj, "startSection", path + ".startSection", true, 0, diagnostics),
            endSection = readInt(obj, "endSection", path + ".endSection", true, 0, diagnostics),
            weeks = readWeeks(obj["weeks"], path + ".weeks", diagnostics),
            location = readString(obj, "location", path + ".location", false, "", diagnostics),
            teacher = readString(obj, "teacher", path + ".teacher", false, "", diagnostics),
            note = readString(obj, "note", path + ".note", false, "", diagnostics),
            timeOverride = overrideRange?.let {
                PortableClockRange(
                    start = readString(it, "start", path + ".timeOverride.start", true, "", diagnostics),
                    end = readString(it, "end", path + ".timeOverride.end", true, "", diagnostics),
                )
            },
        )
    }

    private fun readWeeks(
        element: JsonElement?,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableWeeks {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少周次对象", path)
            return PortableWeeks()
        }
        val extra = mutableListOf<Int>()
        val raw = readArray(obj, "extra", path + ".extra", false, diagnostics)
        raw.forEachIndexed { index, item ->
            val week = if (item is JsonPrimitive && !item.isString) item.content.toIntOrNull() else null
            if (week == null) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "补充周次不是整数", path + ".extra[" + index + "]")
            } else {
                extra += week
            }
        }
        return PortableWeeks(
            start = readInt(obj, "start", path + ".start", true, 0, diagnostics),
            end = readInt(obj, "end", path + ".end", true, 0, diagnostics),
            parity = readString(obj, "parity", path + ".parity", true, "", diagnostics),
            extra = extra,
        )
    }

    private fun readEvent(
        element: JsonElement,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableEvent? {
        val obj = element as? JsonObject
        if (obj == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "日程项不是对象", path)
            return null
        }
        return PortableEvent(
            id = readString(obj, "id", path + ".id", true, "", diagnostics),
            title = readString(obj, "title", path + ".title", false, "", diagnostics),
            date = readString(obj, "date", path + ".date", true, "", diagnostics),
            start = readOptionalString(obj, "start", path + ".start", diagnostics),
            end = readOptionalString(obj, "end", path + ".end", diagnostics),
            courseId = readOptionalString(obj, "courseId", path + ".courseId", diagnostics),
            note = readString(obj, "note", path + ".note", false, "", diagnostics),
            done = readBoolean(obj, "done", path + ".done", false, diagnostics),
        )
    }

    private fun readSettings(
        element: JsonElement?,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): PortableSettings {
        val obj = element as? JsonObject ?: return PortableSettings()
        return PortableSettings(
            dynamicColor = readBoolean(obj, "dynamicColor", path + ".dynamicColor", true, diagnostics),
            followSystemDark = readBoolean(obj, "followSystemDark", path + ".followSystemDark", true, diagnostics),
            darkTheme = readBoolean(obj, "darkTheme", path + ".darkTheme", false, diagnostics),
            showWeekend = readBoolean(obj, "showWeekend", path + ".showWeekend", true, diagnostics),
            density = readString(obj, "density", path + ".density", false, "", diagnostics),
            reminderEnabled = readBoolean(obj, "reminderEnabled", path + ".reminderEnabled", false, diagnostics),
            reminderLeadMinutes = readInt(
                obj = obj,
                key = "reminderLeadMinutes",
                path = path + ".reminderLeadMinutes",
                required = false,
                fallback = UserSettings.DEFAULT_REMINDER_LEAD_MINUTES,
                diagnostics = diagnostics,
            ),
        )
    }

    private fun readArray(
        obj: JsonObject,
        key: String,
        path: String,
        required: Boolean,
        diagnostics: MutableList<Diagnostic>,
    ): List<JsonElement> {
        val element = obj[key]
        if (element == null || element is JsonNull) {
            if (required) diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少必填字段 " + key, path)
            return emptyList()
        }
        if (element !is JsonArray) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是数组", path)
            return emptyList()
        }
        return element
    }

    private fun readString(
        obj: JsonObject,
        key: String,
        path: String,
        required: Boolean,
        fallback: String,
        diagnostics: MutableList<Diagnostic>,
    ): String {
        val element = obj[key]
        if (element == null || element is JsonNull) {
            if (required) diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少必填字段 " + key, path)
            return fallback
        }
        if (element !is JsonPrimitive || !element.isString) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是字符串", path)
            return fallback
        }
        return element.content
    }

    private fun readOptionalString(
        obj: JsonObject,
        key: String,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ): String? {
        val element = obj[key]
        if (element == null || element is JsonNull) return null
        if (element !is JsonPrimitive || !element.isString) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是字符串", path)
            return null
        }
        return element.content
    }

    private fun readInt(
        obj: JsonObject,
        key: String,
        path: String,
        required: Boolean,
        fallback: Int,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val element = obj[key]
        if (element == null || element is JsonNull) {
            if (required) diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "缺少必填字段 " + key, path)
            return fallback
        }
        val value = if (element is JsonPrimitive && !element.isString) element.content.toIntOrNull() else null
        if (value == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是整数", path)
            return fallback
        }
        return value
    }

    private fun readBoolean(
        obj: JsonObject,
        key: String,
        path: String,
        fallback: Boolean,
        diagnostics: MutableList<Diagnostic>,
    ): Boolean {
        val element = obj[key]
        if (element == null || element is JsonNull) return fallback
        if (element !is JsonPrimitive || element.isString) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是布尔值", path)
            return fallback
        }
        return when (element.content) {
            "true" -> true
            "false" -> false
            else -> {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "字段 " + key + " 不是布尔值", path)
                fallback
            }
        }
    }

    private fun failure(code: String, message: String, location: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)
}

/* 省略规则: 空串、空数组、空对象、false 与 0 省略,标识与枚举显式写出 */
private fun JsonObjectBuilder.putText(key: String, value: String, explicit: Boolean = false) {
    if (value.isEmpty() && !explicit) return
    put(key, JsonPrimitive(value))
}

private fun JsonObjectBuilder.putNumber(key: String, value: Int, explicit: Boolean = false) {
    if (value == 0 && !explicit) return
    put(key, JsonPrimitive(value))
}

/* 默认值为 true 的布尔成员恒显式写出,避免省略 false 后读取回填错值 */
private fun JsonObjectBuilder.putFlag(key: String, value: Boolean, explicit: Boolean = false) {
    if (!value && !explicit) return
    put(key, JsonPrimitive(value))
}

private fun JsonObjectBuilder.putNested(key: String, value: JsonElement) {
    if (value is JsonArray && value.isEmpty()) return
    if (value is JsonObject && value.isEmpty()) return
    put(key, value)
}
