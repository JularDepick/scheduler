package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.AppData
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/* 导出文件的命名规则: scheduler-<课表名>-<yyyyMMdd-HHmm>.<扩展名> */
object ExportNaming {

    const val MAX_NAME_LENGTH: Int = 24

    const val FALLBACK_NAME: String = "timetable"

    private const val PREFIX: String = "scheduler"

    private val ILLEGAL_CHARS: Set<Char> = setOf('*', '?', '"', '<', '>', '|', ':', '/', '\\')

    private val WHITESPACE_RUN: Regex = Regex("\\s+")

    private val FILE_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun fileName(timetableName: String, at: OffsetDateTime, extension: String): String =
        PREFIX + "-" + sanitize(timetableName) + "-" + FILE_STAMP.format(at) + "." + extension

    /* 课表名取指定课表,标识为空或找不到时取首个课表 */
    fun timetableName(data: AppData, timetableId: String?): String {
        if (timetableId == null) return data.timetables.firstOrNull()?.name ?: FALLBACK_NAME
        return data.timetables.firstOrNull { it.id == timetableId }?.name ?: FALLBACK_NAME
    }

    /* 去掉非法字符与控制字符,空白折叠为连字符,截断到 24 个字符 */
    fun sanitize(raw: String): String {
        val builder = StringBuilder(raw.length)
        for (char in raw) {
            when {
                char.isISOControl() -> builder.append(' ')
                char in ILLEGAL_CHARS -> builder.append(' ')
                char.isWhitespace() -> builder.append(' ')
                else -> builder.append(char)
            }
        }
        val collapsed = builder.toString().trim().replace(WHITESPACE_RUN, "-")
        val trimmed = collapsed.trim('-')
        return takeCodePoints(trimmed, MAX_NAME_LENGTH).ifEmpty { FALLBACK_NAME }
    }

    private fun takeCodePoints(text: String, limit: Int): String {
        var index = 0
        var count = 0
        while (index < text.length && count < limit) {
            val codePoint = text.codePointAt(index)
            index += if (codePoint >= 0x10000) 2 else 1
            count++
        }
        return text.substring(0, index)
    }
}
