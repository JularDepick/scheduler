package io.github.julardepick.scheduler.data.transcode

import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.transcode.ics.IcsCodec
import io.github.julardepick.scheduler.data.transcode.privateformat.PrivateFormatCodec
import io.github.julardepick.scheduler.data.transcode.wakeup.WakeupCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/* 注册表: 默认格式、可导入与可导出清单、识别顺序与移除组件后的行为 */
class CodecRegistryTest {

    private val registry = CodecRegistry(
        listOf(
            PrivateFormatCodec(ExportService()),
            IcsCodec(),
            WakeupCodec(),
        ),
    )

    @Test
    fun defaultIsTheFirstFullFormat() {
        assertEquals(PrivateFormatCodec.ID, registry.default.id)
        assertTrue(registry.default.canImport)
        assertTrue(registry.default.canExport)
    }

    @Test
    fun exportableSkipsImportOnlyFormat() {
        assertEquals(listOf(PrivateFormatCodec.ID, IcsCodec.ID), registry.exportable.map { it.id })
        assertEquals(
            listOf(PrivateFormatCodec.ID, IcsCodec.ID, WakeupCodec.ID),
            registry.importable.map { it.id },
        )
    }

    @Test
    fun detectPicksTheMatchingFormat() {
        assertEquals(
            PrivateFormatCodec.ID,
            registry.detect(resource("/portable/sample.scheduler.json"), "sample.scheduler.json")?.id,
        )
        assertEquals(IcsCodec.ID, registry.detect(resource("/ics/sample.ics"), "sample.ics")?.id)
        assertEquals(
            WakeupCodec.ID,
            registry.detect(resource("/wakeup/sample.wakeup_schedule"), "sample.wakeup_schedule")?.id,
        )
    }

    @Test
    fun detectFallsBackToFileNameForBackup() {
        val bytes = "not a backup".toByteArray(StandardCharsets.UTF_8)

        assertEquals(WakeupCodec.ID, registry.detect(bytes, "backup.wakeup_schedule")?.id)
    }

    @Test
    fun detectReturnsNullForUnknownContent() {
        val bytes = "hello world".toByteArray(StandardCharsets.UTF_8)

        assertNull(registry.detect(bytes, "note.txt"))
    }

    @Test
    fun removedFormatIsNoLongerRecognized() {
        val reduced = CodecRegistry(listOf(PrivateFormatCodec(ExportService()), WakeupCodec()))

        assertNull(reduced.detect(resource("/ics/sample.ics"), "sample.ics"))
        assertTrue(reduced.exportable.none { it.id == IcsCodec.ID })
    }

    @Test
    fun readsThroughTheDetectedCodec() = runBlocking {
        val codec = registry.detect(resource("/wakeup/sample.wakeup_schedule"), "sample.wakeup_schedule")

        assertNotNull(codec)
        val read = codec!!.read(resource("/wakeup/sample.wakeup_schedule"), "sample.wakeup_schedule")

        assertEquals(WakeupCodec.ID, read.sourceId)
        assertFalse(read.blocking)
        assertNotNull(read.draft)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyRegistryIsRejected() {
        CodecRegistry(emptyList())
    }

    private fun resource(path: String): ByteArray {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes() }
    }
}
