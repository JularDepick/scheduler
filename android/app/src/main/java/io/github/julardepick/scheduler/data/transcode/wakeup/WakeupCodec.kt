package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.transcode.CodecRead
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import java.time.LocalDate
import java.time.OffsetDateTime

/* WakeUp 备份组件: 只支持导入,识别按扩展名与五段 JSON 形状 */
class WakeupCodec(private val today: () -> LocalDate = { LocalDate.now() }) : ScheduleCodec {

    override val id: String = ID

    override val displayName: String = "WakeUp 备份"

    override val canImport: Boolean = true

    override val canExport: Boolean = false

    override fun detect(bytes: ByteArray, fileName: String?): Boolean {
        if (bytes.isEmpty()) return false
        val name = fileName?.lowercase().orEmpty()
        return name.endsWith(EXTENSION) || WakeupParser.looksLike(CodecText.sniff(bytes))
    }

    override suspend fun read(bytes: ByteArray, fileName: String?): CodecRead {
        val payload = CodecText.decode(bytes)
        val text = payload.text
        if (text == null) return CodecRead(id, displayName, null, payload.diagnostics, true)
        val document = WakeupParser.parse(text)
        val diagnostics = payload.diagnostics.toMutableList()
        val data = if (document.usable) {
            WakeupMapper.toDraft(document, today(), diagnostics)
        } else {
            diagnostics += document.diagnostics
            null
        }
        return CodecRead(id, displayName, data, diagnostics, data == null || diagnostics.any { it.isBlocking })
    }

    override fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite =
        throw UnsupportedOperationException("WakeUp 备份不支持导出")

    companion object {
        const val ID: String = "wakeup"

        const val EXTENSION: String = ".wakeup_schedule"
    }
}
