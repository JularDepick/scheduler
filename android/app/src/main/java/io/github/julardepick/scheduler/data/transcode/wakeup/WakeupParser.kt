package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/* 五段文本的切分、形状认领与逐段解析,字段缺失由映射层吸收 */
object WakeupParser {

    const val SEGMENT_COUNT: Int = 5

    private val json = Json { isLenient = true }

    /* 至少五个非空行且前四行均可解析为 JSON */
    fun looksLike(text: String): Boolean {
        val lines = nonBlankLines(text)
        if (lines.size < SEGMENT_COUNT) return false
        return lines.take(SEGMENT_COUNT - 1).all { elementOf(it.text) != null }
    }

    fun parse(text: String): WakeupDocument {
        val diagnostics = mutableListOf<Diagnostic>()
        val lines = nonBlankLines(text)
        if (lines.size != SEGMENT_COUNT) {
            diagnostics += failure(
                DiagnosticCodes.WAKEUP_LINE_COUNT,
                "非空行数为 " + lines.size + ",需要 " + SEGMENT_COUNT + " 段",
            )
        }
        val segments = lines.map { line ->
            val element = elementOf(line.text)
            if (element == null) {
                diagnostics += failure(
                    DiagnosticCodes.WAKEUP_JSON_INVALID,
                    "该行无法解析为 JSON",
                    location(line.number),
                )
            }
            LineSegment(line.number, element)
        }
        val claimed = claim(segments, diagnostics)
        val timeTable = claimed[SegmentKind.TIME_TABLE]?.let { toTimeTableMeta(it.element) }
        val nodes = claimed[SegmentKind.NODES]?.let(::toNodes).orEmpty()
        val table = claimed[SegmentKind.TABLE]?.let { toTableMeta(it.element) }
        val courses = claimed[SegmentKind.COURSES]?.let(::toCourses).orEmpty()
        val details = claimed[SegmentKind.DETAILS]?.let(::toDetails).orEmpty()
        if (table == null) {
            diagnostics += failure(DiagnosticCodes.WAKEUP_TABLE_MISSING, "缺少课表元数据段")
        } else if (table.id == null) {
            diagnostics += warning(
                DiagnosticCodes.WAKEUP_TABLE_MISSING,
                "课表元数据缺少标识,按明细中出现最多的课表标识过滤",
            )
        }
        if (nodes.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.WAKEUP_SECTION_EMPTY, "节次段为空,无法换算节次")
        }
        if (claimed[SegmentKind.COURSES] == null) {
            diagnostics += failure(DiagnosticCodes.WAKEUP_JSON_INVALID, "缺少课程定义段")
        }
        if (claimed[SegmentKind.DETAILS] == null) {
            diagnostics += failure(DiagnosticCodes.WAKEUP_JSON_INVALID, "缺少排课明细段")
        }
        return WakeupDocument(
            timeTable = timeTable,
            nodes = nodes,
            table = table,
            courses = courses,
            details = details,
            diagnostics = diagnostics,
        )
    }

    /* 先按形状认领,同类多余行忽略,缺失段再按行号兜底 */
    private fun claim(
        segments: List<LineSegment>,
        diagnostics: MutableList<Diagnostic>,
    ): Map<SegmentKind, LineSegment> {
        val claimed = LinkedHashMap<SegmentKind, LineSegment>()
        segments.forEach { segment ->
            val element = segment.element ?: return@forEach
            val kind = kindOf(element) ?: return@forEach
            if (!claimed.containsKey(kind)) claimed[kind] = segment
        }
        if (segments.size == SEGMENT_COUNT) {
            POSITIONAL_ORDER.forEachIndexed { index, kind ->
                if (claimed.containsKey(kind)) return@forEachIndexed
                val segment = segments[index]
                if (segment.element == null) return@forEachIndexed
                claimed[kind] = segment
                diagnostics += notice(
                    DiagnosticCodes.WAKEUP_LINE_COUNT,
                    "按行号兜底认领为" + label(kind),
                    location(segment.number),
                )
            }
        }
        return claimed
    }

    private fun kindOf(element: JsonElement): SegmentKind? = when (element) {
        is JsonObject -> when {
            element.containsKey(TABLE_KEY) -> SegmentKind.TABLE
            element.containsKey("courseLen") || element.containsKey("sameLen") -> SegmentKind.TIME_TABLE
            element.containsKey("name") -> SegmentKind.TIME_TABLE
            else -> null
        }

        is JsonArray -> kindOfArray(element)
        else -> null
    }

    private fun kindOfArray(array: JsonArray): SegmentKind? {
        val objects = array.filterIsInstance<JsonObject>()
        if (objects.isEmpty()) return null
        if (objects.any { it.containsKey("courseName") }) return SegmentKind.COURSES
        if (objects.any { it.containsKey("startNode") || it.containsKey("day") }) return SegmentKind.DETAILS
        val hasNode = objects.any { it.containsKey("node") && (it.containsKey("startTime") || it.containsKey("endTime")) }
        return if (hasNode) SegmentKind.NODES else null
    }

    private fun toTimeTableMeta(element: JsonElement?): WakeupTimeTableMeta? {
        val obj = element as? JsonObject ?: return null
        return WakeupTimeTableMeta(
            id = obj.intOf("id"),
            name = obj.textOf("name"),
            sameLen = obj.flagOf("sameLen"),
            courseLen = obj.intOf("courseLen"),
        )
    }

    private fun toTableMeta(element: JsonElement?): WakeupTableMeta? {
        val obj = element as? JsonObject ?: return null
        return WakeupTableMeta(
            id = obj.intOf("id"),
            name = obj.textOf("tableName"),
            startDate = obj.textOf("startDate"),
            maxWeek = obj.intOf("maxWeek"),
            timeTable = obj.intOf("timeTable"),
            sundayFirst = obj.flagOf("sundayFirst"),
        )
    }

    private fun toNodes(segment: LineSegment): List<WakeupTimeNode> {
        val array = segment.element as? JsonArray ?: return emptyList()
        return array.filterIsInstance<JsonObject>().map { obj ->
            WakeupTimeNode(
                node = obj.intOf("node"),
                startTime = obj.textOf("startTime"),
                endTime = obj.textOf("endTime"),
                timeTable = obj.intOf("timeTable"),
            )
        }
    }

    private fun toCourses(segment: LineSegment): List<WakeupCourseDef> {
        val array = segment.element as? JsonArray ?: return emptyList()
        return array.filterIsInstance<JsonObject>().map { obj ->
            WakeupCourseDef(
                id = obj.intOf("id"),
                name = obj.textOf("courseName").trim(),
                color = obj.textOf("color").trim(),
                tableId = obj.intOf("tableId"),
                credit = obj.textOf("credit").trim(),
                note = obj.textOf("note").trim(),
            )
        }
    }

    private fun toDetails(segment: LineSegment): List<WakeupDetail> {
        val array = segment.element as? JsonArray ?: return emptyList()
        return array.filterIsInstance<JsonObject>().mapIndexed { index, obj ->
            WakeupDetail(
                line = segment.number,
                index = index,
                courseRef = obj.intOf("id"),
                day = obj.intOf("day"),
                startNode = obj.intOf("startNode"),
                step = obj.intOf("step"),
                startWeek = obj.intOf("startWeek"),
                endWeek = obj.intOf("endWeek"),
                type = obj.intOf("type"),
                room = obj.textOf("room").trim(),
                teacher = obj.textOf("teacher").trim(),
                ownTime = obj.flagOf("ownTime"),
                startTime = obj.textOf("startTime").trim(),
                endTime = obj.textOf("endTime").trim(),
                tableId = obj.intOf("tableId"),
            )
        }
    }

    private fun JsonObject.textOf(key: String): String {
        val primitive = this[key] as? JsonPrimitive ?: return ""
        if (primitive is JsonNull) return ""
        return primitive.content
    }

    private fun JsonObject.intOf(key: String): Int? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        val text = primitive.content.trim()
        text.toIntOrNull()?.let { return it }
        return text.toDoubleOrNull()?.toInt()
    }

    private fun JsonObject.flagOf(key: String): Boolean? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return when (primitive.content.trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }

    private fun elementOf(text: String): JsonElement? =
        runCatching { json.parseToJsonElement(text) }.getOrNull()

    private fun nonBlankLines(text: String): List<SourceLine> =
        text.removePrefix("\uFEFF")
            .split("\n")
            .mapIndexed { index, raw -> SourceLine(index + 1, raw.trimEnd('\r')) }
            .filter { it.text.isNotBlank() }

    private fun label(kind: SegmentKind): String = when (kind) {
        SegmentKind.TIME_TABLE -> "作息表元数据"
        SegmentKind.NODES -> "节次时刻"
        SegmentKind.TABLE -> "课表元数据"
        SegmentKind.COURSES -> "课程定义"
        SegmentKind.DETAILS -> "排课明细"
    }

    private fun location(line: Int): String = "第 " + line + " 行"

    private fun failure(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun notice(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    private const val TABLE_KEY: String = "startDate"

    private val POSITIONAL_ORDER: List<SegmentKind> = listOf(
        SegmentKind.TIME_TABLE,
        SegmentKind.NODES,
        SegmentKind.TABLE,
        SegmentKind.COURSES,
        SegmentKind.DETAILS,
    )

    private data class SourceLine(val number: Int, val text: String)

    private data class LineSegment(val number: Int, val element: JsonElement?)

    /* 五段各自的内容形状 */
    private enum class SegmentKind {
        TIME_TABLE,
        NODES,
        TABLE,
        COURSES,
        DETAILS,
    }
}
