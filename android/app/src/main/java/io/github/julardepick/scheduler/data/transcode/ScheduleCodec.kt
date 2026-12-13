package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic
import java.time.OffsetDateTime

/* 单个数据格式的转码组件,识别、读取与导出都只经由自身完成 */
interface ScheduleCodec {

    /* 组件标识,同时作为导入草稿的来源标识 */
    val id: String

    /* 界面展示名 */
    val displayName: String

    val canImport: Boolean

    val canExport: Boolean

    /* 草稿是否携带界面偏好,只承载课表数据的格式不携带 */
    val carriesSettings: Boolean get() = false

    /* 按内容与文件名判断是否属于本格式 */
    fun detect(bytes: ByteArray, fileName: String?): Boolean

    /* 解析为统一草稿,不写入任何数据 */
    suspend fun read(bytes: ByteArray, fileName: String?): CodecRead

    /* 组装导出文本与文件名,不直接写文件 */
    fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite

    companion object {
        /* 文件级诊断码,各组件共用 */
        const val FILE_CODE: String = "import.file"
    }
}

/* 读取结论: 来源标识与展示名、统一草稿、诊断与是否阻断 */
data class CodecRead(
    val sourceId: String,
    val sourceLabel: String,
    val draft: AppData?,
    val diagnostics: List<Diagnostic>,
    val blocking: Boolean,
)

/* 导出结论: 文件名、MIME 与文本 */
data class CodecWrite(
    val fileName: String,
    val mimeType: String,
    val text: String,
)
