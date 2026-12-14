package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/* 私有格式的行压缩、往返一致、缺省省略与坏输入处理 */
class PortableCodecTest {

    @Test
    fun sampleResourceMatchesModelAndIsCanonical() {
        val sample = readResource("/portable/sample.scheduler.json")
        val decoded = PortableCodec.decodeDocument(sample)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
        val data = PortableMapper.toAppData(decoded.content!!)
        assertEquals(sampleData(), data)
        val document = PortableDocument(
            generator = PortableGenerator("Scheduler", "0.2.0", "android"),
            exportedAt = "2026-12-13 20:16:37+08:00",
            content = PortableMapper.toContent(data),
        )
        assertEquals(sample, PortableCodec.encode(document))
    }

    @Test
    fun exportServiceProducesTheSample() {
        val at = OffsetDateTime.of(2026, 12, 13, 20, 16, 37, 0, ZoneOffset.ofHours(8))
        val service = ExportService(appName = "Scheduler", appVersion = "0.2.0", platform = "android")
        val document = service.export(sampleData(), timetableId = "tt-1", at = at)
        assertEquals("scheduler-2026-秋-20261213-2016.scheduler.json", document.fileName)
        assertEquals("application/json", document.mimeType)
        assertEquals(readResource("/portable/sample.scheduler.json"), document.text)
    }

    @Test
    fun fileNameIsSanitized() {
        val service = ExportService()
        assertEquals("timetable", service.sanitize("   "))
        assertEquals("a-b-c", service.sanitize("a/b:c"))
        assertEquals("2026-秋", service.sanitize("2026  秋"))
        assertEquals("x".repeat(24), service.sanitize("x".repeat(40)))
    }

    @Test
    fun modelRoundTripsThroughText() {
        val data = sampleData().copy(
            sessions = listOf(
                Session(
                    id = "sn-1",
                    courseId = "c-10",
                    weekday = 2,
                    startSection = 1,
                    endSection = 1,
                    weeks = WeekSet(1, 15, WeekParity.ODD, listOf(16)),
                    location = "C303",
                    teacher = "王老师",
                    note = "带教具",
                    timeOverride = ClockRange(480, 575),
                ),
            ),
        )
        val text = PortableCodec.encodeContent(PortableMapper.toContent(data))
        val decoded = PortableCodec.decodeContent(text)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
        assertEquals(data, PortableMapper.toAppData(decoded.content!!))
    }

    @Test
    fun defaultsAreOmitted() {
        val text = PortableCodec.encodeContent(PortableMapper.toContent(sampleData()))
        assertFalse(text.contains("darkTheme"))
        assertFalse(text.contains("\"note\""))
        assertFalse(text.contains("\"done\""))
        assertFalse(text.contains("timeOverride"))
        assertFalse(text.contains("\"extra\""))
        assertFalse(text.contains("null"))
        assertTrue(
            text.contains(
                "\"settings\": {\"dynamicColor\":true,\"followSystemDark\":true," +
                    "\"showWeekend\":true,\"density\":\"STANDARD\"}",
            ),
        )
    }

    @Test
    fun reminderSettingsRoundTrip() {
        val data = sampleData().copy(
            settings = UserSettings(reminderEnabled = true, reminderLeadMinutes = 30),
        )

        val text = PortableCodec.encodeContent(PortableMapper.toContent(data))
        val decoded = PortableCodec.decodeContent(text)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
        val settings = PortableMapper.toAppData(decoded.content!!).settings
        assertTrue(settings.reminderEnabled)
        assertEquals(30, settings.reminderLeadMinutes)
    }

    @Test
    fun inlineObjectsOmitSpaceAfterColonAndExpandedMembersKeepOne() {
        val text = PortableCodec.encodeContent(PortableMapper.toContent(sampleData()))
        val lines = text.lines()
        assertTrue(lines.contains("  \"schemaVersion\": 1,"))
        assertTrue(lines.contains("  \"timetables\": ["))
        assertTrue(lines.contains("      \"sections\": ["))
        assertTrue(lines.contains("        {\"index\":1,\"start\":\"08:00\",\"end\":\"08:45\"},"))
        assertTrue(text.contains("\"weeks\":{\"start\":1,\"end\":16,\"parity\":\"ALL\"}"))
        assertFalse(text.contains("\"weeks\": {"))
        assertFalse(text.contains("\"parity\": \"ALL\""))
        assertTrue(text.lines().size > 10)
    }

    @Test
    fun objectArraysAlwaysExpand() {
        val text = PortableCodec.encodeContent(PortableMapper.toContent(sampleData()))
        assertFalse(text.contains("\"sections\": [{"))
        assertFalse(text.contains("\"courses\": [{"))
        assertFalse(text.contains("\"sessions\": [{"))
        assertFalse(text.contains("\"events\": [{"))
        assertTrue(text.contains("\"events\": [\n"))
    }

    @Test
    fun overlongSimpleValueExpands() {
        val note = "备注".repeat(90)
        val data = sampleData().copy(
            sessions = listOf(
                Session(
                    id = "sn-1",
                    courseId = "c-10",
                    weekday = 1,
                    startSection = 1,
                    endSection = 1,
                    weeks = WeekSet(1, 16),
                    note = note,
                ),
            ),
        )
        val text = PortableCodec.encodeContent(PortableMapper.toContent(data))
        assertTrue(text.contains("\"weekday\": 1"))
        val decoded = PortableCodec.decodeContent(text)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
        assertEquals(note, PortableMapper.toAppData(decoded.content!!).sessions.single().note)
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val text = "{\"schemaVersion\":1,\"activeTimetableId\":\"\",\"timetables\":[]," +
            "\"events\":[],\"settings\":{},\"future\":{\"a\":1}}"
        val decoded = PortableCodec.decodeContent(text)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
        assertTrue(PortableMapper.toAppData(decoded.content!!).timetables.isEmpty())
    }

    @Test
    fun brokenJsonIsReported() {
        val decoded = PortableCodec.decodeContent("{ not json ")
        assertNull(decoded.content)
        assertTrue(decoded.blocking.any { it.code == DiagnosticCodes.PORTABLE_ENVELOPE })
    }

    @Test
    fun envelopeMismatchIsReported() {
        val decoded = PortableCodec.decodeDocument(envelope("other", 1, 1))
        assertNull(decoded.content)
        assertTrue(decoded.blocking.any { it.code == DiagnosticCodes.PORTABLE_ENVELOPE })
    }

    @Test
    fun newerFormatVersionIsRejected() {
        val decoded = PortableCodec.decodeDocument(envelope("scheduler.schedule", 2, 1))
        assertNull(decoded.content)
        assertTrue(decoded.blocking.any { it.code == DiagnosticCodes.PORTABLE_VERSION })
    }

    @Test
    fun newerSchemaVersionIsRejected() {
        val decoded = PortableCodec.decodeDocument(envelope("scheduler.schedule", 1, 2))
        assertNull(decoded.content)
        assertTrue(decoded.blocking.any { it.code == DiagnosticCodes.PORTABLE_VERSION })
    }

    @Test
    fun wrongFieldTypeIsReported() {
        val decoded = PortableCodec.decodeContent("{\"schemaVersion\":\"1\",\"timetables\":[]}")
        assertNull(decoded.content)
        assertTrue(decoded.blocking.any { it.code == DiagnosticCodes.PORTABLE_ENVELOPE })
    }

    @Test
    fun binaryAndOversizeAreRejected() {
        val binary = PortableCodec.decodeContent(byteArrayOf(0, 1, 2))
        assertNull(binary.content)
        val oversize = PortableCodec.decodeContent(ByteArray(PortableCodec.MAX_BYTES + 1) { 'a'.code.toByte() })
        assertNull(oversize.content)
        assertTrue(oversize.blocking.any { it.message.contains("4 MiB") })
    }

    @Test
    fun bomIsTolerated() {
        val body = "{\"schemaVersion\":1,\"activeTimetableId\":\"\",\"timetables\":[]," +
            "\"events\":[],\"settings\":{}}"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            body.toByteArray(StandardCharsets.UTF_8)
        val decoded = PortableCodec.decodeContent(bytes)
        assertTrue(decoded.diagnostics.toString(), decoded.usable)
    }

    private fun envelope(format: String, formatVersion: Int, schemaVersion: Int): String =
        "{\"format\":\"" + format + "\",\"formatVersion\":" + formatVersion +
            ",\"generator\":{\"app\":\"Scheduler\",\"appVersion\":\"0.2.0\",\"platform\":\"android\"}," +
            "\"exportedAt\":\"2026-12-13 20:16:37+08:00\"," +
            "\"content\":{\"schemaVersion\":" + schemaVersion + ",\"activeTimetableId\":\"\"," +
            "\"timetables\":[],\"events\":[]}}"

    private fun sampleData(): AppData = AppData(
        schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
        activeTimetableId = "tt-1",
        timetables = listOf(
            Timetable(
                id = "tt-1",
                name = "2026 秋",
                startEpochDay = LocalDate.of(2026, 9, 7).toEpochDay(),
                totalWeeks = 16,
                sections = listOf(
                    SectionSlot(1, 480, 525),
                    SectionSlot(2, 535, 580),
                    SectionSlot(3, 600, 645),
                    SectionSlot(4, 655, 700),
                ),
            ),
        ),
        courses = listOf(
            Course(
                id = "c-10",
                timetableId = "tt-1",
                name = "高等数学",
                shortName = "高数",
                teacher = "张老师",
                colorKey = "blue",
            ),
        ),
        sessions = listOf(
            Session(
                id = "sn-10",
                courseId = "c-10",
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = WeekSet(1, 16, WeekParity.ALL),
                location = "A101",
            ),
            Session(
                id = "sn-11",
                courseId = "c-10",
                weekday = 3,
                startSection = 3,
                endSection = 4,
                weeks = WeekSet(2, 16, WeekParity.EVEN),
                location = "B203",
                teacher = "李老师",
            ),
        ),
        events = listOf(
            ScheduleEvent(
                id = "e-1",
                title = "交作业",
                epochDay = LocalDate.of(2026, 9, 10).toEpochDay(),
                startMinute = 1200,
                endMinute = 1260,
                courseId = "c-10",
            ),
        ),
        settings = UserSettings(),
    )

    private fun readResource(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }
}
