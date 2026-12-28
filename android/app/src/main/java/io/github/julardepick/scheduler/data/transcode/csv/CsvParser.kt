package io.github.julardepick.scheduler.data.transcode.csv

/* 轻量 CSV 解析: 支持引号包裹、转义引号、引号内换行与逗号/分号/制表符分隔 */
object CsvParser {

    fun parse(text: String): CsvParseResult {
        val source = text.removePrefix("\uFEFF")
        if (source.isBlank()) return CsvParseResult(emptyList(), "CSV 内容为空")
        val delimiter = detectDelimiter(source)
        val records = mutableListOf<CsvRecord>()
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var index = 0
        var line = 1
        var recordLine = 1
        var inQuotes = false
        var quotedField = false

        fun finishField() {
            fields.add(field.toString())
            field.setLength(0)
            quotedField = false
        }

        fun finishRecord() {
            finishField()
            if (fields.any { it.isNotBlank() }) {
                records.add(CsvRecord(recordLine, fields.toList()))
            }
            fields.clear()
        }

        while (index < source.length) {
            val char = source[index]
            if (inQuotes) {
                when {
                    char == '"' && index + 1 < source.length && source[index + 1] == '"' -> {
                        field.append('"')
                        index += 2
                    }
                    char == '"' -> {
                        inQuotes = false
                        index++
                    }
                    char == '\r' -> {
                        field.append('\n')
                        if (index + 1 < source.length && source[index + 1] == '\n') {
                            index += 2
                        } else {
                            index++
                        }
                        line++
                    }
                    char == '\n' -> {
                        field.append('\n')
                        line++
                        index++
                    }
                    else -> {
                        field.append(char)
                        index++
                    }
                }
                continue
            }
            when {
                char == '"' && field.isEmpty() && !quotedField -> {
                    inQuotes = true
                    quotedField = true
                    index++
                }
                char == delimiter -> {
                    finishField()
                    index++
                }
                char == '\r' || char == '\n' -> {
                    finishRecord()
                    if (char == '\r' && index + 1 < source.length && source[index + 1] == '\n') {
                        index += 2
                    } else {
                        index++
                    }
                    line++
                    recordLine = line
                }
                else -> {
                    field.append(char)
                    index++
                }
            }
        }
        if (inQuotes) {
            return CsvParseResult(records, "第 " + recordLine + " 行的引号未闭合")
        }
        if (field.isNotEmpty() || fields.isNotEmpty() || quotedField) {
            finishRecord()
        }
        return CsvParseResult(records)
    }

    /* 按首个非空行的引号外分隔符计数选择分隔符,默认逗号 */
    private fun detectDelimiter(text: String): Char {
        var comma = 0
        var semicolon = 0
        var tab = 0
        var inQuotes = false
        var started = false
        for (char in text) {
            when {
                char == '"' -> {
                    inQuotes = !inQuotes
                    started = true
                }
                inQuotes -> started = true
                char == '\r' || char == '\n' -> if (started) break
                char == ',' -> {
                    comma++
                    started = true
                }
                char == ';' -> {
                    semicolon++
                    started = true
                }
                char == '\t' -> {
                    tab++
                    started = true
                }
                !char.isWhitespace() -> started = true
            }
        }
        return when {
            tab > comma && tab > semicolon -> '\t'
            semicolon > comma && semicolon > tab -> ';'
            else -> ','
        }
    }
}
