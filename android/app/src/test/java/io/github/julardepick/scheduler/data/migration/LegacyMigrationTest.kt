package io.github.julardepick.scheduler.data.migration

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.store.BackupRotator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/* 旧单层结构的迁移: 分组、标识映射、日程重写、守恒校验与幂等 */
class LegacyMigrationTest {

    private lateinit var root: File
    private lateinit var backupDir: File
    private lateinit var migration: LegacyMigration
    private val written = mutableListOf<AppData>()

    @Before
    fun setUp() {
        root = Files.createTempDirectory("scheduler-migration").toFile()
        backupDir = File(root, "backup")
        migration = LegacyMigration(BackupRotator(backupDir))
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun sample(): String = javaClass.getResourceAsStream("/legacy/v0-app-data.json")!!
        .bufferedReader(Charsets.UTF_8)
        .use { it.readText() }

    private fun migrate(text: String = sample(), sourceFile: File? = null): MigrationOutcome.Success {
        written.clear()
        val outcome = migration.migrate(text, sourceFile) { data ->
            written += data
            true
        }
        assertTrue("迁移应成功,实际为 $outcome", outcome is MigrationOutcome.Success)
        return outcome as MigrationOutcome.Success
    }

    @Test
    fun groupsByNormalizedNameAndTeacher() {
        val data = migrate().data
        assertEquals(3, data.courses.size)
        assertEquals(listOf("legacy-a", "legacy-c", "legacy-d"), data.courses.map { it.id })
        assertEquals(listOf("高等数学", "高等数学", "大学英语"), data.courses.map { it.name })
        assertEquals(listOf("张老师", "李老师", "王老师"), data.courses.map { it.teacher })
        assertEquals("带习题课", data.courses[0].note)
        assertEquals("", data.courses[1].note)
        assertTrue(data.courses.all { it.timetableId == "tt-1" })
    }

    @Test
    fun mapsLegacyColorIndexToColorKey() {
        val data = migrate().data
        assertEquals(CourseColorKey.BLUE, data.courses[0].colorKey)
        assertEquals(CourseColorKey.PURPLE, data.courses[1].colorKey)
        assertEquals(CourseColorKey.GREEN, data.courses[2].colorKey)
    }

    @Test
    fun buildsSingleTimetable() {
        val data = migrate().data
        val timetable = data.timetables.single()
        assertEquals("tt-1", timetable.id)
        assertEquals("2026 秋", timetable.name)
        assertEquals(20682L, timetable.startEpochDay)
        assertEquals(16, timetable.totalWeeks)
        assertEquals(12, timetable.sections.size)
        assertEquals(1, timetable.sections.first().index)
        assertEquals(12, timetable.sections.last().index)
        assertEquals(480, timetable.sections.first().startMinute)
        assertEquals(1350, timetable.sections.last().endMinute)
        assertEquals("tt-1", data.activeTimetableId)
        assertEquals(AppData.CURRENT_SCHEMA_VERSION, data.schemaVersion)
    }

    @Test
    fun createsSessionsWithStableIds() {
        val data = migrate().data
        val sessions = data.sessions
        assertEquals(4, sessions.size)
        assertEquals(
            listOf("sn-legacy-a", "sn-legacy-b", "sn-legacy-c", "sn-legacy-d"),
            sessions.map { it.id },
        )
        assertEquals(listOf("legacy-a", "legacy-a", "legacy-c", "legacy-d"), sessions.map { it.courseId })
        val odd = sessions.first { it.id == "sn-legacy-b" }
        assertEquals(3, odd.weekday)
        assertEquals(1, odd.startSection)
        assertEquals(2, odd.endSection)
        assertEquals("A101", odd.location)
        assertEquals(WeekSet(1, 15, WeekParity.ODD), odd.weeks)
        val even = sessions.first { it.id == "sn-legacy-c" }
        assertEquals(5, even.weekday)
        assertEquals(WeekSet(2, 16, WeekParity.EVEN), even.weeks)
        assertTrue(sessions.all { it.teacher.isEmpty() && it.note.isEmpty() && it.timeOverride == null })
    }

    @Test
    fun deduplicatesIdenticalSessions() {
        val report = migrate().report
        assertEquals(1, report.deduplicatedSessionCount)
        assertEquals(4, report.sessionCount)
        assertEquals(5, report.sessionCount + report.deduplicatedSessionCount)
    }

    @Test
    fun rewritesEventCourseIds() {
        val data = migrate().data
        val events = data.events
        assertEquals(listOf("ev-1", "ev-2", "ev-3"), events.map { it.id })
        assertEquals("legacy-a", events[0].courseId)
        assertEquals("legacy-d", events[1].courseId)
        assertNull(events[2].courseId)
        assertEquals(1200, events[0].startMinute)
        assertNull(events[1].startMinute)
        assertTrue(events[1].done)
    }

    @Test
    fun reportsConservationCounts() {
        val result = migrate()
        val report = result.report
        assertEquals(1, report.timetableCount)
        assertEquals(3, report.courseCount)
        assertEquals(result.data.courses.size, report.courseCount)
        assertEquals(result.data.sessions.size, report.sessionCount)
        assertEquals(result.data.events.size, report.eventCount)
        assertEquals(1, report.clearedEventLinkCount)
        assertNotNull(report.backupFile)
        assertTrue(report.backupFile!!.isFile)
        assertTrue(report.backupFile!!.name.contains(".0-"))
        assertEquals(1, written.size)
        assertEquals(result.data, written.first())
    }

    @Test
    fun migrationIsIdempotent() {
        val first = migrate()
        val second = migrate()
        assertEquals(first.data, second.data)
    }

    @Test
    fun backsUpOriginalFileBeforeWrite() {
        val source = File(root, "scheduler-data.json")
        source.writeText(sample())
        val result = migrate(sourceFile = source)
        val backup = result.report.backupFile!!
        assertTrue(backup.isFile)
        assertEquals(sample(), backup.readText())
        assertEquals(sample(), source.readText())
    }

    @Test
    fun failedWriteIsReportedAsFailure() {
        written.clear()
        val outcome = migration.migrate(sample(), null) { data ->
            written += data
            false
        }
        assertTrue(outcome is MigrationOutcome.Failure)
        val failure = outcome as MigrationOutcome.Failure
        assertTrue(failure.diagnostics.any { it.code == MigrationCodes.WRITE })
        assertTrue(failure.diagnostics.any { it.level == DiagnosticLevel.ERROR })
    }

    @Test
    fun clampsOutOfRangeFields() {
        val legacy = """
            {
              "term": {"name": "", "startEpochDay": 20682, "totalWeeks": 40, "sections": []},
              "courses": [
                {
                  "id": "x1",
                  "name": "物理",
                  "teacher": "赵老师",
                  "weekday": 9,
                  "startSection": 3,
                  "endSection": 1,
                  "weeks": {"start": 1, "end": 50, "parity": "ALL"},
                  "colorIndex": -1
                }
              ],
              "events": []
            }
        """.trimIndent()
        val result = migrate(legacy)
        val timetable = result.data.timetables.single()
        assertEquals("默认课表", timetable.name)
        assertEquals(30, timetable.totalWeeks)
        assertEquals(12, timetable.sections.size)
        val session = result.data.sessions.single()
        assertEquals(7, session.weekday)
        assertEquals(3, session.startSection)
        assertEquals(3, session.endSection)
        assertEquals(WeekSet(1, 30, WeekParity.ALL), session.weeks)
        assertEquals(CourseColorKey.BROWN, result.data.courses.single().colorKey)
        assertTrue(result.report.diagnostics.any { it.code == MigrationCodes.WEEKS })
        assertTrue(result.report.diagnostics.any { it.code == MigrationCodes.SECTIONS })
    }

    @Test
    fun emptyLegacyDataKeepsBackupAndEmptyCollections() {
        val legacy = """{"term": {"name": "空", "startEpochDay": 20682, "totalWeeks": 20}}"""
        val result = migrate(legacy)
        assertEquals(1, result.data.timetables.size)
        assertTrue(result.data.courses.isEmpty())
        assertTrue(result.data.sessions.isEmpty())
        assertTrue(result.data.events.isEmpty())
        assertNotNull(result.report.backupFile)
    }
}
