package io.github.julardepick.scheduler.data.export

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.portable.PortableCodec
import io.github.julardepick.scheduler.data.portable.PortableContent
import io.github.julardepick.scheduler.data.portable.PortableDocument
import io.github.julardepick.scheduler.data.portable.PortableGenerator
import io.github.julardepick.scheduler.data.portable.PortableMapper
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/* 导出结果,文本交给界面层经文件选择器写入 */
data class ExportDocument(
    val fileName: String,
    val mimeType: String,
    val text: String,
    val exportedAt: String,
)

/* 组装导出文档与文件名,不直接写文件系统 */
class ExportService(
    private val appName: String = DEFAULT_APP_NAME,
    private val appVersion: String = DEFAULT_APP_VERSION,
    private val platform: String = DEFAULT_PLATFORM,
    private val clock: () -> OffsetDateTime = { OffsetDateTime.now() },
) {

    /* 组装单个课表或全部课表的导出文档,标识为空时导出全部 */
    fun export(
        data: AppData,
        timetableId: String? = data.activeTimetableId.ifEmpty { null },
        at: OffsetDateTime = clock(),
    ): ExportDocument {
        val document = document(data, timetableId, at)
        return ExportDocument(
            fileName = fileName(nameOf(data, timetableId), at),
            mimeType = MIME_TYPE,
            text = PortableCodec.encode(document),
            exportedAt = document.exportedAt,
        )
    }

    /* 只组装信封文档,供测试与预览复用 */
    fun document(
        data: AppData,
        timetableId: String? = data.activeTimetableId.ifEmpty { null },
        at: OffsetDateTime = clock(),
    ): PortableDocument = PortableDocument(
        format = PortableCodec.FORMAT_NAME,
        formatVersion = PortableCodec.CURRENT_FORMAT_VERSION,
        generator = PortableGenerator(app = appName, appVersion = appVersion, platform = platform),
        exportedAt = PortableMapper.formatTimestamp(at),
        content = content(data, timetableId),
    )

    /* 只保留指定课表及其课程与课次,日程按引用过滤 */
    fun content(data: AppData, timetableId: String?): PortableContent {
        val tables = if (timetableId == null) data.timetables else data.timetables.filter { it.id == timetableId }
        val tableIds = tables.map { it.id }.toSet()
        val courses = data.courses.filter { it.timetableId in tableIds }
        val courseIds = courses.map { it.id }.toSet()
        val sessions = data.sessions.filter { it.courseId in courseIds }
        val events = data.events.filter { event ->
            val courseId = event.courseId
            courseId == null || courseIds.contains(courseId)
        }
        val selected = data.copy(
            timetables = tables,
            courses = courses,
            sessions = sessions,
            events = events,
        )
        return PortableMapper.toContent(selected)
    }

    /* 文件名 scheduler-<课表名>-<yyyyMMdd-HHmm>.scheduler.json */
    fun fileName(timetableName: String, at: OffsetDateTime): String =
        "scheduler-" + sanitize(timetableName) + "-" + FILE_STAMP.format(at) + ".scheduler.json"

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

    private fun nameOf(data: AppData, timetableId: String?): String {
        if (timetableId == null) return data.timetables.firstOrNull()?.name ?: FALLBACK_NAME
        return data.timetables.firstOrNull { it.id == timetableId }?.name ?: FALLBACK_NAME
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

    companion object {
        const val MIME_TYPE: String = "application/json"
        const val DEFAULT_APP_NAME: String = "Scheduler"
        const val DEFAULT_APP_VERSION: String = "0.1.0"
        const val DEFAULT_PLATFORM: String = "android"
        const val MAX_NAME_LENGTH: Int = 24
        const val FALLBACK_NAME: String = "timetable"

        private val ILLEGAL_CHARS: Set<Char> = setOf('*', '?', '"', '<', '>', '|', ':', '/', '\\')
        private val WHITESPACE_RUN: Regex = Regex("\\s+")
        private val FILE_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    }
}
