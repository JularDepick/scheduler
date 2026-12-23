package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/* 文本文件解码结论,文本为空表示文件不可用 */
data class TextPayload(
    val text: String?,
    val diagnostics: List<Diagnostic>,
)

/* 各组件共用的文本读取: 大小上限、UTF-8 解码与 BOM 去除 */
object CodecText {

    const val MAX_BYTES: Int = 4 * 1024 * 1024

    /* 按上限读取输入流,防止大文件在解码前耗尽内存 */
    fun readBytesLimited(stream: java.io.InputStream, limit: Int = MAX_BYTES): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = stream.read(chunk)
            if (read < 0) break
            val allowed = minOf(read, limit + 1 - total)
            if (allowed > 0) buffer.write(chunk, 0, allowed)
            total += read
            if (total > limit) break
        }
        return buffer.toByteArray()
    }

    fun decode(bytes: ByteArray): TextPayload {
        if (bytes.isEmpty()) return TextPayload(null, listOf(failure("文件为空")))
        if (bytes.size > MAX_BYTES) {
            return TextPayload(null, listOf(failure("文件超过 " + MAX_BYTES + " 字节上限")))
        }
        val utf8 = decodeStrict(bytes, StandardCharsets.UTF_8)
        if (utf8 != null) return payloadOf(utf8, emptyList())
        /* UTF-8 不合法时按 GB18030 重试,兼容 Windows 记事本保存的中文文件 */
        val legacy = decodeStrict(bytes, LEGACY_CHARSET)
        if (legacy != null) {
            return payloadOf(legacy, listOf(warning("文件不是 UTF-8 文本,已按 GB18030 解码")))
        }
        return TextPayload(null, listOf(failure("文件编码无法识别,请另存为 UTF-8 后重试")))
    }

    /* 识别阶段使用的宽松解码,不做校验 */
    fun sniff(bytes: ByteArray): String = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")

    private fun payloadOf(text: String, diagnostics: List<Diagnostic>): TextPayload {
        val body = text.removePrefix("\uFEFF")
        if (body.isBlank()) return TextPayload(null, listOf(failure("文件为空")))
        return TextPayload(body, diagnostics)
    }

    /* 严格解码,遇到非法字节返回空,不用替换字符静默消化 */
    private fun decodeStrict(bytes: ByteArray, charset: Charset): String? = runCatching {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()

    private fun failure(message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, ScheduleCodec.FILE_CODE, message, null)

    private fun warning(message: String): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, ScheduleCodec.FILE_CODE, message, null)

    /* 国内常见的历史编码,用于 UTF-8 解码失败后的回退 */
    private val LEGACY_CHARSET: Charset = Charset.forName("GB18030")
}
