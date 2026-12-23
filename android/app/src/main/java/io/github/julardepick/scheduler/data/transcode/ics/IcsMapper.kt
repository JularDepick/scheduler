package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.defaultSections
import io.github.julardepick.scheduler.domain.CourseColorAssigner
import io.github.julardepick.scheduler.domain.WeekMath
import java.time.LocalDate

/*
 * 中间模型到导入草稿的映射。日历不含学期开始日与节次表,学期开始日取最早事件所在周的周一,
 * 节次表由事件自带的节次号与起止时刻反推,课次时间以事件时刻为准。
 */
object IcsMapper {

    const val TIMETABLE_ID: String = "tt-import"

    const val FALLBACK_NAME: String = "导入课表"

    const val COURSE_ID_PREFIX: String = "c-import-"

    const val SESSION_ID_PREFIX: String = "sn-import-"

    private val SECTION_RANGE: Regex = Regex("第\\s*(\\d+)\\s*[-~至]\\s*(\\d+)\\s*节")

    private val SECTION_SINGLE: Regex = Regex("第\\s*(\\d+)\\s*节")

    /* 节次与重复次数的安全上限,防止畸形输入导致 CPU 或内存耗尽 */
    private const val MAX_SECTION_NUMBER: Int = 50
    private const val MAX_REPEAT_COUNT: Int = 500

    private val WHITESPACE: Regex = Regex("\\s+")

    /* 映射为单课表的草稿数据,出现错误级诊断时返回空 */
    fun toDraft(
        document: IcsDocument,
        diagnostics: MutableList<Diagnostic>,
    ): AppData? {
        diagnostics += document.diagnostics
        val events = collectEvents(document.events, diagnostics)
        if (events.isEmpty()) {
            diagnostics += failure(IcsCodes.EVENT, "没有可换算的课程事件")
            return null
        }
        val semesterMonday = WeekMath.startOfWeek(events.minOf { it.date })
        diagnostics += notice(IcsCodes.START_DATE, "学期开始日取最早事件所在周的周一: " + semesterMonday)
        val startEpochDay = semesterMonday.toEpochDay()
        val placed = placeSections(events, diagnostics)
        val sections = buildSections(placed, diagnostics)
        val weekPlans = placed.map { event -> weeksOf(event, startEpochDay, diagnostics) }
        val totalWeeks = weekPlans.maxOfOrNull { it.endWeek }
            ?.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
            ?: Timetable.MIN_TOTAL_WEEKS
        val coursePlan = buildCourses(placed)
        val sessions = buildSessions(placed, weekPlans.map { it.weeks }, coursePlan, sections, totalWeeks)
        if (diagnostics.any { it.isBlocking }) return null
        val timetable = Timetable(
            id = TIMETABLE_ID,
            name = FALLBACK_NAME,
            startEpochDay = startEpochDay,
            totalWeeks = totalWeeks,
            sections = sections,
        )
        return AppData(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = timetable.id,
            timetables = listOf(timetable),
            courses = coursePlan.courses,
            sessions = sessions,
            events = emptyList(),
            settings = UserSettings(),
        )
    }

    /* 只保留可换算的事件,课程名与起止时刻缺失时跳过该事件 */
    private fun collectEvents(
        events: List<IcsEvent>,
        diagnostics: MutableList<Diagnostic>,
    ): List<MappedEvent> {
        val mapped = mutableListOf<MappedEvent>()
        events.forEach { event ->
            val name = event.summary.trim()
            val start = event.start
            if (name.isEmpty() || start == null || start.allDay) {
                diagnostics += warning(
                    IcsCodes.EVENT,
                    "事件缺少课程名或起止时刻,已跳过",
                    location(event),
                )
                return@forEach
            }
            val startMinute = start.minuteOfDay ?: return@forEach
            val endMinute = endMinuteOf(event, start.date, startMinute, diagnostics)
            val place = locationOf(event)
            val teacher = teacherOf(event)
            val sections = sectionsOf(event.description)
            val rule = event.rule
            /* BYDAY 给出多个星期时逐个展开,每个星期一条课次;缺省沿用起始日的星期 */
            val weekdays = rule?.byDay?.takeIf { it.isNotEmpty() }
                ?: listOf(WeekMath.weekdayOf(start.date))
            val monday = WeekMath.startOfWeek(start.date)
            weekdays.forEach { weekday ->
                val date = monday.plusDays((weekday - 1).toLong())
                mapped += MappedEvent(
                    line = event.line,
                    name = name,
                    /* 起始日之前的星期顺延一周,与首次发生不早于 DTSTART 一致 */
                    date = if (date.isBefore(start.date)) date.plusWeeks(1) else date,
                    weekday = weekday,
                    startMinute = startMinute,
                    endMinute = endMinute,
                    sectionStart = sections?.first,
                    sectionEnd = sections?.second,
                    location = place,
                    teacher = teacher,
                    interval = rule?.interval,
                    until = rule?.until,
                    count = rule?.count,
                    recurs = rule != null,
                )
            }
        }
        return mapped
    }

    private fun endMinuteOf(
        event: IcsEvent,
        startDate: LocalDate,
        startMinute: Int,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val end = event.end ?: return (startMinute + DEFAULT_DURATION).coerceAtMost(MINUTE_LIMIT)
        if (end.date.isAfter(startDate)) return MINUTE_LIMIT
        val endMinute = end.minuteOfDay ?: return (startMinute + DEFAULT_DURATION).coerceAtMost(MINUTE_LIMIT)
        if (endMinute <= startMinute) {
            diagnostics += warning(IcsCodes.TIME, "结束时刻不晚于起始时刻,已按单节时长推算", location(event))
            return (startMinute + DEFAULT_DURATION).coerceAtMost(MINUTE_LIMIT)
        }
        return endMinute
    }

    /* 首段为地点,其余为教师;地点缺失时回落到描述的第二行 */
    private fun locationOf(event: IcsEvent): String {
        val text = event.location.trim()
        /* 新版导出把教师单独写进描述,此时地点整段即为地点,不再按空格切分 */
        if (teacherFromDescription(event) != null) return text
        val parts = text.split(WHITESPACE).filter { it.isNotBlank() }
        if (parts.isNotEmpty()) return parts.first()
        return descriptionLines(event).getOrNull(1) ?: ""
    }

    private fun teacherOf(event: IcsEvent): String {
        teacherFromDescription(event)?.let { return it }
        val parts = event.location.trim().split(WHITESPACE).filter { it.isNotBlank() }
        if (parts.size > 1) return parts.drop(1).joinToString(" ")
        return descriptionLines(event).drop(2).joinToString(" ")
    }

    /* 教师单独写成描述里的一行,避免含空格的地点被切开 */
    private fun teacherFromDescription(event: IcsEvent): String? =
        descriptionLines(event)
            .firstOrNull { it.startsWith(TEACHER_PREFIX) }
            ?.removePrefix(TEACHER_PREFIX)
            ?.trim()

    private fun descriptionLines(event: IcsEvent): List<String> =
        event.description.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun sectionsOf(description: String): Pair<Int, Int>? {
        val firstLine = description.split('\n').firstOrNull { it.isNotBlank() } ?: return null
        SECTION_RANGE.find(firstLine)?.let { match ->
            val start = match.groupValues[1].toLongOrNull()?.takeIf { it in 1..MAX_SECTION_NUMBER.toLong() }
                ?.toInt() ?: return null
            val end = match.groupValues[2].toLongOrNull()?.takeIf { it in 1..MAX_SECTION_NUMBER.toLong() }
                ?.toInt() ?: return null
            return start to maxOf(start, end)
        }
        SECTION_SINGLE.find(firstLine)?.let { match ->
            val value = match.groupValues[1].toLongOrNull()?.takeIf { it in 1..MAX_SECTION_NUMBER.toLong() }
                ?.toInt() ?: return null
            return value to value
        }
        return null
    }

    /* 事件缺少节次号时按起始时刻反推,无法对上时追加新节次 */
    private fun placeSections(
        events: List<MappedEvent>,
        diagnostics: MutableList<Diagnostic>,
    ): List<MappedEvent> {
        val explicit = events.filter { it.sectionStart != null }
        if (explicit.isEmpty()) {
            val starts = events.map { it.startMinute }.distinct().sorted()
            return events.map { event ->
                val index = starts.indexOf(event.startMinute) + 1
                event.copy(sectionStart = index, sectionEnd = index)
            }
        }
        val indexByStart = LinkedHashMap<Int, Int>()
        explicit.forEach { event ->
            if (!indexByStart.containsKey(event.startMinute)) indexByStart[event.startMinute] = event.sectionStart!!
        }
        var next = (explicit.mapNotNull { it.sectionEnd }.maxOrNull() ?: 0) + 1
        return events.map { event ->
            if (event.sectionStart != null) return@map event
            val matched = indexByStart[event.startMinute]
            if (matched != null) return@map event.copy(sectionStart = matched, sectionEnd = matched)
            diagnostics += warning(IcsCodes.SECTION, "事件缺少节次信息,已追加节次", location(event))
            val index = next
            next++
            event.copy(sectionStart = index, sectionEnd = index)
        }
    }

    /* 节次表由事件节次号与起止时刻反推,跨度大于一节时按等分取各节时刻 */
    private fun buildSections(
        events: List<MappedEvent>,
        diagnostics: MutableList<Diagnostic>,
    ): List<SectionSlot> {
        val known = sortedMapOf<Int, Pair<Int, Int>>()
        events.forEach { event ->
            val start = event.sectionStart ?: return@forEach
            val end = event.sectionEnd ?: return@forEach
            val span = (end - start + 1).coerceAtLeast(1)
            val duration = (event.endMinute - event.startMinute).coerceAtLeast(1)
            for (index in 0 until span) {
                val position = start + index
                if (known.containsKey(position)) continue
                val slotStart = event.startMinute + duration * index / span
                val slotEnd = if (index == span - 1) event.endMinute else event.startMinute + duration * (index + 1) / span
                known[position] = slotStart to slotEnd
            }
        }
        val count = known.keys.maxOrNull() ?: 0
        if (count == 0) {
            diagnostics += failure(IcsCodes.SECTION, "无法从事件反推节次表")
            return emptyList()
        }
        val defaults = defaultSections()
        val sections = mutableListOf<SectionSlot>()
        for (index in 1..count) {
            val previousEnd = sections.lastOrNull()?.endMinute
            val pair = known[index]
            if (pair != null) {
                val start = maxOf(pair.first, previousEnd ?: 0)
                val end = maxOf(pair.second, start + 1)
                sections += SectionSlot(index, start, end)
                continue
            }
            val fallback = defaults.getOrNull(index - 1)
            val start = maxOf(
                fallback?.startMinute ?: DEFAULT_START,
                (previousEnd ?: 0) + DEFAULT_GAP,
            )
            val end = maxOf(fallback?.endMinute ?: (start + DEFAULT_DURATION), start + 1)
            sections += SectionSlot(index, start, end)
        }
        return sections
    }

    /* 周次由起始周、重复间隔与截止日反推,单双周按起始周奇偶落位 */
    private fun weeksOf(
        event: MappedEvent,
        startEpochDay: Long,
        diagnostics: MutableList<Diagnostic>,
    ): WeekPlan {
        val startWeek = WeekMath.weekOf(event.date, startEpochDay).coerceAtLeast(Timetable.MIN_TOTAL_WEEKS)
        /* 没有重复规则的事件只在起始周出现,不能按整学期展开 */
        if (!event.recurs) return WeekPlan(listOf(startWeek), startWeek)
        val interval = (event.interval ?: 1).coerceAtLeast(1)
        var endWeek = when {
            event.until != null -> WeekMath.weekOf(event.until, startEpochDay)
            event.count != null -> {
                val safeCount = event.count!!.coerceIn(1, MAX_REPEAT_COUNT)
                val safeInterval = interval.coerceAtMost(MAX_REPEAT_COUNT)
                startWeek.toLong().plus((safeCount - 1).toLong() * safeInterval.toLong())
                    .coerceAtMost(Timetable.MAX_TOTAL_WEEKS.toLong()).toInt()
            }
            else -> {
                /* 既无截止日也无次数时按整学期展开,否则整张课表会被压成一两周 */
                diagnostics += warning(IcsCodes.WEEK, "重复规则没有截止日,已按整学期展开", location(event))
                startWeek + Timetable.DEFAULT_TOTAL_WEEKS - 1
            }
        }
        endWeek = endWeek.coerceAtMost(Timetable.MAX_TOTAL_WEEKS)
        if (endWeek < startWeek) {
            diagnostics += warning(IcsCodes.WEEK, "截止日早于起始日,已按单周处理", location(event))
            endWeek = startWeek
        }
        val safeStep = interval.coerceAtMost(MAX_REPEAT_COUNT)
        val weeks = generateSequence(startWeek) { it + safeStep }
            .takeWhile { it <= endWeek }
            .toList()
        val limited = event.count?.let { weeks.take(it.coerceIn(1, MAX_REPEAT_COUNT)) } ?: weeks
        return WeekPlan(limited.ifEmpty { listOf(startWeek) }, endWeek)
    }

    private fun buildCourses(events: List<MappedEvent>): CoursePlan {
        val names = LinkedHashMap<String, String>()
        events.forEach { event -> if (!names.containsKey(event.name)) names[event.name] = event.teacher }
        val courses = mutableListOf<Course>()
        names.forEach { entry ->
            courses += Course(
                id = COURSE_ID_PREFIX + (courses.size + 1),
                timetableId = TIMETABLE_ID,
                name = entry.key,
                teacher = entry.value,
                colorKey = CourseColorAssigner.assign(courses),
            )
        }
        return CoursePlan(courses, courses.associate { it.name to it.id })
    }

    private fun buildSessions(
        events: List<MappedEvent>,
        weeksByEvent: List<List<Int>>,
        coursePlan: CoursePlan,
        sections: List<SectionSlot>,
        totalWeeks: Int,
    ): List<Session> {
        val merged = LinkedHashMap<SessionKey, Session>()
        events.forEachIndexed { index, event ->
            val courseId = coursePlan.idByName[event.name] ?: return@forEachIndexed
            val start = event.sectionStart ?: return@forEachIndexed
            val end = event.sectionEnd ?: return@forEachIndexed
            val slotStart = sections.getOrNull(start - 1)?.startMinute ?: event.startMinute
            val slotEnd = sections.getOrNull(end - 1)?.endMinute ?: event.endMinute
            val override = if (slotStart == event.startMinute && slotEnd == event.endMinute) {
                null
            } else {
                ClockRange(event.startMinute, event.endMinute)
            }
            val session = Session(
                id = SESSION_ID_PREFIX + (merged.size + 1),
                courseId = courseId,
                weekday = event.weekday,
                startSection = start,
                endSection = end,
                weeks = WeekSet.of(weeksByEvent[index], totalWeeks),
                location = event.location,
                teacher = event.teacher,
                timeOverride = override,
            )
            val key = SessionKey(
                courseId = session.courseId,
                weekday = session.weekday,
                startSection = session.startSection,
                endSection = session.endSection,
                location = session.location,
                teacher = session.teacher,
                timeOverride = session.timeOverride,
            )
            val existing = merged[key]
            merged[key] = if (existing == null) {
                session
            } else {
                existing.copy(weeks = existing.weeks.union(session.weeks).normalize(totalWeeks))
            }
        }
        return merged.values.toList()
    }

    private fun location(event: IcsEvent): String = "第 " + event.line + " 行"

    private fun location(event: MappedEvent): String = "第 " + event.line + " 行"

    private fun failure(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun notice(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    private const val MINUTE_LIMIT: Int = 1440

    private const val DEFAULT_START: Int = 480

    private const val DEFAULT_DURATION: Int = 45

    private const val DEFAULT_GAP: Int = 10

    /* 描述里标记教师行的前缀,与导出端保持一致 */
    private const val TEACHER_PREFIX: String = "教师:"

    private data class MappedEvent(
        val line: Int,
        val name: String,
        val date: LocalDate,
        val weekday: Int,
        val startMinute: Int,
        val endMinute: Int,
        val sectionStart: Int?,
        val sectionEnd: Int?,
        val location: String,
        val teacher: String,
        val interval: Int? = null,
        val until: LocalDate? = null,
        val count: Int? = null,
        val recurs: Boolean = false,
    )

    private class CoursePlan(
        val courses: List<Course>,
        val idByName: Map<String, String>,
    )

    private class WeekPlan(
        val weeks: List<Int>,
        val endWeek: Int,
    )

    private data class SessionKey(
        val courseId: String,
        val weekday: Int,
        val startSection: Int,
        val endSection: Int,
        val location: String,
        val teacher: String,
        val timeOverride: ClockRange?,
    )
}
