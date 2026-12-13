package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.transcode.CodecRead
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ExportNaming
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import java.time.OffsetDateTime

/* ICS 日历组件: 导入沿用 VCALENDAR 解析与映射,导出按周次规律生成事件 */
class IcsCodec : ScheduleCodec {

    override val id: String = ID

    override val displayName: String = "ICS 日历"

    override val canImport: Boolean = true

    override val canExport: Boolean = true

    override fun detect(bytes: ByteArray, fileName: String?): Boolean =
        bytes.isNotEmpty() && IcsParser.looksLike(CodecText.sniff(bytes))

    override suspend fun read(bytes: ByteArray, fileName: String?): CodecRead {
        val payload = CodecText.decode(bytes)
        val text = payload.text
        if (text == null) return CodecRead(id, displayName, null, payload.diagnostics, true)
        val document = IcsParser.parse(text)
        val diagnostics = payload.diagnostics.toMutableList()
        val data = if (document.usable) {
            IcsMapper.toDraft(document, diagnostics)
        } else {
            diagnostics += document.diagnostics
            null
        }
        return CodecRead(id, displayName, data, diagnostics, data == null || diagnostics.any { it.isBlocking })
    }

    override fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite = CodecWrite(
        fileName = ExportNaming.fileName(ExportNaming.timetableName(data, timetableId), at, IcsWriter.EXTENSION),
        mimeType = IcsWriter.MIME_TYPE,
        text = IcsWriter.write(data, timetableId, at),
    )

    companion object {
        const val ID: String = "ics"
    }
}
