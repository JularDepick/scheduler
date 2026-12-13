package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* 结构、引用、取值与版本校验的诊断断言 */
class PortableValidatorTest {

    @Test
    fun validContentHasNoDiagnostics() {
        assertTrue(PortableValidator.validateContent(validContent()).isEmpty())
    }

    @Test
    fun danglingActiveTimetableIsReferenceError() {
        val content = validContent().copy(activeTimetableId = "tt-9")
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_REFERENCE))
    }

    @Test
    fun danglingEventCourseIsReferenceError() {
        val content = validContent().copy(
            events = listOf(event().copy(courseId = "c-9")),
        )
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_REFERENCE))
    }

    @Test
    fun duplicateIdentifiersAreReported() {
        val duplicatedCourse = validContent().copy(
            timetables = listOf(
                timetable().copy(courses = listOf(course(), course().copy(id = "c-1"))),
            ),
        )
        assertTrue(codes(duplicatedCourse).contains(DiagnosticCodes.PORTABLE_DUPLICATE))
        val duplicatedSession = validContent().copy(
            timetables = listOf(
                timetable().copy(
                    courses = listOf(course().copy(sessions = listOf(session(), session()))),
                ),
            ),
        )
        assertTrue(codes(duplicatedSession).contains(DiagnosticCodes.PORTABLE_DUPLICATE))
        val duplicatedEvent = validContent().copy(events = listOf(event(), event()))
        assertTrue(codes(duplicatedEvent).contains(DiagnosticCodes.PORTABLE_DUPLICATE))
        val duplicatedTable = validContent().copy(timetables = listOf(timetable(), timetable()))
        assertTrue(codes(duplicatedTable).contains(DiagnosticCodes.PORTABLE_DUPLICATE))
    }

    @Test
    fun weekOutOfRangeIsRangeError() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(
                    courses = listOf(course().copy(sessions = listOf(session().copy(weeks = weeks(1, 20))))),
                ),
            ),
        )
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun emptyWeekSetIsRangeError() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(
                    courses = listOf(
                        course().copy(sessions = listOf(session().copy(weeks = weeks(2, 2).copy(parity = "ODD")))),
                    ),
                ),
            ),
        )
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun extraWeekInsideRangeIsRangeError() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(
                    courses = listOf(
                        course().copy(
                            sessions = listOf(session().copy(weeks = weeks(1, 16).copy(extra = listOf(5)))),
                        ),
                    ),
                ),
            ),
        )
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun weekdayAndSectionOutOfRangeAreRangeErrors() {
        assertTrue(codesWith(session().copy(weekday = 8)).contains(DiagnosticCodes.PORTABLE_RANGE))
        assertTrue(codesWith(session().copy(startSection = 0)).contains(DiagnosticCodes.PORTABLE_RANGE))
        assertTrue(codesWith(session().copy(endSection = 9)).contains(DiagnosticCodes.PORTABLE_RANGE))
        assertTrue(codesWith(session().copy(endSection = 1, startSection = 2)).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun sectionTableRangeAndContinuityAreChecked() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(sections = listOf(PortableSection(1, "08:45", "08:00"), PortableSection(3, "09:00", "09:45"))),
            ),
        )
        val found = codes(content)
        assertTrue(found.contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun timeOverrideRangeIsChecked() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(
                    courses = listOf(
                        course().copy(
                            sessions = listOf(
                                session().copy(timeOverride = PortableClockRange("10:00", "10:00")),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun badDateAndBadClockAreStructureErrors() {
        val badDate = validContent().copy(
            timetables = listOf(timetable().copy(startDate = "2026/09/07")),
        )
        assertTrue(codes(badDate).contains(DiagnosticCodes.PORTABLE_ENVELOPE))
        val badClock = validContent().copy(
            timetables = listOf(
                timetable().copy(sections = listOf(PortableSection(1, "8:00", "08:45"))),
            ),
        )
        assertTrue(codes(badClock).contains(DiagnosticCodes.PORTABLE_ENVELOPE))
    }

    @Test
    fun totalWeeksOutOfRangeIsRangeError() {
        val content = validContent().copy(timetables = listOf(timetable().copy(totalWeeks = 40)))
        assertTrue(codes(content).contains(DiagnosticCodes.PORTABLE_RANGE))
    }

    @Test
    fun unknownColorAndDensityAreInformational() {
        val content = validContent().copy(
            timetables = listOf(
                timetable().copy(courses = listOf(course().copy(colorKey = "cyan"))),
            ),
            settings = PortableSettings(density = "WIDE"),
        )
        val found = PortableValidator.validateContent(content)
        assertEquals(2, found.count { it.code == DiagnosticCodes.PORTABLE_UNKNOWN })
        assertTrue(found.all { it.level == DiagnosticLevel.INFO })
    }

    @Test
    fun versionAboveSupportIsRejected() {
        assertTrue(PortableValidator.validateVersion(2, 1).any { it.code == DiagnosticCodes.PORTABLE_VERSION })
        assertTrue(PortableValidator.validateVersion(1, 2).any { it.code == DiagnosticCodes.PORTABLE_VERSION })
        assertTrue(PortableValidator.validateVersion(1, 1).isEmpty())
    }

    private fun codes(content: PortableContent): List<String> =
        PortableValidator.validateContent(content).map(Diagnostic::code)

    private fun codesWith(session: PortableSession): List<String> = codes(
        validContent().copy(
            timetables = listOf(timetable().copy(courses = listOf(course().copy(sessions = listOf(session))))),
        ),
    )

    private fun validContent(): PortableContent = PortableContent(
        schemaVersion = PortableCodec.CURRENT_SCHEMA_VERSION,
        activeTimetableId = "tt-1",
        timetables = listOf(timetable()),
        events = listOf(event()),
        settings = PortableSettings(density = "STANDARD"),
    )

    private fun timetable(): PortableTimetable = PortableTimetable(
        id = "tt-1",
        name = "2026 秋",
        startDate = "2026-09-07",
        totalWeeks = 16,
        sections = listOf(
            PortableSection(1, "08:00", "08:45"),
            PortableSection(2, "08:55", "09:40"),
        ),
        courses = listOf(course()),
    )

    private fun course(): PortableCourse = PortableCourse(
        id = "c-1",
        name = "高等数学",
        shortName = "高数",
        teacher = "张老师",
        colorKey = "blue",
        sessions = listOf(session()),
    )

    private fun session(): PortableSession = PortableSession(
        id = "sn-1",
        weekday = 1,
        startSection = 1,
        endSection = 2,
        weeks = weeks(1, 16),
        location = "A101",
    )

    private fun weeks(start: Int, end: Int): PortableWeeks = PortableWeeks(start = start, end = end, parity = "ALL")

    private fun event(): PortableEvent = PortableEvent(
        id = "e-1",
        title = "交作业",
        date = "2026-09-10",
        start = "20:00",
        end = "21:00",
        courseId = "c-1",
    )
}
