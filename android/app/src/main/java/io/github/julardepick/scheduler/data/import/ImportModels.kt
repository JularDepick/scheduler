package io.github.julardepick.scheduler.data.import

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic

/* 导入来源,识别顺序为私有格式、wakeup 备份、wakeup 日历 */
enum class ImportSource {
    /* 本应用私有格式 */
    PORTABLE,
    /* WakeUp 备份文件,按行分隔的五段 JSON */
    WAKEUP_BACKUP,
    /* WakeUp 导出的日历文件,内容为 VCALENDAR */
    WAKEUP_ICS,
    /* 无法识别 */
    UNKNOWN,
}

/* 标识冲突时的处理策略 */
enum class ImportStrategy {
    /* 冲突时重新生成标识并作为新增,内部引用同步重写 */
    MERGE,
    /* 同标识以导入项替换,其余新增 */
    OVERWRITE,
    /* 整表清空后写入 */
    REPLACE,
}

/* 单类实体的数量,用于计数与比较 */
data class ImportTally(
    val timetables: Int = 0,
    val courses: Int = 0,
    val sessions: Int = 0,
    val events: Int = 0,
) {
    val total: Int
        get() = timetables + courses + sessions + events

    operator fun plus(other: ImportTally): ImportTally = ImportTally(
        timetables = timetables + other.timetables,
        courses = courses + other.courses,
        sessions = sessions + other.sessions,
        events = events + other.events,
    )
}

/* 预览与结果共用的计数,按处理结果分组;removed 只统计被删除的现有数据 */
data class ImportCounts(
    val added: ImportTally = ImportTally(),
    val overwritten: ImportTally = ImportTally(),
    val skipped: ImportTally = ImportTally(),
    val removed: ImportTally = ImportTally(),
) {
    val isEmpty: Boolean
        get() = added.total + overwritten.total + skipped.total + removed.total == 0
}

/* 导入草稿: 来源结论与统一格式的数据,是解析后的唯一产物 */
data class ImportDraft(
    val source: ImportSource,
    val sourceLabel: String,
    val draftData: AppData?,
    val diagnostics: List<Diagnostic>,
    val blocking: List<Diagnostic>,
) {
    val usable: Boolean
        get() = draftData != null && blocking.isEmpty()
}

/* 预览: 草稿在本机数据上的应用结果,含计数与是否可应用 */
data class ImportPreview(
    val draft: ImportDraft,
    val strategy: ImportStrategy,
    val counts: ImportCounts,
    val diagnostics: List<Diagnostic>,
    val applicable: Boolean,
)

/* 应用结果 */
data class ImportResult(
    val applied: Boolean,
    val counts: ImportCounts,
    val message: String,
)
