package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 诊断级别,决定是否阻断后续流程 */
@Serializable
enum class DiagnosticLevel {
    /* 文件不可用或必需信息无法映射,中止 */
    ERROR,
    /* 该条或该字段被跳过或降级,其余可继续 */
    WARNING,
    /* 语义被忽略或归一,不影响结果 */
    INFO,
}

/* 一条诊断,位置取行号或 JSON 路径 */
@Serializable
data class Diagnostic(
    val level: DiagnosticLevel,
    val code: String,
    val message: String,
    val location: String? = null,
) {
    val isBlocking: Boolean
        get() = level == DiagnosticLevel.ERROR
}

/* 诊断码常量,按来源分组 */
object DiagnosticCodes {
    const val WAKEUP_LINE_COUNT: String = "wakeup.line.count"
    const val WAKEUP_JSON_INVALID: String = "wakeup.json.invalid"
    const val WAKEUP_TABLE_MISSING: String = "wakeup.table.missing"
    const val WAKEUP_SECTION_EMPTY: String = "wakeup.section.empty"
    const val WAKEUP_COURSE_UNKNOWN: String = "wakeup.course.unknown"
    const val WAKEUP_DETAIL_WEEKDAY: String = "wakeup.detail.weekday"
    const val WAKEUP_DETAIL_NODE: String = "wakeup.detail.node"
    const val WAKEUP_DETAIL_WEEK: String = "wakeup.detail.week"
    const val WAKEUP_DETAIL_TIME: String = "wakeup.detail.time"
    const val WAKEUP_DETAIL_STEP: String = "wakeup.detail.step"
    const val WAKEUP_TABLE_FILTERED: String = "wakeup.table.filtered"
    const val WAKEUP_COLOR_UNMATCHED: String = "wakeup.color.unmatched"
    const val WAKEUP_STARTDATE_WEEKDAY: String = "wakeup.startdate.weekday"
    const val WAKEUP_SUNDAY_FIRST_IGNORED: String = "wakeup.sundayFirst.ignored"

    const val PORTABLE_ENVELOPE: String = "portable.envelope"
    const val PORTABLE_VERSION: String = "portable.version"
    const val PORTABLE_REFERENCE: String = "portable.reference"
    const val PORTABLE_DUPLICATE: String = "portable.duplicate"
    const val PORTABLE_RANGE: String = "portable.range"
    const val PORTABLE_UNKNOWN: String = "portable.unknown"
}
