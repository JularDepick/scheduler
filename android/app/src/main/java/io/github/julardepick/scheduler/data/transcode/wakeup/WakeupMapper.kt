package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.ClockRange
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticCodes
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.domain.CourseColorAssigner
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/* 中间模型到导入草稿的字段映射、周次与节次换算 */
object WakeupMapper {

    const val TIMETABLE_ID: String = "tt-import"

    const val FALLBACK_NAME: String = "导入课表"

    const val COURSE_ID_PREFIX: String = "c-import-"

    const val SESSION_ID_PREFIX: String = "sn-import-"

    /*
     * 就近匹配用的参考色,取课程色边框色的同色系取值;
     * 色值只在主题层维护,此处只作匹配锚点,不参与渲染。
     */
    private val REFERENCE_COLORS: Map<String, Long> = linkedMapOf(
        CourseColorKey.BLUE to 0x64B5F6L,
        CourseColorKey.TEAL to 0x4DB6ACL,
        CourseColorKey.GREEN to 0x81C784L,
        CourseColorKey.AMBER to 0xE6A700L,
        CourseColorKey.ORANGE to 0xFFA726L,
        CourseColorKey.RED to 0xE57373L,
        CourseColorKey.PINK to 0xF06292L,
        CourseColorKey.PURPLE to 0xBA68C8L,
        CourseColorKey.INDIGO to 0x7986CBL,
        CourseColorKey.BROWN to 0xA1887FL,
    )

    private val START_DATE_FORMATS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ofPattern("yyyy-M-d"),
        DateTimeFormatter.ofPattern("yyyy/M/d"),
        DateTimeFormatter.ofPattern("yyyyMMdd"),
    )

    /* 映射为单课表的草稿数据,出现错误级诊断时返回空 */
    fun toDraft(
        document: WakeupDocument,
        today: LocalDate,
        diagnostics: MutableList<Diagnostic>,
    ): AppData? {
        diagnostics += document.diagnostics
        val table = document.table ?: return null
        val baseTableId = table.id ?: mostFrequentTableId(document.details)
        val definitions = filterCourses(document.courses, baseTableId, diagnostics)
        val details = filterDetails(document.details, baseTableId, diagnostics)
        val plan = buildSections(document.nodes, table.timeTable, diagnostics) ?: return null
        val totalWeeks = totalWeeksOf(table, details, diagnostics)
        val startEpochDay = startEpochDayOf(table.startDate, today, diagnostics)
        if (table.sundayFirst == true) {
            diagnostics += notice(DiagnosticCodes.WAKEUP_SUNDAY_FIRST_IGNORED, "源课表以周日为周首日,该设置被忽略")
        }
        if (document.details.isNotEmpty() && document.details.none { it.ownTime != null }) {
            diagnostics += notice(DiagnosticCodes.WAKEUP_DETAIL_TIME, "源明细未提供自定义时间字段,已按节次表取时")
        }
        val coursePlan = buildCourses(definitions, diagnostics)
        val sessions = buildSessions(details, coursePlan, plan, totalWeeks, diagnostics)
        if (diagnostics.any { it.isBlocking }) return null
        val timetable = Timetable(
            id = TIMETABLE_ID,
            name = table.name.trim().ifEmpty { FALLBACK_NAME },
            startEpochDay = startEpochDay,
            totalWeeks = totalWeeks,
            sections = plan.sections,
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

    /* 节次表按节点号升序落位,节点号不连续时按位置换算 */
    private fun buildSections(
        nodes: List<WakeupTimeNode>,
        timeTableId: Int?,
        diagnostics: MutableList<Diagnostic>,
    ): SectionPlan? {
        val scoped = if (timeTableId == null) {
            nodes
        } else {
            nodes.filter { it.timeTable == null || it.timeTable == timeTableId }
        }
        val selected = if (scoped.isEmpty() && nodes.isNotEmpty()) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_TABLE_FILTERED, "按作息表过滤节次为空,已改为不过滤")
            nodes
        } else {
            scoped
        }
        val ordered = selected.mapNotNull { node -> node.node?.let { it to node } }.sortedBy { it.first }
        val sections = mutableListOf<SectionSlot>()
        val indexOfNode = LinkedHashMap<Int, Int>()
        ordered.forEach { pair ->
            val node = pair.first
            val value = pair.second
            val start = TimeFormat.parseClock(value.startTime)
            val end = TimeFormat.parseClock(value.endTime)
            if (start == null || end == null || end <= start) {
                diagnostics += warning(
                    DiagnosticCodes.WAKEUP_DETAIL_TIME,
                    "节次时刻无法解析: " + value.startTime + "-" + value.endTime,
                    "第 " + node + " 节",
                )
                return@forEach
            }
            indexOfNode[node] = sections.size + 1
            sections += SectionSlot(sections.size + 1, start, end)
        }
        if (sections.isEmpty()) return null
        return SectionPlan(sections, indexOfNode, indexOfNode.keys.maxOrNull() ?: 0)
    }

    private fun totalWeeksOf(
        table: WakeupTableMeta,
        details: List<WakeupDetail>,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val declared = table.maxWeek
            ?: details.mapNotNull { it.endWeek }.maxOrNull()
            ?: Timetable.DEFAULT_TOTAL_WEEKS
        val weeks = declared.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
        if (weeks != declared) {
            diagnostics += warning(
                DiagnosticCodes.WAKEUP_DETAIL_WEEK,
                "总周数越界,已截断为 " + weeks + " 周",
            )
        }
        return weeks
    }

    /* 学期开始日归一到该周周一,缺失或非法时取导入当周周一 */
    private fun startEpochDayOf(
        raw: String,
        today: LocalDate,
        diagnostics: MutableList<Diagnostic>,
    ): Long {
        val parsed = parseStartDate(raw)
        if (parsed == null) {
            diagnostics += warning(
                DiagnosticCodes.WAKEUP_STARTDATE_WEEKDAY,
                "学期开始日缺失或无法解析,已取导入当周周一",
            )
            return WeekMath.startOfWeek(today).toEpochDay()
        }
        val monday = WeekMath.startOfWeek(parsed)
        if (monday != parsed) {
            diagnostics += notice(
                DiagnosticCodes.WAKEUP_STARTDATE_WEEKDAY,
                "学期开始日不是周一,已归一到该周周一",
            )
        }
        return monday.toEpochDay()
    }

    private fun parseStartDate(raw: String): LocalDate? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        START_DATE_FORMATS.forEach { format ->
            val parsed = runCatching { LocalDate.parse(text, format) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    /* 同名课程合并为一门,配色先按源色就近匹配,匹配不到交给分配器 */
    private fun buildCourses(
        definitions: List<WakeupCourseDef>,
        diagnostics: MutableList<Diagnostic>,
    ): CoursePlan {
        val named = LinkedHashMap<String, WakeupCourseDef>()
        val nameById = LinkedHashMap<Int, String>()
        definitions.forEach { definition ->
            val name = definition.name.trim()
            if (name.isEmpty()) return@forEach
            if (!named.containsKey(name)) named[name] = definition
            definition.id?.let { nameById[it] = name }
        }
        val courses = mutableListOf<Course>()
        named.forEach { entry ->
            val name = entry.key
            val definition = entry.value
            val matched = matchColor(definition.color)
            if (matched == null) {
                diagnostics += notice(
                    DiagnosticCodes.WAKEUP_COLOR_UNMATCHED,
                    if (definition.color.isEmpty()) {
                        "源课程未设置颜色,改由配色分配器决定"
                    } else {
                        "源配色无法匹配: " + definition.color + ",改由配色分配器决定"
                    },
                    name,
                )
            }
            courses += Course(
                id = COURSE_ID_PREFIX + (courses.size + 1),
                timetableId = TIMETABLE_ID,
                name = name,
                note = definition.note,
                colorKey = matched ?: CourseColorAssigner.assign(courses),
            )
        }
        val idByName = courses.associate { it.name to it.id }
        val idByRef = nameById.mapNotNull { entry -> idByName[entry.value]?.let { entry.key to it } }.toMap()
        return CoursePlan(courses, idByRef)
    }

    private fun buildSessions(
        details: List<WakeupDetail>,
        coursePlan: CoursePlan,
        plan: SectionPlan,
        totalWeeks: Int,
        diagnostics: MutableList<Diagnostic>,
    ): List<Session> {
        val merged = LinkedHashMap<SessionKey, Session>()
        details.forEach { detail ->
            val ref = detail.courseRef
            val courseId = ref?.let { coursePlan.idByRef[it] }
            if (ref == null || courseId == null) {
                diagnostics += failure(
                    DiagnosticCodes.WAKEUP_COURSE_UNKNOWN,
                    "明细引用的课程不存在: " + (ref?.toString() ?: "缺失"),
                    location(detail),
                )
                return@forEach
            }
            val weekday = detail.day
            if (weekday == null || weekday !in 1..7) {
                diagnostics += failure(
                    DiagnosticCodes.WAKEUP_DETAIL_WEEKDAY,
                    "星期取值非法: " + (weekday?.toString() ?: "缺失"),
                    location(detail),
                )
                return@forEach
            }
            val range = sectionRange(detail, plan, diagnostics) ?: return@forEach
            val weeks = weekSetOf(detail, totalWeeks, diagnostics)
            val session = Session(
                id = SESSION_ID_PREFIX + (merged.size + 1),
                courseId = courseId,
                weekday = weekday,
                startSection = range.first,
                endSection = range.second,
                weeks = weeks,
                location = detail.room,
                teacher = detail.teacher,
                timeOverride = overrideOf(detail, diagnostics),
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

    private fun sectionRange(
        detail: WakeupDetail,
        plan: SectionPlan,
        diagnostics: MutableList<Diagnostic>,
    ): Pair<Int, Int>? {
        val startNode = detail.startNode
        val startIndex = startNode?.let { plan.indexOfNode[it] }
        if (startNode == null || startIndex == null) {
            diagnostics += failure(
                DiagnosticCodes.WAKEUP_DETAIL_NODE,
                "起始节次不在节次表中: " + (startNode?.toString() ?: "缺失"),
                location(detail),
            )
            return null
        }
        val step = (detail.step ?: 1).coerceAtLeast(1)
        val target = startNode + step - 1
        val exact = plan.indexOfNode[target]
        if (exact != null) return startIndex to maxOf(startIndex, exact)
        if (target > plan.maxNode) {
            diagnostics += warning(
                DiagnosticCodes.WAKEUP_DETAIL_STEP,
                "节次数超出节次表,已收缩到第 " + plan.maxNode + " 节",
                location(detail),
            )
            return startIndex to plan.indexOfNode.getValue(plan.maxNode)
        }
        val nearest = plan.indexOfNode.keys.filter { it <= target }.maxOrNull()
        if (nearest == null) {
            diagnostics += failure(DiagnosticCodes.WAKEUP_DETAIL_NODE, "结束节次无法换算: " + target, location(detail))
            return null
        }
        return startIndex to maxOf(startIndex, plan.indexOfNode.getValue(nearest))
    }

    private fun weekSetOf(
        detail: WakeupDetail,
        totalWeeks: Int,
        diagnostics: MutableList<Diagnostic>,
    ): WeekSet {
        var start = detail.startWeek ?: Timetable.MIN_TOTAL_WEEKS
        var end = detail.endWeek ?: totalWeeks
        if (start > end) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_DETAIL_WEEK, "起始周晚于结束周,已交换", location(detail))
            val swap = start
            start = end
            end = swap
        }
        val clampedStart = start.coerceIn(Timetable.MIN_TOTAL_WEEKS, totalWeeks)
        val clampedEnd = end.coerceIn(Timetable.MIN_TOTAL_WEEKS, totalWeeks)
        if (clampedStart != start || clampedEnd != end) {
            diagnostics += warning(
                DiagnosticCodes.WAKEUP_DETAIL_WEEK,
                "周次超出 1-" + totalWeeks + ",已截断",
                location(detail),
            )
        }
        val parity = when (detail.type) {
            1 -> WeekParity.ODD
            2 -> WeekParity.EVEN
            0, null -> WeekParity.ALL
            else -> {
                diagnostics += warning(
                    DiagnosticCodes.WAKEUP_DETAIL_WEEK,
                    "周次类型未知: " + detail.type + ",按每周处理",
                    location(detail),
                )
                WeekParity.ALL
            }
        }
        val weeks = WeekSet(clampedStart, clampedEnd, parity)
        if (weeks.weeks().isEmpty()) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_DETAIL_WEEK, "周次集合为空,已按每周处理", location(detail))
            return WeekSet(clampedStart, clampedEnd, WeekParity.ALL)
        }
        return weeks.normalize(totalWeeks)
    }

    private fun overrideOf(detail: WakeupDetail, diagnostics: MutableList<Diagnostic>): ClockRange? {
        if (detail.ownTime != true) return null
        val start = TimeFormat.parseClock(detail.startTime)
        val end = TimeFormat.parseClock(detail.endTime)
        if (start == null || end == null || end <= start) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_DETAIL_TIME, "自定义时间无法解析,已按节次表取时", location(detail))
            return null
        }
        return ClockRange(start, end)
    }

    private fun filterCourses(
        courses: List<WakeupCourseDef>,
        tableId: Int?,
        diagnostics: MutableList<Diagnostic>,
    ): List<WakeupCourseDef> {
        if (tableId == null) return courses
        val kept = courses.filter { it.tableId == null || it.tableId == tableId }
        val dropped = courses.size - kept.size
        if (dropped > 0) {
            diagnostics += notice(DiagnosticCodes.WAKEUP_TABLE_FILTERED, "过滤了其他课表的 " + dropped + " 门课程")
        }
        if (kept.isEmpty() && courses.isNotEmpty()) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_TABLE_FILTERED, "按课表标识过滤课程后为空,已改为不过滤")
            return courses
        }
        return kept
    }

    private fun filterDetails(
        details: List<WakeupDetail>,
        tableId: Int?,
        diagnostics: MutableList<Diagnostic>,
    ): List<WakeupDetail> {
        if (tableId == null) return details
        val kept = details.filter { it.tableId == null || it.tableId == tableId }
        val dropped = details.size - kept.size
        if (dropped > 0) {
            diagnostics += notice(DiagnosticCodes.WAKEUP_TABLE_FILTERED, "过滤了其他课表的 " + dropped + " 条明细")
        }
        if (kept.isEmpty() && details.isNotEmpty()) {
            diagnostics += warning(DiagnosticCodes.WAKEUP_TABLE_FILTERED, "按课表标识过滤明细后为空,已改为不过滤")
            return details
        }
        return kept
    }

    private fun mostFrequentTableId(details: List<WakeupDetail>): Int? =
        details.mapNotNull { it.tableId }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    /* 源配色为井号加 ARGB 十六进制,六位或八位容错,匹配不到返回空 */
    private fun matchColor(raw: String): String? {
        val text = raw.trim().removePrefix("#").removePrefix("#")
        if (text.length != 6 && text.length != 8) return null
        val value = text.toLongOrNull(16) ?: return null
        val rgb = if (text.length == 8) value and RGB_MASK else value
        return REFERENCE_COLORS.minByOrNull { distance(rgb, it.value) }?.key
    }

    private fun distance(rgb: Long, reference: Long): Long {
        val red = ((rgb shr 16) and CHANNEL_MASK) - ((reference shr 16) and CHANNEL_MASK)
        val green = ((rgb shr 8) and CHANNEL_MASK) - ((reference shr 8) and CHANNEL_MASK)
        val blue = (rgb and CHANNEL_MASK) - (reference and CHANNEL_MASK)
        return red * red + green * green + blue * blue
    }

    private fun location(detail: WakeupDetail): String =
        "第 " + detail.line + " 行第 " + (detail.index + 1) + " 项"

    private fun failure(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun notice(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    private const val RGB_MASK: Long = 0xFFFFFFL

    private const val CHANNEL_MASK: Long = 0xFFL

    private class CoursePlan(
        val courses: List<Course>,
        val idByRef: Map<Int, String>,
    )

    private data class SectionPlan(
        val sections: List<SectionSlot>,
        val indexOfNode: Map<Int, Int>,
        val maxNode: Int,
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
