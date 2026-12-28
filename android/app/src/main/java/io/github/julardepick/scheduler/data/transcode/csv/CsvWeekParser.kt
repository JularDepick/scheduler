package io.github.julardepick.scheduler.data.transcode.csv

import io.github.julardepick.scheduler.data.model.Timetable

/* 周数解析结论,错误非空时周次不可用 */
data class CsvWeekParse(
    val weeks: List<Int> = emptyList(),
    val error: String? = null,
)

/*
 * CSV 周数写法解析: 支持 1-16、1-16周、1-15周(单)、1-16双周、
 * 1-8,10-16 以及单周与范围混写,结果展开为升序去重周次。
 */
object CsvWeekParser {

    fun parse(raw: String): CsvWeekParse {
        val source = raw.trim()
        if (source.isEmpty()) return CsvWeekParse(error = "周数不能为空")
        val translated = buildString { source.forEach { append(translate(it)) } }
        val normalized = translated
            .replace("周次", "")
            .replace("周", "")
            .replace('，', ',')
            .replace('、', ',')
            .replace('；', ',')
            .replace(';', ',')
            .replace('／', '/')
            .replace('～', '-')
            .replace('~', '-')
            .replace('–', '-')
            .replace('—', '-')
            .replace('至', '-')
            .replace("第", "")
            .replace('（', '(')
            .replace('）', ')')
            .filterNot { it.isWhitespace() }
        if (normalized.isEmpty()) return CsvWeekParse(error = "周数格式无法识别: " + source)
        val tokens = normalized.split(',', '/')
        if (tokens.any { it.isEmpty() }) {
            return CsvWeekParse(error = "周数存在空项: " + source)
        }
        val weeks = sortedSetOf<Int>()
        tokens.forEach { token ->
            val parsed = parseToken(token)
            if (parsed.error != null) {
                return CsvWeekParse(error = parsed.error + " (" + source + ")")
            }
            weeks.addAll(parsed.weeks)
        }
        if (weeks.isEmpty()) return CsvWeekParse(error = "周次筛选后为空: " + source)
        return CsvWeekParse(weeks.toList())
    }

    private fun parseToken(token: String): CsvWeekParse {
        val odd = token.contains('单') || token.contains('奇')
        val even = token.contains('双') || token.contains('偶')
        if (odd && even) return CsvWeekParse(error = "单双周标记冲突")
        val body = token
            .replace("单", "")
            .replace("双", "")
            .replace("奇", "")
            .replace("偶", "")
            .replace("(", "")
            .replace(")", "")
        if (body.isEmpty() || body.startsWith("-") || body.endsWith("-") || body.contains("--")) {
            return CsvWeekParse(error = "周数格式不符")
        }
        val dash = body.indexOf('-')
        val values = if (dash < 0) {
            val number = body.toIntOrNull() ?: return CsvWeekParse(error = "周数不是数字: " + body)
            if (number !in 1..Timetable.MAX_TOTAL_WEEKS) {
                return CsvWeekParse(error = "周次超出 1-" + Timetable.MAX_TOTAL_WEEKS)
            }
            listOf(number)
        } else {
            if (body.indexOf('-', dash + 1) >= 0) return CsvWeekParse(error = "周数范围格式不符: " + body)
            val start = body.substring(0, dash).toIntOrNull()
                ?: return CsvWeekParse(error = "周数起点不是数字: " + body)
            val end = body.substring(dash + 1).toIntOrNull()
                ?: return CsvWeekParse(error = "周数终点不是数字: " + body)
            if (start !in 1..Timetable.MAX_TOTAL_WEEKS || end !in 1..Timetable.MAX_TOTAL_WEEKS) {
                return CsvWeekParse(error = "周次超出 1-" + Timetable.MAX_TOTAL_WEEKS)
            }
            if (start > end) return CsvWeekParse(error = "周数起点大于终点: " + body)
            (start..end).toList()
        }
        val filtered = values.filter { week ->
            when {
                odd -> week % 2 != 0
                even -> week % 2 == 0
                else -> true
            }
        }
        if (filtered.isEmpty()) return CsvWeekParse(error = "单双周筛选后没有有效周次")
        return CsvWeekParse(weeks = filtered)
    }

    /* 全角数字与常见连字符转为半角,便于直接解析表格复制内容 */
    private fun translate(char: Char): Char = when (char) {
        in '０'..'９' -> '0' + (char - '０')
        '－' -> '-'
        else -> char
    }
}
