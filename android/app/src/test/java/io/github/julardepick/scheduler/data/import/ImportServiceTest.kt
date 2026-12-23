package io.github.julardepick.scheduler.data.import

import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.data.store.StorageLayout
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.data.transcode.ics.IcsCodec
import io.github.julardepick.scheduler.data.transcode.privateformat.PrivateFormatCodec
import io.github.julardepick.scheduler.data.transcode.wakeup.WakeupCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.StandardCharsets

/* 三种策略的计数、错误级诊断不写入、撤销与撤销失效 */
class ImportServiceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var repository: SchedulerRepository

    private lateinit var service: ImportService

    @Before
    fun setUp() = runBlocking {
        val store = JsonFileStore(StorageLayout(folder.newFolder("files")))
        repository = SchedulerRepository(store, CoroutineScope(Dispatchers.Unconfined))
        repository.load()
        service = ImportService(repository, registry())
    }

    @Test
    fun mergeAddsImportedDataWithNewIdentifiers() = runBlocking {
        val timetableId = repository.data.value.timetables.first().id
        repository.upsertCourse(Course(id = "c-import-1", timetableId = timetableId, name = "旧课程"))
        val draft = service.inspect(wakeupSample(), "sample.wakeup_schedule")

        assertEquals(WakeupCodec.ID, draft.sourceId)
        assertTrue(draft.usable)
        val preview = service.preview(draft, ImportStrategy.MERGE)
        assertTrue(preview.applicable)
        assertEquals(1, preview.counts.added.timetables)
        assertEquals(2, preview.counts.added.courses)
        assertEquals(3, preview.counts.added.sessions)

        val result = service.apply(preview)

        assertTrue(result.applied)
        val data = repository.data.value
        assertEquals(2, data.timetables.size)
        assertEquals(3, data.courses.size)
        assertEquals(3, data.sessions.size)
        assertNotEquals("c-import-1", data.courses.first { it.name == "数据结构" }.id)
        assertTrue(service.hasUndo())
    }

    @Test
    fun overwriteReplacesSameIdentifiers() = runBlocking {
        service.apply(service.preview(service.inspect(wakeupSample(), "sample.wakeup_schedule"), ImportStrategy.MERGE))

        val preview = service.preview(
            service.inspect(wakeupSample(), "sample.wakeup_schedule"),
            ImportStrategy.OVERWRITE,
        )

        assertTrue(preview.applicable)
        assertEquals(1, preview.counts.overwritten.timetables)
        assertEquals(2, preview.counts.overwritten.courses)
        assertEquals(3, preview.counts.overwritten.sessions)
        assertEquals(0, preview.counts.added.courses)

        service.apply(preview)

        val data = repository.data.value
        assertEquals(2, data.timetables.size)
        assertEquals(2, data.courses.size)
        assertEquals(3, data.sessions.size)
    }

    @Test
    fun replaceClearsExistingData() = runBlocking {
        val timetableId = repository.data.value.timetables.first().id
        repository.upsertCourse(Course(id = "c-keep", timetableId = timetableId, name = "旧课程"))
        val preview = service.preview(
            service.inspect(wakeupSample(), "sample.wakeup_schedule"),
            ImportStrategy.REPLACE,
        )

        assertTrue(preview.applicable)
        assertEquals(1, preview.counts.removed.timetables)
        assertEquals(1, preview.counts.removed.courses)
        assertTrue(preview.diagnostics.any { it.code == ImportService.CODE_REPLACE })

        service.apply(preview)

        val data = repository.data.value
        assertEquals(1, data.timetables.size)
        assertEquals(2, data.courses.size)
        assertTrue(data.courses.none { it.name == "旧课程" })
        assertTrue(data.events.isEmpty())
    }

    @Test
    fun replaceKeepsSettingsForScheduleOnlyFormat() = runBlocking {
        repository.updateSettings { it.copy(showWeekend = false) }
        repository.awaitIdle()

        service.apply(service.preview(service.inspect(wakeupSample(), "sample.wakeup_schedule"), ImportStrategy.REPLACE))

        assertFalse(repository.data.value.settings.showWeekend)
    }

    @Test
    fun replaceAppliesSettingsFromBackup() = runBlocking {
        repository.updateSettings { it.copy(showWeekend = false) }
        repository.awaitIdle()
        val draft = service.inspect(bytes(readResource("/portable/sample.scheduler.json")), "sample.scheduler.json")

        assertTrue(draft.carriesSettings)
        service.apply(service.preview(draft, ImportStrategy.REPLACE))

        assertTrue(repository.data.value.settings.showWeekend)
    }

    @Test
    fun blockingDraftIsNotApplied() = runBlocking {
        val before = repository.snapshot()
        val draft = service.inspect(wakeupBroken(), "broken.wakeup_schedule")

        assertFalse(draft.usable)
        assertTrue(draft.blocking.isNotEmpty())
        val preview = service.preview(draft, ImportStrategy.MERGE)
        assertFalse(preview.applicable)

        val result = service.apply(preview)

        assertFalse(result.applied)
        assertEquals(before, repository.snapshot())
        assertFalse(service.hasUndo())
    }

    @Test
    fun undoRestoresPreviousDataOnce() = runBlocking {
        val before = repository.snapshot()
        service.apply(service.preview(service.inspect(wakeupSample(), "sample.wakeup_schedule"), ImportStrategy.MERGE))
        assertTrue(service.hasUndo())

        assertTrue(service.undo())
        assertEquals(before, repository.snapshot())
        assertFalse(service.hasUndo())
        assertFalse(service.undo())
    }

    @Test
    fun laterWriteExpiresUndo() = runBlocking {
        service.apply(service.preview(service.inspect(wakeupSample(), "sample.wakeup_schedule"), ImportStrategy.MERGE))
        assertTrue(service.hasUndo())

        repository.updateSettings { it.copy(showWeekend = true) }
        repository.awaitIdle()

        assertFalse(service.hasUndo())
        assertFalse(service.undo())
    }

    @Test
    fun icsSourceIsIdentifiedAndMapped() = runBlocking {
        val draft = service.inspect(icsSample(), null)

        assertEquals(IcsCodec.ID, draft.sourceId)
        assertTrue(draft.usable)
        val data = draft.draftData!!
        assertEquals(1, data.timetables.size)
        assertEquals(16, data.timetables.first().totalWeeks)
        assertEquals(3, data.courses.size)
        assertEquals(3, data.sessions.size)
    }

    @Test
    fun portableSourceIsIdentified() = runBlocking {
        val draft = service.inspect(bytes(readResource("/portable/sample.scheduler.json")), "sample.scheduler.json")

        assertEquals(PrivateFormatCodec.ID, draft.sourceId)
        assertTrue(draft.usable)
        assertTrue(draft.blocking.isEmpty())
    }

    @Test
    fun unknownSourceIsBlocked() = runBlocking {
        val draft = service.inspect(bytes("hello world"), "note.txt")

        assertEquals(ImportService.UNKNOWN_SOURCE_ID, draft.sourceId)
        assertEquals(ImportService.UNKNOWN_SOURCE_LABEL, draft.sourceLabel)
        assertTrue(draft.blocking.isNotEmpty())
        assertNull(draft.draftData)
    }

    @Test
    fun mergeClearsEventsReferencingSkippedCourses() = runBlocking {
        val tableId = repository.data.value.timetables.first().id
        val incoming = io.github.julardepick.scheduler.data.model.AppData(
            timetables = emptyList(),
            courses = listOf(Course(id = "c-blank", timetableId = tableId, name = " ")),
            sessions = emptyList(),
            events = listOf(ScheduleEvent("e-1", "测验", 20000, courseId = "c-blank")),
            activeTimetableId = tableId,
        )
        val draft = ImportDraft("test", "测试", incoming, emptyList())
        val result = service.apply(service.preview(draft, ImportStrategy.MERGE))

        assertTrue(result.applied)
        assertNull(repository.snapshot().events.single().courseId)
    }

    @Test
    fun overwriteDropsSessionsAndEventLinksForBlankCourses() = runBlocking {
        val tableId = repository.data.value.timetables.first().id
        val incoming = io.github.julardepick.scheduler.data.model.AppData(
            timetables = listOf(Timetable(id = tableId, name = "课表", startEpochDay = 20000, totalWeeks = 16)),
            courses = listOf(Course(id = "c-blank", timetableId = tableId, name = " ")),
            sessions = listOf(Session("sn-1", "c-blank", 1, 1, 1, WeekSet(1, 16))),
            events = listOf(ScheduleEvent("e-1", "测验", 20000, courseId = "c-blank")),
            activeTimetableId = tableId,
        )
        val draft = ImportDraft("test", "测试", incoming, emptyList())
        val result = service.apply(service.preview(draft, ImportStrategy.OVERWRITE))

        assertTrue(result.applied)
        assertTrue(repository.snapshot().sessions.isEmpty())
        assertNull(repository.snapshot().events.single().courseId)
    }

    private fun registry(): CodecRegistry = CodecRegistry(
        listOf(
            PrivateFormatCodec(ExportService()),
            IcsCodec(),
            WakeupCodec(),
        ),
    )

    private fun wakeupSample(): ByteArray = bytes(readResource("/wakeup/sample.wakeup_schedule"))

    private fun wakeupBroken(): ByteArray = bytes(readResource("/wakeup/broken.wakeup_schedule"))

    private fun icsSample(): ByteArray = bytes(readResource("/ics/sample.ics"))

    private fun bytes(text: String): ByteArray = text.toByteArray(StandardCharsets.UTF_8)

    private fun readResource(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        requireNotNull(stream) { "缺少资源 " + path }
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }
}
