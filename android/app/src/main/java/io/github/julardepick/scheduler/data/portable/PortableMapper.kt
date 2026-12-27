package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.model.AdjustmentKind
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.SessionAdjustment
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.defaultSections
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/* 内部模型与便携 DTO 的双向映射,吸收日期、时刻与枚举的表示差异 */
object PortableMapper {

    private val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssXXX")

    /* 内部模型转为内容区,课程按课表分组,课次按课程分组 */
    fun toContent(data: AppData): PortableContent {
        val coursesByTable = data.courses.groupBy { it.timetableId }
        val sessionsByCourse = data.sessions.groupBy { it.courseId }
        return PortableContent(
            schemaVersion = data.schemaVersion,
            activeTimetableId = data.activeTimetableId,
            timetables = data.timetables.map { timetable ->
                PortableTimetable(
                    id = timetable.id,
                    name = timetable.name,
                    startDate = formatDate(timetable.startEpochDay),
                    totalWeeks = timetable.totalWeeks,
                    sections = timetable.sections.map(::toSectionDto),
                    courses = coursesByTable[timetable.id].orEmpty().map { course ->
                        toCourseDto(course, sessionsByCourse[course.id].orEmpty())
                    },
                )
            },
            events = data.events.map(::toEventDto),
            settings = toSettingsDto(data.settings),
            adjustments = data.adjustments.mapNotNull(::toAdjustmentDto),
        )
    }

    /* 日期级覆盖转 DTO,缺少有效课次或日期的记录不写出 */
    private fun toAdjustmentDto(adjustment: SessionAdjustment): PortableAdjustment? {
        if (adjustment.sessionId.isEmpty()) return null
        if (adjustment.kind == AdjustmentKind.RESCHEDULE && adjustment.targetEpochDay == null) return null
        return PortableAdjustment(
            id = adjustment.id,
            sessionId = adjustment.sessionId,
            originalDate = formatDate(adjustment.originalEpochDay),
            kind = adjustment.kind.name,
            targetDate = adjustment.targetEpochDay?.let(::formatDate),
            targetStartSection = adjustment.targetStartSection,
            targetEndSection = adjustment.targetEndSection,
            targetStart = adjustment.targetStartMinute?.let(::formatClock),
            targetEnd = adjustment.targetEndMinute?.let(::formatClock),
            note = adjustment.note,
        )
    }

    /* DTO 转日期级覆盖,无法解析的字段按缺省值收敛 */
    private fun toAdjustment(dto: PortableAdjustment, sessionIds: Set<String>): SessionAdjustment? {
        if (dto.id.isEmpty() || dto.sessionId !in sessionIds) return null
        val original = parseDate(dto.originalDate) ?: return null
        val kind = AdjustmentKind.values().firstOrNull { it.name == dto.kind } ?: AdjustmentKind.CANCEL
        val target = dto.targetDate?.let(::parseDate)
        if (kind == AdjustmentKind.RESCHEDULE && target == null) return null
        return SessionAdjustment(
            id = dto.id,
            sessionId = dto.sessionId,
            originalEpochDay = original,
            kind = kind,
            targetEpochDay = target,
            targetStartSection = dto.targetStartSection?.takeIf { it >= 1 },
            targetEndSection = dto.targetEndSection?.takeIf { it >= 1 },
            targetStartMinute = dto.targetStart?.let(::parseClock),
            targetEndMinute = dto.targetEnd?.let(::parseClock),
            note = dto.note,
        )
    }

    /* 内容区转为内部模型,所属标识由层级回填 */
    fun toAppData(content: PortableContent): AppData {
        val courses = mutableListOf<Course>()
        val sessions = mutableListOf<Session>()
        content.timetables.forEach { table ->
            table.courses.forEach { course ->
                courses += toCourse(course, table.id)
                course.sessions.forEach { session -> sessions += toSession(session, course.id) }
            }
        }
        val schemaVersion = if (content.schemaVersion in 1..AppData.CURRENT_SCHEMA_VERSION) {
            content.schemaVersion
        } else {
            AppData.CURRENT_SCHEMA_VERSION
        }
        val sessionIds = sessions.map { it.id }.toSet()
        return AppData(
            schemaVersion = schemaVersion,
            activeTimetableId = content.activeTimetableId,
            timetables = content.timetables.map(::toTimetable),
            courses = courses,
            sessions = sessions,
            events = content.events.map(::toEvent),
            settings = toSettings(content.settings),
            adjustments = content.adjustments.mapNotNull { toAdjustment(it, sessionIds) }
                .distinctBy { it.sessionId to it.originalEpochDay },
        )
    }

    fun toSectionDto(slot: SectionSlot): PortableSection = PortableSection(
        index = slot.index,
        start = formatClock(slot.startMinute),
        end = formatClock(slot.endMinute),
    )

    fun toCourseDto(course: Course, sessions: List<Session>): PortableCourse = PortableCourse(
        id = course.id,
        name = course.name,
        shortName = course.shortName,
        teacher = course.teacher,
        note = course.note,
        colorKey = course.colorKey,
        sessions = sessions.map(::toSessionDto),
    )

    fun toSessionDto(session: Session): PortableSession = PortableSession(
        id = session.id,
        weekday = session.weekday,
        startSection = session.startSection,
        endSection = session.endSection,
        weeks = PortableWeeks(
            start = session.weeks.start,
            end = session.weeks.end,
            parity = session.weeks.parity.name,
            extra = session.weeks.extra,
        ),
        location = session.location,
        teacher = session.teacher,
        note = session.note,
        timeOverride = session.timeOverride?.let { PortableClockRange(formatClock(it.startMinute), formatClock(it.endMinute)) },
    )

    fun toEventDto(event: ScheduleEvent): PortableEvent = PortableEvent(
        id = event.id,
        title = event.title,
        date = formatDate(event.epochDay),
        start = event.startMinute?.let(::formatClock),
        end = event.endMinute?.let(::formatClock),
        courseId = event.courseId,
        note = event.note,
        done = event.done,
    )

    fun toSettingsDto(settings: UserSettings): PortableSettings = PortableSettings(
        dynamicColor = settings.dynamicColor,
        followSystemDark = settings.followSystemDark,
        darkTheme = settings.darkTheme,
        showWeekend = settings.showWeekend,
        density = settings.density.name,
        reminderEnabled = settings.reminderEnabled,
        reminderLeadMinutes = settings.reminderLeadMinutes,
    )

    private fun toTimetable(dto: PortableTimetable): Timetable {
        val sections = dto.sections.mapNotNull { slot ->
            val start = parseClock(slot.start)
            val end = parseClock(slot.end)
            if (start == null || end == null || end <= start) null else SectionSlot(slot.index, start, end)
        }
        val totalWeeks = if (dto.totalWeeks in Timetable.MIN_TOTAL_WEEKS..Timetable.MAX_TOTAL_WEEKS) {
            dto.totalWeeks
        } else {
            Timetable.DEFAULT_TOTAL_WEEKS
        }
        return Timetable(
            id = dto.id,
            name = dto.name,
            startEpochDay = parseDate(dto.startDate) ?: 0L,
            totalWeeks = totalWeeks,
            sections = sections.ifEmpty { defaultSections() },
        )
    }

    private fun toCourse(dto: PortableCourse, timetableId: String): Course = Course(
        id = dto.id,
        timetableId = timetableId,
        name = dto.name,
        shortName = dto.shortName,
        teacher = dto.teacher,
        note = dto.note,
        colorKey = CourseColorKey.normalize(dto.colorKey),
    )

    private fun toSession(dto: PortableSession, courseId: String): Session {
        val startWeek = dto.weeks.start.coerceAtLeast(Timetable.MIN_TOTAL_WEEKS)
        val endWeek = dto.weeks.end.coerceAtLeast(startWeek)
        val startSection = dto.startSection.coerceAtLeast(1)
        return Session(
            id = dto.id,
            courseId = courseId,
            weekday = dto.weekday.coerceIn(1, 7),
            startSection = startSection,
            endSection = dto.endSection.coerceAtLeast(startSection),
            weeks = WeekSet(
                start = startWeek,
                end = endWeek,
                parity = parityOf(dto.weeks.parity),
                extra = dto.weeks.extra.filter { it >= 1 },
            ),
            location = dto.location,
            teacher = dto.teacher,
            note = dto.note,
            timeOverride = toClockRange(dto.timeOverride),
        )
    }

    private fun toClockRange(dto: PortableClockRange?): ClockRange? {
        if (dto == null) return null
        val start = parseClock(dto.start) ?: return null
        val end = parseClock(dto.end) ?: return null
        if (end <= start) return null
        return ClockRange(start, end)
    }

    private fun toEvent(dto: PortableEvent): ScheduleEvent {
        val start = dto.start?.let(::parseClock)
        val end = dto.end?.let(::parseClock)
        val timed = start != null && end != null && end > start
        return ScheduleEvent(
            id = dto.id,
            title = dto.title,
            epochDay = parseDate(dto.date) ?: 0L,
            startMinute = if (timed) start else null,
            endMinute = if (timed) end else null,
            note = dto.note,
            done = dto.done,
            courseId = dto.courseId?.takeIf { it.isNotEmpty() },
        )
    }

    private fun toSettings(dto: PortableSettings): UserSettings = UserSettings(
        dynamicColor = dto.dynamicColor,
        followSystemDark = dto.followSystemDark,
        darkTheme = dto.darkTheme,
        showWeekend = dto.showWeekend,
        density = densityOf(dto.density),
        reminderEnabled = dto.reminderEnabled,
        reminderLeadMinutes = dto.reminderLeadMinutes,
    ).normalized()

    /* 纪元日转 yyyy-MM-dd */
    fun formatDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

    /* yyyy-MM-dd 转纪元日,格式不符时返回 null */
    fun parseDate(text: String): Long? = runCatching { LocalDate.parse(text).toEpochDay() }.getOrNull()

    /* 当天分钟数转 HH:mm,1440 记为 24:00 */
    fun formatClock(minuteOfDay: Int): String {
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
    }

    /* HH:mm 转当天分钟数,格式不符或越界时返回 null */
    fun parseClock(text: String): Int? {
        if (text.length != 5 || text[2] != ':') return null
        val hour = text.substring(0, 2).toIntOrNull() ?: return null
        val minute = text.substring(3, 5).toIntOrNull() ?: return null
        if (hour == 24 && minute == 0) return 1440
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /* 导出时间格式 yyyy-MM-dd HH:mm:ss+HH:mm */
    fun formatTimestamp(at: OffsetDateTime): String = at.format(TIMESTAMP_FORMAT)

    fun parityOf(text: String): WeekParity = WeekParity.values().firstOrNull { it.name == text } ?: WeekParity.ALL

    fun densityOf(text: String): GridDensity = GridDensity.values().firstOrNull { it.name == text } ?: GridDensity.STANDARD
}
