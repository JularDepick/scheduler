package io.github.julardepick.scheduler.data.transcode.passphrase

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.share.SchedulePassphrase
import io.github.julardepick.scheduler.data.transcode.CodecRead
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import java.time.OffsetDateTime

/* 文本口令组件: 只支持导入,识别与解析都交给口令编解码 */
class PassphraseCodec : ScheduleCodec {

    override val id: String = ID

    override val displayName: String = "文本口令"

    override val canImport: Boolean = true

    override val canExport: Boolean = false

    override fun detect(bytes: ByteArray, fileName: String?): Boolean {
        if (bytes.isEmpty()) return false
        return SchedulePassphrase.containsToken(CodecText.sniff(bytes))
    }

    override suspend fun read(bytes: ByteArray, fileName: String?): CodecRead {
        val payload = CodecText.decode(bytes)
        val text = payload.text
        if (text == null) return CodecRead(id, displayName, null, payload.diagnostics, true)
        val result = SchedulePassphrase.decode(text)
        val diagnostics = payload.diagnostics + result.diagnostics
        val data = result.data?.takeUnless { diagnostics.any { it.isBlocking } }
        return CodecRead(id, displayName, data, diagnostics, data == null || diagnostics.any { it.isBlocking })
    }

    override fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite =
        throw UnsupportedOperationException("文本口令不支持导出文件")

    companion object {
        const val ID: String = "passphrase"
    }
}
