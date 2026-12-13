package io.github.julardepick.scheduler.data.export

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.portable.PortableCodec
import io.github.julardepick.scheduler.data.portable.PortableContent
import io.github.julardepick.scheduler.data.portable.PortableDocument
import io.github.julardepick.scheduler.data.portable.PortableGenerator
import io.github.julardepick.scheduler.data.portable.PortableMapper
import io.github.julardepick.scheduler.data.transcode.ExportNaming
import io.github.julardepick.scheduler.data.transcode.ScheduleSelection
import java.time.OffsetDateTime

/* 导出结果,文本交给界面层经文件选择器写入 */
data class ExportDocument(
    val fileName: String,
    val mimeType: String,
    val text: String,
    val exportedAt: String,
)

/* 私有 JSON 的信封组装与命名,由私有格式组件调用,不直接写文件系统 */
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
            fileName = fileName(ExportNaming.timetableName(data, timetableId), at),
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

    /* 内容区由导出范围与内部模型映射得到 */
    fun content(data: AppData, timetableId: String?): PortableContent =
        PortableMapper.toContent(ScheduleSelection.select(data, timetableId))

    /* 文件名 scheduler-<课表名>-<yyyyMMdd-HHmm>.scheduler.json */
    fun fileName(timetableName: String, at: OffsetDateTime): String =
        ExportNaming.fileName(timetableName, at, EXTENSION)

    /* 去掉非法字符与控制字符,空白折叠为连字符,截断到 24 个字符 */
    fun sanitize(raw: String): String = ExportNaming.sanitize(raw)

    companion object {
        const val MIME_TYPE: String = "application/json"
        const val DEFAULT_APP_NAME: String = "Scheduler"
        const val DEFAULT_APP_VERSION: String = "0.1.0"
        const val DEFAULT_PLATFORM: String = "android"

        private const val EXTENSION: String = "scheduler.json"
    }
}
