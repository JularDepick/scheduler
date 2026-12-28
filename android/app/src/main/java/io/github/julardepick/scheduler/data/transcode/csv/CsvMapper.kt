package io.github.julardepick.scheduler.data.transcode.csv

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.defaultSections
import io.github.julardepick.scheduler.domain.CourseColorAssigner
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import java.time.LocalDate

/* CSV 模板字段解析与草稿映射,复用统一周次规范化与草稿结构 */
object CsvMapper {

    const val TIMETABLE_ID: String = "tt-import"

    const val FALLBACK_NAME: String = "导入课表"

    const val COURSE_ID_PREFIX: String = "c-csv-"

    const val SESSION_ID_PREFIX: String = "sn-csv-"

    private enum class Column {
        COURSE,
        SHORT,
        WEEKDAY,
        START,
        END,
        SECTIONS,
        WEEKS,
        TEACHER,
        LOCATION,
        NOTE,
    }

    private val ALIASES: Map<String, Column> = buildMap {
        listOf("课程名", "课程名称", "课程", "名称", "name", "course", "coursename", "subject").forEach {
            put(normalizeHeader(it), Column.COURSE)
        }
        listOf("别名", "简称", "短名", "shortname", "short", "alias").forEach {
            put(normalizeHeader(it), Column.SHORT)
        }
        listOf("星期", "星期几", "周几", "weekday", "day").forEach {
            put(normalizeHeader(it), Column.WEEKDAY)
        }
        listOf("开始节", "起始节", "开始节次", "起始节次", "起节", "start", "startsection", "begin").forEach {
            put(normalizeHeader(it), Column.START)
        }
        listOf("结束节", "终止节", "结束节次", "终止节次", "止节", "end", "endsection", "finish").forEach {
            put(normalizeHeader(it), Column.END)
        }
        listOf("节次", "节", "section", "sections", "period", "periods").forEach {
            put(normalizeHeader(it), Column.SECTIONS)
        }
        listOf("周次", "周数", "上课周", "上课周次", "weeks", "week", "weeklist", "weekrange").forEach {
            put(normalizeHeader(it), Column.WEEKS)
        }
        listOf("教师", "老师", "任课教师", "teacher", "instructor").forEach {
            put(normalizeHeader(it), Column.TEACHER)
        }
        listOf("地点", "教室", "上课地点", "location", "room", "classroom", "place").forEach {
            put(normalizeHeader(it), Column.LOCATION)
        }
        listOf("备注", "note", "notes", "remark", "memo").forEach {
            put(normalizeHeader(it), Column.NOTE)
        }
    }

    private val WEEKDAYS: Map<String, Int> = mapOf(
        "周一" to 1, "星期一" to 1, "礼拜一" to 1, "一" to 1, "1" to 1,
        "周二" to 2, "星期二" to 2, "礼拜二" to 2, "二" to 2, "2" to 2,
        "周三" to 3, "星期三" to 3, "礼拜三" to 3, "三" to 3, "3" to 3,
        "周四" to 4, "星期四" to 4, "礼拜四" to 4, "四" to 4, "4" to 4,
        "周五" to 5, "星期五" to 5, "礼拜五" to 5, "五" to 5, "5" to 5,
        "周六" to 6, "星期六" to 6, "礼拜六" to 6, "六" to 6, "6" to 6,
        "周日" to 7, "周天" to 7, "星期日" to 7, "星期天" to 7,
        "礼拜日" to 7, "礼拜天" to 7, "日" to 7, "天" to 7, "7" to 7,
        "mon" to 1, "monday" to 1,
        "tue" to 2, "tues" to 2, "tuesday" to 2,
        "wed" to 3, "wednesday" to 3,
        "thu" to 4, "thur" to 4, "thurs" to 4, "thursday" to 4,
        "fri" to 5, "friday" to 5,
        "sat" to 6, "saturday" to 6,
        "sun" to 7, "sunday" to 7,
    )

    private val NUMBER: Regex = Regex("\\d+")

    private val MAX_SECTION: Int = defaultSections().size

    private data class RowData(
        val name: String,
        val shortName: String,
        val weekday: Int,
        val startSection: Int,
        val endSection: Int,
        val weeks: List<Int>?,
        val teacher: String,
        val location: String,
        val note: String,
    )

    /* 表头单元格归一: 去空白、下划线、括号与大小写差异 */
    fun normalizeHeader(raw: String): String =
        raw.trim().removePrefix("\uFEFF").lowercase().filterNot { char ->
            char.isWhitespace() || char == '_' || char == '-' || char == '(' || char == ')' ||
                char == '（' || char == '）' || char == '[' || char == ']'
        }

    /* 无扩展名时按首行是否包含课程名与星期列判断 */
    fun looksLikeHeader(fields: List<String>): Boolean {
        val columns = fields.mapNotNull { ALIASES[normalizeHeader(it)] }.toSet()
        return Column.COURSE in columns && Column.WEEKDAY in columns
    }

    /* 映射为单课表草稿,表头或全部行不可用时返回空 */
    fun toDraft(
        records: List<CsvRecord>,
        today: LocalDate,
        diagnostics: MutableList<Diagnostic>,
    ): AppData? {
        if (records.isEmpty()) {
            diagnostics += error(CsvCodes.EMPTY, "CSV 中没有可读取的内容", null)
            return null
        }
        val header = records.first()
        val columns = LinkedHashMap<Column, Int>()
        header.fields.forEachIndexed { index, raw ->
            val column = ALIASES[normalizeHeader(raw)] ?: return@forEachIndexed
            if (column !in columns) columns[column] = index
        }
        var headerValid = true
        if (Column.COURSE !in columns) {
            diagnostics += error(CsvCodes.COLUMN, "缺少课程名列", "表头")
            headerValid = false
        }
        if (Column.WEEKDAY !in columns) {
            diagnostics += error(CsvCodes.COLUMN, "缺少星期列", "表头")
            headerValid = false
        }
        if (Column.START !in columns && Column.SECTIONS !in columns) {
            diagnostics += error(CsvCodes.COLUMN, "缺少起始节或节次列", "表头")
            headerValid = false
        }
        if (!headerValid) return null
        if (records.size <= 1) {
            diagnostics += error(CsvCodes.EMPTY, "CSV 只有表头,没有课程数据", null)
            return null
        }

        val rows = mutableListOf<RowData>()
        var maxWeek = 0
        var hasMissingWeeks = false
        var hasExplicitWeeks = false
        records.drop(1).forEach { record ->
            val location = "第 " + record.line + " 行"
            val name = fieldOf(record, columns[Column.COURSE])
            if (name.isEmpty()) {
                diagnostics += warning(CsvCodes.FIELD, "课程名为空,已跳过", location)
                return@forEach
            }
            val weekdayRaw = fieldOf(record, columns[Column.WEEKDAY])
            val weekday = parseWeekday(weekdayRaw)
            if (weekday == null) {
                diagnostics += warning(CsvCodes.FIELD, "星期无法识别: " + weekdayRaw, location)
                return@forEach
            }
            val sectionRange = parseSections(record, columns)
            if (sectionRange == null) {
                diagnostics += warning(CsvCodes.FIELD, "起止节次无法识别或超出范围", location)
                return@forEach
            }
            val weeksRaw = columns[Column.WEEKS]?.let { fieldOf(record, it) }.orEmpty()
            val weeks = if (columns[Column.WEEKS] == null) {
                null
            } else if (weeksRaw.isEmpty()) {
                hasMissingWeeks = true
                null
            } else {
                hasExplicitWeeks = true
                val parsed = CsvWeekParser.parse(weeksRaw)
                if (parsed.error != null) {
                    diagnostics += warning(CsvCodes.WEEK, parsed.error.orEmpty(), location)
                    return@forEach
                }
                maxWeek = maxOf(maxWeek, parsed.weeks.maxOrNull() ?: 0)
                parsed.weeks
            }
            rows += RowData(
                name = name,
                shortName = fieldOf(record, columns[Column.SHORT]),
                weekday = weekday,
                startSection = sectionRange.first,
                endSection = sectionRange.second,
                weeks = weeks,
                teacher = fieldOf(record, columns[Column.TEACHER]),
                location = fieldOf(record, columns[Column.LOCATION]),
                note = fieldOf(record, columns[Column.NOTE]),
            )
        }
        if (rows.isEmpty()) {
            diagnostics += error(CsvCodes.FIELD, "没有可导入的有效课程行", null)
            return null
        }

        val totalWeeks = if (maxWeek > 0) {
            maxWeek.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
        } else {
            Timetable.DEFAULT_TOTAL_WEEKS
        }
        if (!hasExplicitWeeks) {
            diagnostics += info(CsvCodes.WEEK, "未提供周次,按 1-" + totalWeeks + " 周处理", null)
        } else if (hasMissingWeeks) {
            diagnostics += info(CsvCodes.WEEK, "部分行未填写周次,按 1-" + totalWeeks + " 周处理", null)
        }

        val days = WeekMath.startOfWeek(today)
        diagnostics += info(CsvCodes.TERM, "学期开始日取导入当周周一: " + TimeFormat.date(days), null)

        val grouped = LinkedHashMap<String, MutableList<RowData>>()
        rows.forEach { row -> grouped.getOrPut(row.name) { mutableListOf() }.add(row) }
        val courses = mutableListOf<Course>()
        val courseByName = LinkedHashMap<String, Course>()
        var courseSequence = 0
        grouped.forEach { (name, items) ->
            val course = Course(
                id = COURSE_ID_PREFIX + (++courseSequence),
                timetableId = TIMETABLE_ID,
                name = name,
                shortName = items.firstNotNullOfOrNull { it.shortName.takeIf(String::isNotBlank) }.orEmpty(),
                teacher = items.firstNotNullOfOrNull { it.teacher.takeIf(String::isNotBlank) }.orEmpty(),
                colorKey = CourseColorAssigner.assign(courses),
            )
            courses += course
            courseByName[name] = course
        }
        val sessions = mutableListOf<Session>()
        var sessionSequence = 0
        rows.forEach { row ->
            val course = courseByName.getValue(row.name)
            val weeks = when {
                row.weeks != null -> WeekSet.of(row.weeks, totalWeeks)
                else -> WeekSet(1, totalWeeks)
            }
            sessions += Session(
                id = SESSION_ID_PREFIX + (++sessionSequence),
                courseId = course.id,
                weekday = row.weekday,
                startSection = row.startSection,
                endSection = row.endSection,
                weeks = weeks,
                location = row.location,
                teacher = row.teacher.takeIf { it.isNotBlank() && it != course.teacher }.orEmpty(),
                note = row.note,
            )
        }
        val timetable = Timetable(
            id = TIMETABLE_ID,
            name = FALLBACK_NAME,
            startEpochDay = days.toEpochDay(),
            totalWeeks = totalWeeks,
            sections = defaultSections(),
        )
        return AppData(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = timetable.id,
            timetables = listOf(timetable),
            courses = courses,
            sessions = sessions,
            events = emptyList(),
            settings = UserSettings(),
        )
    }

    private fun fieldOf(record: CsvRecord, index: Int?): String {
        if (index == null) return ""
        return record.fields.getOrNull(index)?.trim().orEmpty()
    }

    private fun parseSections(record: CsvRecord, columns: Map<Column, Int>): Pair<Int, Int>? {
        val startRaw = fieldOf(record, columns[Column.START])
        if (startRaw.isNotEmpty()) {
            val start = parseSectionNumber(startRaw) ?: return null
            val endRaw = fieldOf(record, columns[Column.END])
            val end = if (endRaw.isEmpty()) start else parseSectionNumber(endRaw) ?: return null
            if (start > end) return null
            return start to end
        }
        val combined = fieldOf(record, columns[Column.SECTIONS])
        if (combined.isEmpty()) return null
        val numbers = NUMBER.findAll(combined).mapNotNull { it.value.toIntOrNull() }.toList()
        if (numbers.isEmpty() || numbers.size > 2) return null
        val start = numbers.first()
        val end = numbers.getOrElse(1) { start }
        if (start !in 1..MAX_SECTION || end !in 1..MAX_SECTION || start > end) return null
        return start to end
    }

    private fun parseSectionNumber(raw: String): Int? {
        val value = NUMBER.find(raw)?.value?.toIntOrNull() ?: return null
        return value.takeIf { it in 1..MAX_SECTION }
    }

    private fun parseWeekday(raw: String): Int? {
        val text = raw.trim().lowercase()
        if (text.isEmpty()) return null
        WEEKDAYS[text]?.let { return it }
        val compact = text
            .removePrefix("星期")
            .removePrefix("周")
            .removePrefix("礼拜")
            .removePrefix("第")
            .removeSuffix("天")
        val digit = compact.toIntOrNull() ?: return null
        return digit.takeIf { it in 1..7 }
    }

    private fun error(code: String, message: String, location: String?): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String?): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun info(code: String, message: String, location: String?): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)
}
