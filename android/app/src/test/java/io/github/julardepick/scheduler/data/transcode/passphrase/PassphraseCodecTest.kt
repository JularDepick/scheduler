package io.github.julardepick.scheduler.data.transcode.passphrase

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.share.SchedulePassphrase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.OffsetDateTime

/* 文本口令组件: 识别、草稿读取与校验失败阻断 */
class PassphraseCodecTest {

    private val data = AppData(
        activeTimetableId = "tt-1",
        timetables = listOf(Timetable("tt-1", "春季学期", 20454L, totalWeeks = 16)),
        courses = listOf(Course("c1", "tt-1", "高等数学", shortName = "高数")),
        sessions = listOf(
            Session(
                id = "sn-1",
                courseId = "c1",
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = WeekSet(1, 16),
                location = "A101",
            ),
        ),
    )

    private fun bytesOf(text: String): ByteArray = text.toByteArray(StandardCharsets.UTF_8)

    @Test
    fun detectsTokenInsideSurroundingText() {
        val codec = PassphraseCodec()
        val token = SchedulePassphrase.encode(data, null)

        assertTrue(codec.detect(bytesOf("课表口令 " + token), null))
        assertFalse(codec.detect(bytesOf("hello"), null))
        assertFalse(codec.detect(ByteArray(0), null))
        assertTrue(codec.canImport)
        assertFalse(codec.canExport)
    }

    @Test
    fun readReturnsDraftWithoutBlocking() = runBlocking {
        val codec = PassphraseCodec()
        val input = bytesOf(SchedulePassphrase.encode(data, null))

        val read = codec.read(input, null)

        assertEquals(PassphraseCodec.ID, read.sourceId)
        assertFalse(read.blocking)
        assertNotNull(read.draft)
        assertEquals(listOf("tt-1"), read.draft!!.timetables.map { it.id })
        assertEquals(listOf("c1"), read.draft!!.courses.map { it.id })
        assertEquals(listOf("sn-1"), read.draft!!.sessions.map { it.id })
    }

    @Test
    fun readBlocksWhenChecksumFails() = runBlocking {
        val codec = PassphraseCodec()
        val token = SchedulePassphrase.encode(data, null)
        val parts = token.split(':', limit = 3)
        val changed = if (parts[1].last() == '0') '1' else '0'
        val corrupted = parts[0] + ":" + parts[1].dropLast(1) + changed + ":" + parts[2]

        val read = codec.read(bytesOf(corrupted), null)

        assertTrue(read.blocking)
        assertNull(read.draft)
        assertTrue(read.diagnostics.any { it.code == SchedulePassphrase.CODE_CHECKSUM })
    }

    @Test(expected = UnsupportedOperationException::class)
    fun writeIsUnsupported() {
        PassphraseCodec().write(data, null, OffsetDateTime.now())
    }
}
