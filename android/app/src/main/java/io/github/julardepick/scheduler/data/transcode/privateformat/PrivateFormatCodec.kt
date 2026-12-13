package io.github.julardepick.scheduler.data.transcode.privateformat

import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.portable.PortableCodec
import io.github.julardepick.scheduler.data.portable.PortableMapper
import io.github.julardepick.scheduler.data.transcode.CodecRead
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import java.time.OffsetDateTime

/* 私有 JSON 组件: 读取走信封解码,导出复用 ExportService 的组装与命名 */
class PrivateFormatCodec(private val exportService: ExportService) : ScheduleCodec {

    override val id: String = ID

    override val displayName: String = "私有 JSON"

    override val canImport: Boolean = true

    override val canExport: Boolean = true

    override val carriesSettings: Boolean = true

    override fun detect(bytes: ByteArray, fileName: String?): Boolean =
        bytes.isNotEmpty() && PortableCodec.looksLikeDocument(CodecText.sniff(bytes))

    override suspend fun read(bytes: ByteArray, fileName: String?): CodecRead {
        val payload = CodecText.decode(bytes)
        val text = payload.text
        if (text == null) return CodecRead(id, displayName, null, payload.diagnostics, true)
        val result = PortableCodec.decodeDocument(text)
        val diagnostics = payload.diagnostics + result.diagnostics
        val data = if (result.usable) result.content?.let(PortableMapper::toAppData) else null
        return CodecRead(id, displayName, data, diagnostics, data == null || diagnostics.any { it.isBlocking })
    }

    override fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite {
        val document = exportService.export(data, timetableId, at)
        return CodecWrite(document.fileName, document.mimeType, document.text)
    }

    companion object {
        const val ID: String = "portable"
    }
}
