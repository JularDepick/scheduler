package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.transcode.ScheduleSelection
import io.github.julardepick.scheduler.domain.WeekMath
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/*
 * VCALENDAR 生成。课次按周次规律折叠为一条带 RRULE 的事件,含跳周时逐周展开;
 * 日程同样写为事件;时间写本地墙钟并附 TZID 与 VTIMEZONE,固定偏移时区改写为 UTC。
 */
object IcsWriter {

    const val MIME_TYPE: String = "text/calendar"

    const val EXTENSION: String = "ics"

    const val PRODUCT_ID: String = "-//JularDepick//Scheduler//CN"

    private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    private const val MAX_LINE_OCTETS: Int = 75

    private const val CRLF: String = "\r\n"

    private const val UID_DOMAIN: String = "scheduler.local"

    private const val UNTITLED: String = "日程"

    private const val MAX_BMP: Int = 0xFFFF

    private const val SECONDS_PER_HOUR: Int = 3600

    private const val SECONDS_PER_MINUTE: Int = 60

    /* 描述里教师行的前缀,与导入端保持一致 */
    private const val TEACHER_PREFIX: String = "教师:"

    /* 组装完整日历文本,时区取导出环境;固定偏移时区改写为 UTC 时间 */
    fun write(
        data: AppData,
        timetableId: String?,
        at: OffsetDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val selected = ScheduleSelection.select(data, timetableId)
        val courses = selected.courses.associateBy { it.id }
        val timetables = selected.timetables.associateBy { it.id }
        val blocks = mutableListOf<List<String>>()
        val span = mutableListOf<LocalDate>()
        selected.sessions.forEach { session ->
            val course = courses[session.courseId] ?: return@forEach
            val timetable = timetables[course.timetableId] ?: return@forEach
            val range = timeRange(timetable, session) ?: return@forEach
            val weeks = session.weeks.weeks().filter { it >= Timetable.MIN_TOTAL_WEEKS }
            if (weeks.isEmpty()) return@forEach
            blocks += sessionBlocks(course, session, timetable, range, weeks, zone, at, span)
        }
        selected.events.forEach { event ->
            blocks += eventLines(event, zone, at)
            span += LocalDate.ofEpochDay(event.epochDay)
        }
        val lines = mutableListOf<String>()
        lines += "BEGIN:VCALENDAR"
        lines += "VERSION:2.0"
        lines += "PRODID:" + PRODUCT_ID
        lines += "CALSCALE:GREGORIAN"
        lines += "METHOD:PUBLISH"
        val first = span.minOrNull()
        val last = span.maxOrNull()
        if (first != null && last != null) lines += timezoneLines(zone, first, last)
        blocks.forEach { block -> lines += block }
        lines += "END:VCALENDAR"
        return render(lines)
    }

    /* 步长为 1 或 2 的连续周次折叠为一条带 RRULE 的事件,其余按周展开 */
    private fun sessionBlocks(
        course: Course,
        session: Session,
        timetable: Timetable,
        range: Pair<Int, Int>,
        weeks: List<Int>,
        zone: ZoneId,
        at: OffsetDateTime,
        span: MutableList<LocalDate>,
    ): List<List<String>> {
        val step = if (weeks.size < 2) 1 else weeks[1] - weeks[0]
        val regular = step in 1..2 && weeks.zipWithNext().all { (current, next) -> next - current == step }
        if (!regular) {
            return weeks.map { week ->
                val date = WeekMath.dateOf(week, session.weekday, timetable.startEpochDay)
                span += date
                sessionLines(course, session, range, date, null, zone, at, uidOf(session.id, week))
            }
        }
        val firstDate = WeekMath.dateOf(weeks.first(), session.weekday, timetable.startEpochDay)
        val lastDate = WeekMath.dateOf(weeks.last(), session.weekday, timetable.startEpochDay)
        span += firstDate
        span += lastDate
        val until = lastDate.atStartOfDay(zone)
            .plusMinutes(range.first.toLong())
            .withZoneSameInstant(ZoneOffset.UTC)
            .format(STAMP) + "Z"
        val rule = "FREQ=WEEKLY;INTERVAL=" + step + ";UNTIL=" + until
        return listOf(sessionLines(course, session, range, firstDate, rule, zone, at, uidOf(session.id, null)))
    }

    private fun sessionLines(
        course: Course,
        session: Session,
        range: Pair<Int, Int>,
        date: LocalDate,
        rule: String?,
        zone: ZoneId,
        at: OffsetDateTime,
        uid: String,
    ): List<String> {
        val lines = mutableListOf<String>()
        lines += "BEGIN:VEVENT"
        lines += "UID:" + uid
        lines += "DTSTAMP:" + utcStamp(at)
        lines += dateTimeProperty("DTSTART", date, range.first, zone)
        lines += dateTimeProperty("DTEND", date, range.second, zone)
        lines += "SUMMARY:" + escape(course.name)
        val location = session.location.trim()
        if (location.isNotEmpty()) lines += "LOCATION:" + escape(location)
        lines += "DESCRIPTION:" + escape(descriptionText(course, session))
        if (rule != null) lines += "RRULE:" + rule
        lines += "END:VEVENT"
        return lines
    }

    private fun eventLines(event: ScheduleEvent, zone: ZoneId, at: OffsetDateTime): List<String> {
        val date = LocalDate.ofEpochDay(event.epochDay)
        val start = event.startMinute
        val end = event.endMinute
        val lines = mutableListOf<String>()
        lines += "BEGIN:VEVENT"
        lines += "UID:" + event.id + "@" + UID_DOMAIN
        lines += "DTSTAMP:" + utcStamp(at)
        if (start == null || end == null || end <= start) {
            lines += "DTSTART;VALUE=DATE:" + DATE.format(date)
            lines += "DTEND;VALUE=DATE:" + DATE.format(date.plusDays(1))
        } else {
            lines += dateTimeProperty("DTSTART", date, start, zone)
            lines += dateTimeProperty("DTEND", date, end, zone)
        }
        lines += "SUMMARY:" + escape(event.title.ifBlank { UNTITLED })
        if (event.note.isNotBlank()) lines += "DESCRIPTION:" + escape(event.note)
        lines += "END:VEVENT"
        return lines
    }

    /* 时区定义取导出区间内的真实偏移变化,固定偏移时区不写该组件 */
    private fun timezoneLines(zone: ZoneId, from: LocalDate, to: LocalDate): List<String> {
        if (zone.rules.isFixedOffset) return emptyList()
        val lines = mutableListOf<String>()
        lines += "BEGIN:VTIMEZONE"
        lines += "TZID:" + zone.id
        val initial = zone.rules.getOffset(from.atStartOfDay(zone).toInstant())
        lines += "BEGIN:STANDARD"
        lines += "DTSTART:19700101T000000"
        lines += "TZOFFSETFROM:" + offsetText(initial)
        lines += "TZOFFSETTO:" + offsetText(initial)
        lines += "END:STANDARD"
        val start = from.atStartOfDay()
        val end = to.plusDays(1).atStartOfDay()
        zone.rules.transitions
            .filter { !it.dateTimeBefore.isBefore(start) && it.dateTimeBefore.isBefore(end) }
            .forEach { transition ->
            val daylight = transition.offsetAfter.totalSeconds > transition.offsetBefore.totalSeconds
            lines += if (daylight) "BEGIN:DAYLIGHT" else "BEGIN:STANDARD"
            lines += "DTSTART:" + transition.dateTimeBefore.format(STAMP)
            lines += "TZOFFSETFROM:" + offsetText(transition.offsetBefore)
            lines += "TZOFFSETTO:" + offsetText(transition.offsetAfter)
            lines += if (daylight) "END:DAYLIGHT" else "END:STANDARD"
        }
        lines += "END:VTIMEZONE"
        return lines
    }

    /* 课次级时间覆盖优先,否则取节次表首节起点与末节终点 */
    private fun timeRange(timetable: Timetable, session: Session): Pair<Int, Int>? {
        val override = session.timeOverride
        if (override != null && override.isValid) return override.startMinute to override.endMinute
        val start = timetable.sections.firstOrNull { it.index == session.startSection } ?: return null
        val end = timetable.sections.firstOrNull { it.index == session.endSection } ?: return null
        if (end.endMinute <= start.startMinute) return null
        return start.startMinute to end.endMinute
    }

    private fun teacherOf(course: Course, session: Session): String =
        session.teacher.ifEmpty { course.teacher }

    private fun sectionText(session: Session): String =
        "第" + session.startSection + " - " + session.endSection + "节"

    /* 描述首行为节次,教师另起一行并带前缀,导入端据此与含空格的地点区分 */
    private fun descriptionText(course: Course, session: Session): String {
        val teacher = teacherOf(course, session).trim()
        val section = sectionText(session)
        return if (teacher.isEmpty()) section else section + "\n" + TEACHER_PREFIX + " " + teacher
    }

    /* 区域时区写本地墙钟并附 TZID,固定偏移时区写 UTC 时间 */
    private fun dateTimeProperty(name: String, date: LocalDate, minute: Int, zone: ZoneId): String {
        val local = date.atStartOfDay().plusMinutes(minute.toLong())
        if (!zone.rules.isFixedOffset) return name + ";TZID=" + zone.id + ":" + local.format(STAMP)
        val utc = local.atZone(zone).withZoneSameInstant(ZoneOffset.UTC)
        return name + ":" + utc.format(STAMP) + "Z"
    }

    private fun utcStamp(at: OffsetDateTime): String =
        at.withOffsetSameInstant(ZoneOffset.UTC).format(STAMP) + "Z"

    private fun uidOf(sessionId: String, week: Int?): String =
        (if (week == null) sessionId else sessionId + "-w" + week) + "@" + UID_DOMAIN

    private fun offsetText(offset: ZoneOffset): String {
        val total = offset.totalSeconds
        val absolute = if (total < 0) -total else total
        val sign = if (total < 0) "-" else "+"
        return sign + (absolute / SECONDS_PER_HOUR).toString().padStart(2, '0') +
            ((absolute % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE).toString().padStart(2, '0')
    }

    private fun escape(value: String): String {
        val builder = StringBuilder(value.length)
        value.forEach { char ->
            when (char) {
                '\\' -> builder.append("\\\\")
                ';' -> builder.append("\\;")
                ',' -> builder.append("\\,")
                '\n' -> builder.append("\\n")
                '\r' -> Unit
                else -> builder.append(char)
            }
        }
        return builder.toString()
    }

    private fun render(lines: List<String>): String {
        val builder = StringBuilder()
        lines.forEach { line -> fold(line, builder) }
        return builder.toString()
    }

    /* 每行不超过 75 字节,续行以单个空格开头 */
    private fun fold(line: String, out: StringBuilder) {
        var index = 0
        var used = 0
        while (index < line.length) {
            val codePoint = line.codePointAt(index)
            val width = if (codePoint > MAX_BMP) 2 else 1
            val size = utf8Size(codePoint)
            if (used + size > MAX_LINE_OCTETS) {
                out.append(CRLF).append(' ')
                used = 1
            }
            out.append(line, index, index + width)
            used += size
            index += width
        }
        out.append(CRLF)
    }

    private fun utf8Size(codePoint: Int): Int = when {
        codePoint < 0x80 -> 1
        codePoint < 0x800 -> 2
        codePoint < 0x10000 -> 3
        else -> 4
    }
}
