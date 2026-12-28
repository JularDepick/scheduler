package io.github.julardepick.scheduler.data.transcode.csv

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime

/* CSV 转码组件: 识别、配置日期映射、阻断错误与仅导入约束 */
class CsvScheduleCodecTest {

    private val today: LocalDate = LocalDate.of(2026, 3, 5)

    private fun bytesOf(text: String): ByteArray = text.toByteArray(StandardCharsets.UTF_8)

    @Test
    fun detectsByExtensionOrHeaderContent() {
        val codec = CsvScheduleCodec(today = { today })

        assertTrue(codec.detect(bytesOf("任意内容"), "课表.csv"))
        assertTrue(codec.detect(bytesOf("任意内容"), "课表.TSV"))
        assertTrue(codec.detect(bytesOf("课程名,星期,开始节\n高数,周一,1"), "note.txt"))
        assertFalse(codec.detect(bytesOf("hello world"), "note.txt"))
        assertFalse(codec.detect(ByteArray(0), "课表.csv"))
        assertTrue(codec.canImport)
        assertFalse(codec.canExport)
    }

    @Test
    fun readBuildsDraftUsingConfiguredToday() = runBlocking {
        val codec = CsvScheduleCodec(today = { today })
        val csv = "课程名,星期,开始节,结束节\n高数,周一,1,2"

        val read = codec.read(bytesOf(csv), "课表.csv")

        assertEquals(CsvScheduleCodec.ID, read.sourceId)
        assertEquals("CSV 模板", read.sourceLabel)
        assertFalse(read.blocking)
        val draft = read.draft
        assertNotNull(draft)
        val parsed = draft!!
        assertEquals(LocalDate.of(2026, 3, 2).toEpochDay(), parsed.timetables.single().startEpochDay)
        assertEquals(1, parsed.sessions.size)
    }

    @Test
    fun readBlocksWhenRequiredColumnMissing() = runBlocking {
        val codec = CsvScheduleCodec(today = { today })

        val read = codec.read(bytesOf("课程名,开始节\n高数,1"), null)

        assertTrue(read.blocking)
        assertNull(read.draft)
        assertTrue(
            read.diagnostics.any { it.code == CsvCodes.COLUMN && it.level == DiagnosticLevel.ERROR },
        )
    }

    @Test
    fun readBlocksOnUnclosedQuote() = runBlocking {
        val codec = CsvScheduleCodec(today = { today })

        val read = codec.read(bytesOf("课程名,星期\n\"高数,周一"), null)

        assertTrue(read.blocking)
        assertNull(read.draft)
        assertTrue(read.diagnostics.any { it.code == CsvCodes.FIELD && it.isBlocking })
    }

    @Test(expected = UnsupportedOperationException::class)
    fun writeIsUnsupported() {
        CsvScheduleCodec().write(AppData(), null, OffsetDateTime.now())
    }
}
