package io.github.julardepick.scheduler.data.share

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.WeekSet
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* 文本分享摘要: 内容判定、课表与课程信息展示 */
class ScheduleTextShareTest {

    private val timetable = Timetable(
        id = "tt-1",
        name = "春季学期",
        startEpochDay = 20454L,
        totalWeeks = 16,
    )

    private val data = AppData(
        activeTimetableId = timetable.id,
        timetables = listOf(timetable),
        courses = listOf(
            Course(
                id = "c1",
                timetableId = timetable.id,
                name = "高等数学",
                shortName = "高数",
                teacher = "张老师",
                note = "必选",
            ),
        ),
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

    @Test
    fun hasContentRequiresCoursesInSelectedScope() {
        assertTrue(ScheduleTextShare.hasContent(data, null))
        assertTrue(ScheduleTextShare.hasContent(data, timetable.id))
        assertFalse(ScheduleTextShare.hasContent(data, "tt-missing"))
        assertFalse(ScheduleTextShare.hasContent(AppData(), null))
    }

    @Test
    fun summaryListsTimetableCourseAndSessionDetails() {
        val summary = ScheduleTextShare.summary(data, null)

        assertTrue(summary.contains("春季学期"))
        assertTrue(summary.contains("高等数学 (高数)"))
        assertTrue(summary.contains("教师: 张老师"))
        assertTrue(summary.contains("周一 第1-2节"))
        assertTrue(summary.contains("1-16 周"))
        assertTrue(summary.contains("A101"))
        assertTrue(summary.contains("备注: 必选"))
    }

    @Test
    fun summaryWithoutTimetableSaysNoTimetable() {
        val summary = ScheduleTextShare.summary(AppData(), null)

        assertTrue(summary.contains("暂无课表"))
    }

    @Test
    fun passphraseMatchesDirectEncoding() {
        val expected = SchedulePassphrase.encode(data, timetable.id)

        assertTrue(ScheduleTextShare.passphrase(data, timetable.id) == expected)
    }
}
