package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* 用真实导出文件校验 WakeUp 备份组件 */
class WakeupRealSampleTest {

    private fun bytes(name: String): ByteArray =
        javaClass.getResourceAsStream("/wakeup/$name")!!.readBytes()

    @Test
    fun realSampleImportsWithoutBlockingDiagnostics() = runBlocking {
        val read = WakeupCodec().read(bytes("real-sample.wakeup_schedule"), "real-sample.wakeup_schedule")

        assertNotNull(read.draft)
        assertFalse(read.blocking)
        assertTrue(read.diagnostics.none { it.level == DiagnosticLevel.ERROR })

        val data = read.draft!!
        assertEquals(1, data.timetables.size)
        assertTrue(data.courses.isNotEmpty())
        assertTrue(data.sessions.isNotEmpty())
        assertTrue(data.courses.all { it.id.isNotEmpty() && it.name.isNotEmpty() })
        assertTrue(data.sessions.all { it.weekday in 1..7 && it.endSection >= it.startSection })
        assertTrue(data.sessions.none { it.weeks.isEmpty() })
    }

    @Test
    fun flatArrayIsRejected() = runBlocking {
        val read = WakeupCodec().read(bytes("flat-array-invalid.json"), "flat-array-invalid.json")

        assertNull(read.draft)
        assertTrue(read.blocking)
    }
}