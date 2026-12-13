package io.github.julardepick.scheduler.data.import

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic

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
    val sourceId: String,
    val sourceLabel: String,
    val draftData: AppData?,
    val diagnostics: List<Diagnostic>,
    /* 草稿是否携带界面偏好,整表替换时据此决定是否写入 */
    val carriesSettings: Boolean = false,
) {
    val blocking: List<Diagnostic>
        get() = diagnostics.filter { it.isBlocking }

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
