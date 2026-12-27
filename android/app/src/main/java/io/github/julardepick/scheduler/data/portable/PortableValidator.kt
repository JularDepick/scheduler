package io.github.julardepick.scheduler.data.portable

import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekSet

/* 结构、引用、取值与版本校验,错误级诊断即中止 */
object PortableValidator {

    private val PARITIES: List<String> = listOf("ALL", "ODD", "EVEN")
    private val ADJUSTMENT_KINDS: List<String> = listOf("CANCEL", "RESCHEDULE")

    fun validateVersion(formatVersion: Int, schemaVersion: Int): List<Diagnostic> =
        validateFormatVersion(formatVersion) + validateSchemaVersion(schemaVersion)

    /* 信封版本只支持当前集合,高于集合即拒收 */
    fun validateFormatVersion(formatVersion: Int): List<Diagnostic> {
        if (formatVersion in PortableCodec.SUPPORTED_FORMAT_VERSIONS) return emptyList()
        return listOf(
            failure(
                DiagnosticCodes.PORTABLE_VERSION,
                "信封版本 " + formatVersion + " 不在支持集合内",
                "$.formatVersion",
            ),
        )
    }

    /* 内容区版本高于当前即拒收,缺失或非正数按结构错误处理 */
    fun validateSchemaVersion(schemaVersion: Int): List<Diagnostic> {
        if (schemaVersion > PortableCodec.CURRENT_SCHEMA_VERSION) {
            return listOf(
                failure(
                    DiagnosticCodes.PORTABLE_VERSION,
                    "内容区版本 " + schemaVersion + " 高于支持的 " + PortableCodec.CURRENT_SCHEMA_VERSION,
                    "$.schemaVersion",
                ),
            )
        }
        if (schemaVersion < 1) {
            return listOf(failure(DiagnosticCodes.PORTABLE_ENVELOPE, "内容区版本缺失或非正数", "$.schemaVersion"))
        }
        return emptyList()
    }

    /* 内容层校验,返回全部诊断,调用方按级别决定是否中止 */
    fun validateContent(content: PortableContent, path: String = "$"): List<Diagnostic> {
        val diagnostics = mutableListOf<Diagnostic>()
        val timetableIds = mutableSetOf<String>()
        val courseIds = mutableSetOf<String>()
        val sessionIds = mutableSetOf<String>()
        val eventIds = mutableSetOf<String>()
        content.timetables.forEachIndexed { tableIndex, table ->
            val tablePath = path + ".timetables[" + tableIndex + "]"
            checkId(table.id, tablePath + ".id", "课表", timetableIds, diagnostics)
            if (table.startDate.isEmpty()) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "起始日期缺失", tablePath + ".startDate")
            } else if (PortableMapper.parseDate(table.startDate) == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "起始日期格式不符: " + table.startDate,
                    tablePath + ".startDate",
                )
            }
            if (table.totalWeeks !in Timetable.MIN_TOTAL_WEEKS..Timetable.MAX_TOTAL_WEEKS) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_RANGE,
                    "总周数越界: " + table.totalWeeks,
                    tablePath + ".totalWeeks",
                )
            }
            validateSections(table, tablePath, diagnostics)
            table.courses.forEachIndexed { courseIndex, course ->
                validateCourse(
                    course = course,
                    path = tablePath + ".courses[" + courseIndex + "]",
                    totalWeeks = table.totalWeeks,
                    sectionCount = table.sections.size,
                    courseIds = courseIds,
                    sessionIds = sessionIds,
                    diagnostics = diagnostics,
                )
            }
        }
        validateActiveTimetable(content, timetableIds, path, diagnostics)
        content.events.forEachIndexed { eventIndex, event ->
            validateEvent(event, path + ".events[" + eventIndex + "]", courseIds, eventIds, diagnostics)
        }
        val adjustmentIds = mutableSetOf<String>()
        content.adjustments.forEachIndexed { index, adjustment ->
            validateAdjustment(
                adjustment = adjustment,
                path = path + ".adjustments[" + index + "]",
                sessionIds = sessionIds,
                adjustmentIds = adjustmentIds,
                diagnostics = diagnostics,
            )
        }
        validateSettings(content.settings, path + ".settings", diagnostics)
        return diagnostics
    }

    private fun validateAdjustment(
        adjustment: PortableAdjustment,
        path: String,
        sessionIds: Set<String>,
        adjustmentIds: MutableSet<String>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        checkId(adjustment.id, path + ".id", "日期级覆盖", adjustmentIds, diagnostics)
        if (adjustment.sessionId.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "日期级覆盖缺少课次标识", path + ".sessionId")
        } else if (adjustment.sessionId !in sessionIds) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_REFERENCE,
                "日期级覆盖引用的课次不存在: " + adjustment.sessionId,
                path + ".sessionId",
            )
        }
        if (adjustment.originalDate.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "原日期缺失", path + ".originalDate")
        } else if (PortableMapper.parseDate(adjustment.originalDate) == null) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "原日期格式不符: " + adjustment.originalDate,
                path + ".originalDate",
            )
        }
        if (adjustment.kind !in ADJUSTMENT_KINDS) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_RANGE,
                "日期级覆盖类型未知: " + adjustment.kind,
                path + ".kind",
            )
            return
        }
        if (adjustment.kind == "RESCHEDULE") {
            if (adjustment.targetDate.isNullOrEmpty()) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "调课缺少目标日期", path + ".targetDate")
            } else if (PortableMapper.parseDate(adjustment.targetDate) == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "目标日期格式不符: " + adjustment.targetDate,
                    path + ".targetDate",
                )
            }
        } else if (!adjustment.targetDate.isNullOrEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "停课记录不应携带目标日期", path + ".targetDate")
        }
        val startSection = adjustment.targetStartSection
        val endSection = adjustment.targetEndSection
        if (startSection != null && startSection < 1) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "目标起节次越界: " + startSection, path + ".targetStartSection")
        }
        if (endSection != null && endSection < 1) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "目标止节次越界: " + endSection, path + ".targetEndSection")
        }
        if (startSection != null && endSection != null && endSection < startSection) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "目标止节次小于起节次", path)
        }
        val start = adjustment.targetStart?.let { PortableMapper.parseClock(it) }
        val end = adjustment.targetEnd?.let { PortableMapper.parseClock(it) }
        if ((adjustment.targetStart == null) != (adjustment.targetEnd == null)) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "目标起止时刻须同时给出", path)
        } else if (adjustment.targetStart != null && adjustment.targetEnd != null) {
            if (start == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "目标起始时刻格式不符: " + adjustment.targetStart,
                    path + ".targetStart",
                )
            }
            if (end == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "目标结束时刻格式不符: " + adjustment.targetEnd,
                    path + ".targetEnd",
                )
            }
            if (start != null && end != null && (start >= end || end > MAX_MINUTE_OF_DAY)) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "目标时间区间非法", path)
            }
        }
    }

    private fun validateSections(table: PortableTimetable, path: String, diagnostics: MutableList<Diagnostic>) {
        if (table.sections.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "节次表为空", path + ".sections")
            return
        }
        val indexes = mutableSetOf<Int>()
        table.sections.forEachIndexed { index, slot ->
            val slotPath = path + ".sections[" + index + "]"
            if (!indexes.add(slot.index)) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_DUPLICATE, "节次序号重复: " + slot.index, slotPath + ".index")
            }
            if (slot.index != index + 1) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_RANGE,
                    "节次序号须从 1 连续: " + slot.index,
                    slotPath + ".index",
                )
            }
            val start = PortableMapper.parseClock(slot.start)
            val end = PortableMapper.parseClock(slot.end)
            if (start == null) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "节次起始时刻格式不符: " + slot.start, slotPath + ".start")
            }
            if (end == null) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "节次结束时刻格式不符: " + slot.end, slotPath + ".end")
            }
            if (start != null && end != null && (start < 0 || end > MAX_MINUTE_OF_DAY || start >= end)) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "节次时间越界", slotPath)
            }
        }
    }

    private fun validateCourse(
        course: PortableCourse,
        path: String,
        totalWeeks: Int,
        sectionCount: Int,
        courseIds: MutableSet<String>,
        sessionIds: MutableSet<String>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        checkId(course.id, path + ".id", "课程", courseIds, diagnostics)
        if (course.colorKey.isNotEmpty() && course.colorKey !in CourseColorKey.all) {
            diagnostics += notice(
                DiagnosticCodes.PORTABLE_UNKNOWN,
                "配色键未知,已归一到默认键: " + course.colorKey,
                path + ".colorKey",
            )
        }
        course.sessions.forEachIndexed { index, session ->
            validateSession(session, path + ".sessions[" + index + "]", totalWeeks, sectionCount, sessionIds, diagnostics)
        }
    }

    private fun validateSession(
        session: PortableSession,
        path: String,
        totalWeeks: Int,
        sectionCount: Int,
        sessionIds: MutableSet<String>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        checkId(session.id, path + ".id", "课次", sessionIds, diagnostics)
        if (session.weekday !in 1..7) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "星期越界: " + session.weekday, path + ".weekday")
        }
        if (session.startSection < 1) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_RANGE,
                "起始节次越界: " + session.startSection,
                path + ".startSection",
            )
        }
        if (session.endSection < session.startSection) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_RANGE,
                "结束节次小于起始节次: " + session.endSection,
                path + ".endSection",
            )
        } else if (sectionCount > 0 && session.endSection > sectionCount) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_RANGE,
                "结束节次超出节次表: " + session.endSection,
                path + ".endSection",
            )
        }
        validateWeeks(session.weeks, totalWeeks, path + ".weeks", diagnostics)
        validateOverride(session.timeOverride, path + ".timeOverride", diagnostics)
    }

    private fun validateWeeks(
        weeks: PortableWeeks,
        totalWeeks: Int,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (weeks.parity.isNotEmpty() && weeks.parity !in PARITIES) {
            diagnostics += notice(
                DiagnosticCodes.PORTABLE_UNKNOWN,
                "周次奇偶未知,按 ALL 处理: " + weeks.parity,
                path + ".parity",
            )
        }
        val limit = totalWeeks.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
        var ranged = true
        if (weeks.start < 1 || weeks.start > limit) {
            ranged = false
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_RANGE,
                "起始周越界: " + weeks.start,
                path + ".start",
            )
        }
        if (weeks.end < weeks.start || weeks.end > limit) {
            ranged = false
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "结束周越界: " + weeks.end, path + ".end")
        }
        weeks.extra.forEachIndexed { index, week ->
            val weekPath = path + ".extra[" + index + "]"
            if (week < 1 || week > limit) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "补充周次越界: " + week, weekPath)
            } else if (week in weeks.start..weeks.end) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "补充周次落在区间内: " + week, weekPath)
            }
        }
        if (!ranged) return
        val weekSet = WeekSet(weeks.start, weeks.end, PortableMapper.parityOf(weeks.parity), weeks.extra)
        if (weekSet.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "周次集合为空", path)
        }
    }

    private fun validateOverride(
        range: PortableClockRange?,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (range == null) return
        val start = PortableMapper.parseClock(range.start)
        val end = PortableMapper.parseClock(range.end)
        if (start == null) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "时间覆盖起点格式不符: " + range.start,
                path + ".start",
            )
        }
        if (end == null) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_ENVELOPE,
                "时间覆盖终点格式不符: " + range.end,
                path + ".end",
            )
        }
        if (start != null && end != null && (start >= end || end > MAX_MINUTE_OF_DAY)) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "时间覆盖区间非法", path)
        }
    }

    private fun validateEvent(
        event: PortableEvent,
        path: String,
        courseIds: Set<String>,
        eventIds: MutableSet<String>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        checkId(event.id, path + ".id", "日程", eventIds, diagnostics)
        if (event.date.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "日程日期缺失", path + ".date")
        } else if (PortableMapper.parseDate(event.date) == null) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, "日程日期格式不符: " + event.date, path + ".date")
        }
        val start = event.start?.let { PortableMapper.parseClock(it) }
        val end = event.end?.let { PortableMapper.parseClock(it) }
        if ((event.start == null) != (event.end == null)) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "日程起止时刻须同时给出", path)
        } else if (event.start != null && event.end != null) {
            if (start == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "日程起始时刻格式不符: " + event.start,
                    path + ".start",
                )
            }
            if (end == null) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_ENVELOPE,
                    "日程结束时刻格式不符: " + event.end,
                    path + ".end",
                )
            }
            if (start != null && end != null && end <= start) {
                diagnostics += failure(DiagnosticCodes.PORTABLE_RANGE, "日程结束时刻不晚于起始", path)
            }
        }
        val courseId = event.courseId
        if (courseId != null && courseId.isNotEmpty() && courseId !in courseIds) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_REFERENCE,
                "日程引用的课程不存在: " + courseId,
                path + ".courseId",
            )
        }
    }

    private fun validateActiveTimetable(
        content: PortableContent,
        timetableIds: Set<String>,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ) {
        val activeId = content.activeTimetableId
        val activePath = path + ".activeTimetableId"
        if (timetableIds.isEmpty()) {
            if (activeId.isNotEmpty()) {
                diagnostics += failure(
                    DiagnosticCodes.PORTABLE_REFERENCE,
                    "当前课表标识指向不存在的课表: " + activeId,
                    activePath,
                )
            }
            return
        }
        if (activeId.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_REFERENCE, "当前课表标识缺失", activePath)
        } else if (activeId !in timetableIds) {
            diagnostics += failure(
                DiagnosticCodes.PORTABLE_REFERENCE,
                "当前课表标识指向不存在的课表: " + activeId,
                activePath,
            )
        }
    }

    private fun validateSettings(
        settings: PortableSettings,
        path: String,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (settings.density.isNotEmpty() && GridDensity.values().none { it.name == settings.density }) {
            diagnostics += notice(
                DiagnosticCodes.PORTABLE_UNKNOWN,
                "密度档位未知,按 STANDARD 处理: " + settings.density,
                path + ".density",
            )
        }
        if (settings.reminderLeadMinutes !in UserSettings.REMINDER_LEAD_OPTIONS) {
            val normalized = UserSettings.normalizeReminderLead(settings.reminderLeadMinutes)
            diagnostics += notice(
                DiagnosticCodes.PORTABLE_UNKNOWN,
                "提醒提前分钟未知,按 " + normalized + " 处理: " + settings.reminderLeadMinutes,
                path + ".reminderLeadMinutes",
            )
        }
    }

    private fun checkId(
        id: String,
        path: String,
        label: String,
        seen: MutableSet<String>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (id.isEmpty()) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_ENVELOPE, label + "标识为空", path)
            return
        }
        if (!seen.add(id)) {
            diagnostics += failure(DiagnosticCodes.PORTABLE_DUPLICATE, label + "标识重复: " + id, path)
        }
    }

    private fun failure(code: String, message: String, location: String): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun notice(code: String, message: String, location: String): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    private const val MAX_MINUTE_OF_DAY: Int = 1440
}
