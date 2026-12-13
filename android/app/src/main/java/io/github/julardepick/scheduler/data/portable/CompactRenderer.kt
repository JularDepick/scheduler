package io.github.julardepick.scheduler.data.portable

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

/* 行压缩渲染器: 以 JSON 元素树为输入,按单行容纳规则输出文本 */
object CompactRenderer {

    /* 每层缩进空格数 */
    const val INDENT_UNIT: Int = 2

    /* 简单值单行宽度上限,东亚宽字符按 2 列计 */
    const val MAX_LINE_COLUMNS: Int = 160

    private val INTEGER_PATTERN: Regex = Regex("-?(0|[1-9][0-9]*)")

    /* 渲染为以换行结尾的文本 */
    fun render(element: JsonElement): String {
        val lines = mutableListOf<String>()
        appendValue(element, 0, 0, lines)
        return lines.joinToString("\n", postfix = "\n")
    }

    /* 单行形态,不可单行时返回 null */
    fun inlineForm(element: JsonElement): String? = when (element) {
        is JsonObject -> inlineObject(element)
        is JsonArray -> inlineArray(element)
        else -> primitiveText(element)
    }

    /* 文本列宽,东亚宽字符按 2 列计 */
    fun columns(text: String): Int {
        var width = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            width += if (isWide(codePoint)) 2 else 1
            index += if (codePoint >= 0x10000) 2 else 1
        }
        return width
    }

    /* 字符串字面量,只转义引号、反斜杠与控制字符 */
    fun quote(text: String): String {
        val builder = StringBuilder(text.length + 2)
        builder.append('"')
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char == '"' -> builder.append("\\\"")
                char == '\\' -> builder.append("\\\\")
                char == '\n' -> builder.append("\\n")
                char == '\r' -> builder.append("\\r")
                char == '\t' -> builder.append("\\t")
                char == '\b' -> builder.append("\\b")
                char == '\u000C' -> builder.append("\\f")
                char < ' ' -> builder.append("\\u").append(char.code.toString(16).padStart(4, '0'))
                else -> builder.append(char)
            }
            index++
        }
        builder.append('"')
        return builder.toString()
    }

    private fun inlineObject(obj: JsonObject): String? {
        if (obj.isEmpty()) return "{}"
        val builder = StringBuilder()
        for (entry in obj.entries) {
            val value = inlineForm(entry.value) ?: return null
            if (builder.isNotEmpty()) builder.append(',')
            builder.append(quote(entry.key)).append(':').append(value)
        }
        return "{" + builder + "}"
    }

    private fun inlineArray(array: JsonArray): String? {
        if (array.isEmpty()) return "[]"
        val builder = StringBuilder()
        for (element in array) {
            /* 含对象数组一律展开 */
            if (element is JsonObject) return null
            val value = inlineForm(element) ?: return null
            if (builder.isNotEmpty()) builder.append(',')
            builder.append(value)
        }
        return "[" + builder + "]"
    }

    private fun primitiveText(element: JsonElement): String? {
        if (element !is JsonPrimitive) return null
        if (element is JsonNull) return "null"
        if (element.isString) return quote(element.content)
        return literal(element.content)
    }

    /* 数字不带正号与前导零,不使用科学计数法 */
    private fun literal(raw: String): String {
        if (raw == "true" || raw == "false") return raw
        if (INTEGER_PATTERN.matches(raw)) return raw
        val plain = runCatching { BigDecimal(raw).stripTrailingZeros().toPlainString() }.getOrNull()
        return plain ?: raw
    }

    private fun appendValue(element: JsonElement, depth: Int, extraColumns: Int, out: MutableList<String>) {
        val inline = inlineForm(element)
        if (inline != null && padWidth(depth) + extraColumns + columns(inline) <= MAX_LINE_COLUMNS) {
            out.add(pad(depth) + inline)
            return
        }
        when (element) {
            is JsonObject -> appendObject(element, depth, out)
            is JsonArray -> appendArray(element, depth, out)
            else -> out.add(pad(depth) + (inline ?: "null"))
        }
    }

    private fun appendObject(obj: JsonObject, depth: Int, out: MutableList<String>) {
        out.add(pad(depth) + "{")
        val entries = obj.entries.toList()
        for (index in entries.indices) {
            val entry = entries[index]
            val prefix = quote(entry.key) + ": "
            val child = mutableListOf<String>()
            appendValue(entry.value, depth + 1, columns(prefix), child)
            child[0] = pad(depth + 1) + prefix + child[0].removePrefix(pad(depth + 1))
            out.addAll(child)
            if (index != entries.lastIndex) out[out.lastIndex] = out.last() + ','
        }
        out.add(pad(depth) + "}")
    }

    private fun appendArray(array: JsonArray, depth: Int, out: MutableList<String>) {
        out.add(pad(depth) + "[")
        for (index in array.indices) {
            appendValue(array[index], depth + 1, 0, out)
            if (index != array.lastIndex) out[out.lastIndex] = out.last() + ','
        }
        out.add(pad(depth) + "]")
    }

    private fun pad(depth: Int): String = " ".repeat(depth * INDENT_UNIT)

    private fun padWidth(depth: Int): Int = depth * INDENT_UNIT

    private fun isWide(codePoint: Int): Boolean = when (codePoint) {
        in 0x1100..0x115F, in 0x2E80..0x303E, in 0x3041..0x33FF,
        in 0x3400..0x4DBF, in 0x4E00..0x9FFF, in 0xA000..0xA4CF,
        in 0xA960..0xA97F, in 0xAC00..0xD7A3, in 0xF900..0xFAFF,
        in 0xFE10..0xFE19, in 0xFE30..0xFE6F, in 0xFF00..0xFF60,
        in 0xFFE0..0xFFE6, in 0x1F300..0x1F64F, in 0x1F900..0x1F9FF,
        in 0x20000..0x2FFFD, in 0x30000..0x3FFFD -> true
        else -> false
    }
}
