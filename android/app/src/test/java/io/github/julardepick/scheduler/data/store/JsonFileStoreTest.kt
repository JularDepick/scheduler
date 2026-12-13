package io.github.julardepick.scheduler.data.store

import io.github.julardepick.scheduler.data.migration.MigrationCodes
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/* 主文件读写: 原子写、损坏回退、备份轮转与加载结论 */
class JsonFileStoreTest {

    private lateinit var root: File
    private lateinit var layout: StorageLayout
    private var now: Long = 1_767_000_000_000L
    private lateinit var store: JsonFileStore

    @Before
    fun setUp() {
        root = Files.createTempDirectory("scheduler-store").toFile()
        layout = StorageLayout(root)
        now = 1_767_000_000_000L
        store = JsonFileStore(layout, clock = { now })
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun advanceDay() {
        now += DAY_MILLIS
    }

    private fun sample(name: String = "高等数学"): AppData {
        val timetable = Timetable(id = "tt-1", name = "2026 秋", startEpochDay = 20682, totalWeeks = 16)
        val course = Course(id = "c-1", timetableId = "tt-1", name = name, teacher = "张老师")
        val session = Session(
            id = "sn-1",
            courseId = "c-1",
            weekday = 1,
            startSection = 1,
            endSection = 2,
            weeks = WeekSet(1, 16, WeekParity.ALL),
            location = "A101",
        )
        val event = ScheduleEvent(
            id = "e-1",
            title = "交作业",
            epochDay = 20690,
            startMinute = 1200,
            endMinute = 1260,
            courseId = "c-1",
        )
        return AppData(
            activeTimetableId = "tt-1",
            timetables = listOf(timetable),
            courses = listOf(course),
            sessions = listOf(session),
            events = listOf(event),
        )
    }

    private fun legacyText(): String = javaClass.getResourceAsStream("/legacy/v0-app-data.json")!!
        .bufferedReader(Charsets.UTF_8)
        .use { it.readText() }

    @Test
    fun saveWritesAtomically() {
        runBlocking {
            val data = sample()
            assertEquals(SaveResult.Written, store.save(data))
            store.awaitIdle()
            assertTrue(layout.mainFile.isFile)
            assertFalse(layout.tempFile.exists())
            assertTrue(layout.mainFile.readText().contains("\"schemaVersion\": 1"))
            val loaded = store.load()
            assertTrue(loaded is LoadResult.Loaded)
            val result = loaded as LoadResult.Loaded
            assertEquals(data, result.data)
            assertTrue(result.diagnostics.isEmpty())
        }
    }

    @Test
    fun saveReplacesPreviousContent() {
        runBlocking {
            store.save(sample("v1"))
            store.awaitIdle()
            store.save(sample("v2"))
            store.awaitIdle()
            val loaded = store.load() as LoadResult.Loaded
            assertEquals("v2", loaded.data.courses.single().name)
        }
    }

    @Test
    fun failedWriteKeepsMainFile() {
        runBlocking {
            store.save(sample("v1"))
            store.awaitIdle()
            val before = layout.mainFile.readText()
            assertTrue(layout.tempFile.mkdir())
            val result = store.save(sample("v2"))
            assertTrue(result is SaveResult.Failed)
            assertEquals(before, layout.mainFile.readText())
            val loaded = store.load() as LoadResult.Loaded
            assertEquals("v1", loaded.data.courses.single().name)
        }
    }

    @Test
    fun corruptMainFallsBackToBackup() {
        runBlocking {
            store.save(sample("v1"))
            store.awaitIdle()
            advanceDay()
            store.save(sample("v2"))
            store.awaitIdle()
            assertEquals(1, BackupRotator(layout.backupDir).list().size)

            layout.mainFile.writeText("{ 这不是 JSON")
            val loaded = store.load()
            assertTrue(loaded is LoadResult.Recovered)
            val recovered = loaded as LoadResult.Recovered
            assertEquals("v1", recovered.data.courses.single().name)
            assertTrue(recovered.backupFile.isFile)
            assertNotNull(recovered.corruptFile)
            assertTrue(recovered.corruptFile!!.isFile)
            assertEquals("{ 这不是 JSON", layout.mainFile.readText())
            assertTrue(recovered.diagnostics.any { it.code == StoreCodes.RECOVERED })
        }
    }

    @Test
    fun backupRotationKeepsFiveCopies() {
        runBlocking {
            store.save(sample("v0"))
            store.awaitIdle()
            for (index in 1..7) {
                advanceDay()
                store.save(sample("v$index"))
                store.awaitIdle()
            }
            val files = BackupRotator(layout.backupDir).list()
            assertEquals(5, files.size)
            assertTrue(files.first().readText().contains("\"name\": \"v6\""))
            assertFalse(files.any { it.readText().contains("\"name\": \"v1\"") })
        }
    }

    @Test
    fun loadMissingFileReturnsMissing() {
        runBlocking {
            val loaded = store.load()
            assertTrue(loaded is LoadResult.Missing)
            assertNull((loaded as LoadResult.Missing).corruptFile)
        }
    }

    @Test
    fun higherSchemaVersionIsRejected() {
        runBlocking {
            assertTrue(layout.ensureDirectories())
            val text = "{\"schemaVersion\": 2, \"activeTimetableId\": \"tt-1\", \"timetables\": []}"
            layout.mainFile.writeText(text)
            val loaded = store.load()
            assertTrue(loaded is LoadResult.UnsupportedVersion)
            assertEquals(2, (loaded as LoadResult.UnsupportedVersion).version)
            assertEquals(text, layout.mainFile.readText())
            assertTrue(layout.corruptDir.listFiles().isNullOrEmpty())
        }
    }

    @Test
    fun legacyFileIsMigratedOnce() {
        runBlocking {
            assertTrue(layout.ensureDirectories())
            layout.mainFile.writeText(legacyText())
            val first = store.load()
            assertTrue(first is LoadResult.Migrated)
            val migrated = first as LoadResult.Migrated
            assertEquals(3, migrated.report.courseCount)
            assertEquals(4, migrated.report.sessionCount)
            assertTrue(migrated.report.backupFile!!.isFile)
            assertTrue(layout.mainFile.readText().contains("\"schemaVersion\": 1"))

            val second = store.load()
            assertTrue(second is LoadResult.Loaded)
            assertEquals(migrated.data, (second as LoadResult.Loaded).data)
        }
    }

    @Test
    fun migrationFailureKeepsOriginalFile() {
        runBlocking {
            assertTrue(layout.ensureDirectories())
            val legacy = legacyText()
            layout.mainFile.writeText(legacy)
            assertTrue(layout.tempFile.mkdir())
            val loaded = store.load()
            assertTrue(loaded is LoadResult.MigrationFailed)
            val failed = loaded as LoadResult.MigrationFailed
            assertTrue(failed.diagnostics.any { it.code == MigrationCodes.WRITE })
            assertEquals(legacy, layout.mainFile.readText())
            assertTrue(failed.backupFile!!.isFile)
        }
    }

    @Test
    fun concurrentSavesKeepOneCompleteState() {
        runBlocking {
            store.save(sample("seed"))
            store.awaitIdle()
            coroutineScope {
                (1..8).forEach { index ->
                    launch(Dispatchers.Default) { store.save(sample("c$index")) }
                }
            }
            store.awaitIdle()
            assertFalse(layout.tempFile.exists())
            val loaded = store.load() as LoadResult.Loaded
            assertFalse(loaded.data.courses.single().name == "seed")
        }
    }

    private companion object {
        const val DAY_MILLIS: Long = 86_400_000L
    }
}
