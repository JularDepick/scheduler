package io.github.julardepick.scheduler.data.migration

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.model.ScheduleEvent
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Session
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekSet
import io.github.julardepick.scheduler.data.model.defaultSections
import io.github.julardepick.scheduler.data.store.BackupRotator
import kotlinx.serialization.json.Json
import java.io.File

/*
 * 旧单层结构到三层结构的一次性迁移。
 * 顺序固定为 备份、建课表、分组、生成课程与课次、重写日程、守恒校验、落盘;
 * 任一环节失败都不写主文件,同一份旧数据重复迁移得到相同结果。
 */
class LegacyMigration(
    private val backups: BackupRotator,
    private val legacyVersion: Int = LEGACY_VERSION,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /* 写入由调用方提供,返回 false 表示落盘失败,此时不报告成功 */
    fun migrate(sourceText: String, sourceFile: File?, write: (AppData) -> Boolean): MigrationOutcome {
        val legacy = runCatching { json.decodeFromString(LegacyAppData.serializer(), sourceText) }
            .getOrElse {
                return MigrationOutcome.Failure(
                    diagnostics = listOf(error(MigrationCodes.INVALID, "旧数据无法解析为已知结构")),
                    backupFile = null,
                    message = "旧数据无法解析",
                )
            }
        val backupFile = if (sourceFile != null) {
            backups.backup(sourceFile, legacyVersion)
        } else {
            backups.backupText(sourceText, legacyVersion)
        }
        if (backupFile == null) {
            return MigrationOutcome.Failure(
                diagnostics = listOf(error(MigrationCodes.BACKUP, "迁移前备份失败,已放弃迁移")),
                backupFile = null,
                message = "迁移前备份失败",
            )
        }
        val draft = runCatching { build(legacy) }.getOrElse { cause ->
            return MigrationOutcome.Failure(
                diagnostics = listOf(error(MigrationCodes.INVALID, cause.message ?: "旧数据转换失败")),
                backupFile = backupFile,
                message = cause.message ?: "旧数据转换失败",
            )
        }
        val violation = verify(draft, legacy)
        if (violation != null) {
            return MigrationOutcome.Failure(
                diagnostics = draft.diagnostics + error(MigrationCodes.CONSERVATION, violation),
                backupFile = backupFile,
                message = violation,
            )
        }
        if (!write(draft.data)) {
            return MigrationOutcome.Failure(
                diagnostics = draft.diagnostics + error(MigrationCodes.WRITE, "迁移结果写入失败,主文件保持原样"),
                backupFile = backupFile,
                message = "迁移结果写入失败",
            )
        }
        return MigrationOutcome.Success(
            data = draft.data,
            report = MigrationReport(
                backupFile = backupFile,
                timetableCount = draft.data.timetables.size,
                courseCount = draft.data.courses.size,
                sessionCount = draft.data.sessions.size,
                eventCount = draft.data.events.size,
                deduplicatedSessionCount = draft.deduplicatedCount,
                clearedEventLinkCount = draft.clearedCount,
                diagnostics = draft.diagnostics,
            ),
        )
    }

    private fun build(legacy: LegacyAppData): Draft {
        val diagnostics = mutableListOf<Diagnostic>()
        val totalWeeks = legacy.term.totalWeeks
            .coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS)
        if (totalWeeks != legacy.term.totalWeeks) {
            diagnostics += warning(MigrationCodes.WEEKS, "学期总周数越界,已截断为 $totalWeeks 周")
        }
        val timetable = Timetable(
            id = TIMETABLE_ID,
            name = legacy.term.name.trim().ifEmpty { DEFAULT_TIMETABLE_NAME },
            startEpochDay = legacy.term.startEpochDay,
            totalWeeks = totalWeeks,
            sections = sectionsOf(legacy.term.sections, diagnostics),
        )
        val groups = LinkedHashMap<String, MutableList<LegacyCourse>>()
        legacy.courses.forEach { record ->
            groups.getOrPut(groupKey(record)) { mutableListOf() }.add(record)
        }
        val courses = mutableListOf<Course>()
        val sessions = mutableListOf<Session>()
        val ownerByLegacyId = HashMap<String, String>()
        var deduplicated = 0
        groups.values.forEach { members ->
            val ordered = members.sortedBy { it.id }
            val head = ordered.first()
            val course = Course(
                id = head.id,
                timetableId = timetable.id,
                name = head.name.trim(),
                teacher = head.teacher.trim(),
                note = ordered.firstOrNull { it.note.isNotBlank() }?.note?.trim().orEmpty(),
                colorKey = colorKeyOf(head.colorIndex),
            )
            courses += course
            val seen = LinkedHashSet<SessionKey>()
            ordered.forEach { record ->
                ownerByLegacyId[record.id] = course.id
                val session = sessionOf(record, course.id, totalWeeks, diagnostics)
                val key = SessionKey(
                    weekday = session.weekday,
                    startSection = session.startSection,
                    endSection = session.endSection,
                    location = session.location,
                    weeks = session.weeks,
                )
                if (seen.add(key)) {
                    sessions += session
                } else {
                    deduplicated++
                    diagnostics += info(
                        MigrationCodes.DEDUP,
                        "完全相同的课次已合并: ${record.name.trim()} ${record.weekday} 第 ${record.startSection}-${record.endSection} 节",
                        record.id,
                    )
                }
            }
        }
        var cleared = 0
        val events = legacy.events.map { record ->
            val raw = record.courseId
            val mapped = if (raw.isNullOrBlank()) null else ownerByLegacyId[raw]
            if (!raw.isNullOrBlank() && mapped == null) {
                cleared++
                diagnostics += warning(MigrationCodes.EVENT_CLEARED, "日程引用的课程不存在,已置空", record.id)
            }
            ScheduleEvent(
                id = record.id,
                title = record.title,
                epochDay = record.epochDay,
                startMinute = record.startMinute,
                endMinute = record.endMinute,
                note = record.note,
                done = record.done,
                courseId = mapped,
            )
        }
        val data = AppData(
            schemaVersion = AppData.CURRENT_SCHEMA_VERSION,
            activeTimetableId = timetable.id,
            timetables = listOf(timetable),
            courses = courses,
            sessions = sessions,
            events = events,
            settings = UserSettings(
                dynamicColor = legacy.settings.dynamicColor,
                followSystemDark = legacy.settings.followSystemDark,
                darkTheme = legacy.settings.darkTheme,
                showWeekend = legacy.settings.showWeekend,
            ),
        )
        return Draft(
            data = data,
            groupCount = groups.size,
            deduplicatedCount = deduplicated,
            clearedCount = cleared,
            diagnostics = diagnostics,
        )
    }

    /* 守恒校验不通过即视为迁移失败,不允许半份数据落盘 */
    private fun verify(draft: Draft, legacy: LegacyAppData): String? {
        if (draft.data.timetables.size != 1) return "课表数量不为 1"
        if (draft.data.courses.size != draft.groupCount) return "课程数与分组数不一致"
        val expectedSessions = legacy.courses.size - draft.deduplicatedCount
        if (draft.data.sessions.size != expectedSessions) return "课次数与旧记录数减去去重数不一致"
        if (draft.data.events.size != legacy.events.size) return "日程条数发生变化"
        val courseIds = draft.data.courses.map { it.id }.toSet()
        if (draft.data.events.any { it.courseId != null && it.courseId !in courseIds }) {
            return "日程仍引用不存在的课程"
        }
        return null
    }

    private fun sessionOf(
        record: LegacyCourse,
        courseId: String,
        totalWeeks: Int,
        diagnostics: MutableList<Diagnostic>,
    ): Session {
        val start = record.startSection.coerceAtLeast(1)
        return Session(
            id = SESSION_PREFIX + record.id,
            courseId = courseId,
            weekday = record.weekday.coerceIn(1, 7),
            startSection = start,
            endSection = record.endSection.coerceAtLeast(start),
            weeks = weekSetOf(record.weeks, totalWeeks, diagnostics, record.id),
            location = record.location.trim(),
        )
    }

    private fun weekSetOf(
        range: LegacyWeekRange,
        totalWeeks: Int,
        diagnostics: MutableList<Diagnostic>,
        location: String,
    ): WeekSet {
        val parity = when (range.parity.trim().uppercase()) {
            "ODD" -> WeekParity.ODD
            "EVEN" -> WeekParity.EVEN
            else -> WeekParity.ALL
        }
        val raw = WeekSet(range.start, range.end, parity)
        val normalized = raw.normalize(totalWeeks)
        if (normalized.weeks() != raw.weeks()) {
            diagnostics += warning(MigrationCodes.WEEKS, "周次越界,已截断为 ${normalized.describe()}", location)
        }
        return normalized
    }

    /* 节次按位置重建序号 1..n,旧序号不作依据 */
    private fun sectionsOf(
        sections: List<LegacySection>,
        diagnostics: MutableList<Diagnostic>,
    ): List<SectionSlot> {
        if (sections.isEmpty()) {
            diagnostics += info(MigrationCodes.SECTIONS, "旧数据缺少节次时间,已回落为默认节次")
            return defaultSections()
        }
        return sections.mapIndexed { index, slot ->
            val start = slot.startMinute.coerceIn(0, 1439)
            SectionSlot(index + 1, start, slot.endMinute.coerceIn(start + 1, 1440))
        }
    }

    private fun groupKey(record: LegacyCourse): String =
        normalizeText(record.name) + GROUP_SEPARATOR + normalizeText(record.teacher)

    /* 去首尾空白、全角空格转半角、连续空白折叠 */
    private fun normalizeText(raw: String): String =
        raw.replace('\u3000', ' ').trim().replace(WHITESPACE, " ")

    private fun colorKeyOf(index: Int): String =
        CourseColorKey.all[Math.floorMod(index, CourseColorKey.all.size)]

    private fun error(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.ERROR, code, message, location)

    private fun warning(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.WARNING, code, message, location)

    private fun info(code: String, message: String, location: String? = null): Diagnostic =
        Diagnostic(DiagnosticLevel.INFO, code, message, location)

    /* 课次去重键,不含标识与课程,课程维度由分组保证 */
    private data class SessionKey(
        val weekday: Int,
        val startSection: Int,
        val endSection: Int,
        val location: String,
        val weeks: WeekSet,
    )

    private data class Draft(
        val data: AppData,
        val groupCount: Int,
        val deduplicatedCount: Int,
        val clearedCount: Int,
        val diagnostics: List<Diagnostic>,
    )

    private companion object {
        val WHITESPACE: Regex = Regex("\\s+")
    }
}

/* 迁移结果,失败时主文件保持原样 */
sealed interface MigrationOutcome {
    data class Success(val data: AppData, val report: MigrationReport) : MigrationOutcome

    data class Failure(
        val diagnostics: List<Diagnostic>,
        val backupFile: File?,
        val message: String,
    ) : MigrationOutcome
}

/* 迁移报告随加载结论返回,供界面展示迁移数量与提示 */
data class MigrationReport(
    val backupFile: File?,
    val timetableCount: Int,
    val courseCount: Int,
    val sessionCount: Int,
    val eventCount: Int,
    val deduplicatedSessionCount: Int,
    val clearedEventLinkCount: Int,
    val diagnostics: List<Diagnostic>,
)

/* 迁移诊断码,与导入诊断码分开,便于界面归类 */
object MigrationCodes {
    const val INVALID: String = "migration.legacy.invalid"
    const val BACKUP: String = "migration.backup"
    const val CONSERVATION: String = "migration.conservation"
    const val WRITE: String = "migration.write"
    const val WEEKS: String = "migration.weeks"
    const val SECTIONS: String = "migration.sections"
    const val DEDUP: String = "migration.session.dedup"
    const val EVENT_CLEARED: String = "migration.event.cleared"
}

/* 迁移产出的固定标识前缀与旧版本标记,保证重复迁移结果一致 */
internal const val TIMETABLE_ID: String = "tt-1"
internal const val SESSION_PREFIX: String = "sn-"
internal const val DEFAULT_TIMETABLE_NAME: String = "默认课表"
internal const val LEGACY_VERSION: Int = 0
internal const val GROUP_SEPARATOR: String = "\u001F"
