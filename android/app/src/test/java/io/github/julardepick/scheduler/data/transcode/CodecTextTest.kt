package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/* 文本读取与严格解码的边界保护 */
class CodecTextTest {

    @Test
    fun readBytesLimitedStopsAtLimit() {
        val bytes = ByteArray(CodecText.MAX_BYTES + 1024) { 'a'.code.toByte() }
        val result = CodecText.readBytesLimited(ByteArrayInputStream(bytes))

        assertEquals(CodecText.MAX_BYTES + 1, result.size)
        assertTrue(CodecText.decode(result).diagnostics.any { it.level == DiagnosticLevel.ERROR })
    }

    @Test
    fun decodeRejectsInvalidBytes() {
        val payload = CodecText.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x80.toByte()))

        assertEquals(null, payload.text)
        assertTrue(payload.diagnostics.any { it.level == DiagnosticLevel.ERROR })
    }
}
