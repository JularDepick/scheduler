package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import java.nio.charset.StandardCharsets

/* 文本文件解码结论,文本为空表示文件不可用 */
data class TextPayload(
    val text: String?,
    val diagnostics: List<Diagnostic>,
)

/* 各组件共用的文本读取: 大小上限、UTF-8 解码与 BOM 去除 */
object CodecText {

    const val MAX_BYTES: Int = 4 * 1024 * 1024

    fun decode(bytes: ByteArray): TextPayload {
        if (bytes.isEmpty()) return TextPayload(null, listOf(failure("文件为空")))
        if (bytes.size > MAX_BYTES) {
            return TextPayload(null, listOf(failure("文件超过 " + MAX_BYTES + " 字节上限")))
        }
        val text = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")
        if (text.isBlank()) return TextPayload(null, listOf(failure("文件为空")))
        return TextPayload(text, emptyList())
    }

    /* 识别阶段使用的宽松解码,不做校验 */
    fun sniff(bytes: ByteArray): String = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")

    private fun failure(message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, ScheduleCodec.FILE_CODE, message, null)
}
