package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import java.time.LocalDate

/*
 * VCALENDAR 解析。折行续行按 RFC 5545 合并,只读取 VEVENT 自身的属性,
 * 嵌套的 VALARM 等组件整段跳过;TZID 与结尾的 Z 一律按本地墙钟理解。
 */
object IcsParser {

    const val COMPONENT_CALENDAR: String = "VCALENDAR"

    const val COMPONENT_EVENT: String = "VEVENT"

    const val PRODUCT_MARKER: String = "WAKEUPSCHEDULE"

    fun looksLike(text: String): Boolean {
        val body = text.removePrefix("\uFEFF")
        if (body.isEmpty()) return false
        val upper = body.uppercase()
        if (upper.contains("PRODID") && upper.contains(PRODUCT_MARKER)) return true
        return upper.contains("BEGIN:" + COMPONENT_CALENDAR) && upper.contains("BEGIN:" + COMPONENT_EVENT)
    }

    fun parse(text: String): IcsDocument {
        val diagnostics = mutableListOf<Diagnostic>()
        val lines = unfold(text.removePrefix("\uFEFF"))
        val events = mutableListOf<IcsEvent>()
        val stack = ArrayDeque<String>()
        var productId = ""
        var builder: EventBuilder? = null
        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            val upper = line.uppercase()
            if (upper.startsWith(BEGIN_PREFIX)) {
                val name = upper.removePrefix(BEGIN_PREFIX).trim()
                stack.addLast(name)
                if (name == COMPONENT_EVENT) builder = EventBuilder(index + 1)
                return@forEachIndexed
            }
            if (upper.startsWith(END_PREFIX)) {
                val name = upper.removePrefix(END_PREFIX).trim()
                if (name == COMPONENT_EVENT) {
                    builder?.let { events += it.build() }
                    builder = null
                }
                if (stack.isNotEmpty()) stack.removeLast()
                return@forEachIndexed
            }
            if (stack.size == 1 && stack.last() == COMPONENT_CALENDAR) {
                val property = splitProperty(line)
                if (property.name == "PRODID") productId = property.value
                return@forEachIndexed
            }
            if (stack.size == 2 && stack.last() == COMPONENT_EVENT) {
                builder?.let { applyProperty(it, line, index + 1, diagnostics) }
            }
        }
        if (events.isEmpty()) {
            diagnostics += failure(IcsCodes.CALENDAR, "文件中没有课程事件")
        }
        return IcsDocument(productId = productId, events = events, diagnostics = diagnostics)
    }

    private fun applyProperty(
        builder: EventBuilder,
        line: String,
        index: Int,
        diagnostics: MutableList<Diagnostic>,
    ) {
        val property = splitProperty(line)
        when (property.name) {
            "SUMMARY" -> builder.summary = unescape(property.value)
            "LOCATION" -> builder.location = unescape(property.value)
            "DESCRIPTION" -> builder.description = unescape(property.value)
            "DTSTART" -> builder.start = parseDateTime(property.value, index, diagnostics)
            "DTEND" -> builder.end = parseDateTime(property.value, index, diagnostics)
            "RRULE" -> builder.rule = parseRule(property.value, index, diagnostics)
            else -> Unit
        }
    }

    /* 折行续行以单个空格或制表符开头,续行首字符不计入内容 */
    private fun unfold(text: String): List<String> {
        val lines = mutableListOf<String>()
        text.split("\n").forEach { raw ->
            val line = raw.trimEnd('\r')
            val continuation = line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t') && lines.isNotEmpty()
            if (continuation) {
                lines[lines.size - 1] = lines[lines.size - 1] + line.substring(1)
            } else {
                lines += line
            }
        }
        return lines
    }

    private fun splitProperty(line: String): IcsProperty {
        val colon = line.indexOf(':')
        if (colon < 0) return IcsProperty("", "")
        val head = line.substring(0, colon)
        val semicolon = head.indexOf(';')
        val name = (if (semicolon < 0) head else head.substring(0, semicolon)).trim().uppercase()
        return IcsProperty(name, line.substring(colon + 1))
    }

    private fun parseDateTime(
        value: String,
        index: Int,
        diagnostics: MutableList<Diagnostic>,
    ): IcsDateTime? {
        val text = value.trim()
        val date = dateOf(text)
        if (date == null) {
            diagnostics += warning(IcsCodes.TIME, "时刻无法解析: " + text, location(index))
            return null
        }
        if (text.length == DATE_LENGTH) return IcsDateTime(date, null)
        val time = text.substring(DATE_LENGTH + 1).take(TIME_LENGTH)
        val hour = time.take(2).toIntOrNull()
        val minute = if (time.length >= 4) time.substring(2, 4).toIntOrNull() else 0
        if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
            diagnostics += warning(IcsCodes.TIME, "时刻无法解析: " + text, location(index))
            return null
        }
        return IcsDateTime(date, hour * MINUTES_PER_HOUR + minute)
    }

    private fun parseRule(
        value: String,
        index: Int,
        diagnostics: MutableList<Diagnostic>,
    ): IcsRule? {
        val parts = value.split(';').mapNotNull { part ->
            val equals = part.indexOf('=')
            if (equals <= 0) null else part.substring(0, equals).trim().uppercase() to part.substring(equals + 1).trim()
        }.toMap()
        if (parts.isEmpty()) return null
        val frequency = parts["FREQ"]
        if (frequency != null && frequency.uppercase() != "WEEKLY") {
            diagnostics += warning(
                IcsCodes.WEEK,
                "重复规则不是每周: " + frequency + ",按每周处理",
                location(index),
            )
        }
        val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        return IcsRule(
            interval = interval,
            until = parts["UNTIL"]?.let(::dateOf),
            count = parts["COUNT"]?.toIntOrNull(),
            byDay = parts["BYDAY"]?.let { parseByDay(it, index, diagnostics) } ?: emptyList(),
        )
    }

    /* 每周重复的星期集合;序号前缀(如 1MO)只取星期,无法识别的取值给出提示 */
    private fun parseByDay(
        value: String,
        index: Int,
        diagnostics: MutableList<Diagnostic>,
    ): List<Int> {
        val days = mutableListOf<Int>()
        value.split(',').forEach { token ->
            val weekday = WEEKDAYS[token.trim().uppercase().takeLast(WEEKDAY_CHARS)]
            if (weekday == null) {
                diagnostics += warning(IcsCodes.WEEK, "无法识别的星期: " + token, location(index))
            } else if (weekday !in days) {
                days += weekday
            }
        }
        return days
    }

    /* 只取年月日,时区偏移不参与换算 */
    private fun dateOf(text: String): LocalDate? {
        val digits = text.trim().take(DATE_LENGTH)
        if (digits.length < DATE_LENGTH || !digits.all { it.isDigit() }) return null
        return runCatching {
            LocalDate.of(
                digits.substring(0, 4).toInt(),
                digits.substring(4, 6).toInt(),
                digits.substring(6, 8).toInt(),
            )
        }.getOrNull()
    }

    private fun unescape(value: String): String {
        if (!value.contains('\\')) return value
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char != '\\' || index + 1 >= value.length) {
                builder.append(char)
                index++
                continue
            }
            when (val next = value[index + 1]) {
                'n', 'N' -> builder.append('\n')
                ',' -> builder.append(',')
                ';' -> builder.append(';')
                '\\' -> builder.append('\\')
                else -> {
                    builder.append(char)
                    builder.append(next)
                }
            }
            index += 2
        }
        return builder.toString()
    }

    private fun location(index: Int): String = "第 " + index + " 行"

    private fun failure(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private const val BEGIN_PREFIX: String = "BEGIN:"

    private const val END_PREFIX: String = "END:"

    private const val DATE_LENGTH: Int = 8

    private const val TIME_LENGTH: Int = 6

    private const val MINUTES_PER_HOUR: Int = 60

    /* 星期缩写,与 java.time 的 1 至 7 对应 */
    private const val WEEKDAY_CHARS: Int = 2

    private val WEEKDAYS: Map<String, Int> = mapOf(
        "MO" to 1,
        "TU" to 2,
        "WE" to 3,
        "TH" to 4,
        "FR" to 5,
        "SA" to 6,
        "SU" to 7,
    )

    private data class IcsProperty(val name: String, val value: String)

    /* 事件属性的收集容器,组件结束时产出不可变事件 */
    private class EventBuilder(private val line: Int) {
        var summary: String = ""
        var location: String = ""
        var description: String = ""
        var start: IcsDateTime? = null
        var end: IcsDateTime? = null
        var rule: IcsRule? = null

        fun build(): IcsEvent = IcsEvent(
            line = line,
            summary = summary,
            location = location,
            description = description,
            start = start,
            end = end,
            rule = rule,
        )
    }
}
