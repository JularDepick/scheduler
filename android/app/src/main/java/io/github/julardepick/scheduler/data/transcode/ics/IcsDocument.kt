package io.github.julardepick.scheduler.data.transcode.ics

import io.github.julardepick.scheduler.data.model.Diagnostic
import java.time.LocalDate

/* 日历来源的诊断码,与 wakeup 备份的诊断码分开 */
object IcsCodes {
    const val CALENDAR: String = "wakeup.ics.calendar"
    const val EVENT: String = "wakeup.ics.event"
    const val TIME: String = "wakeup.ics.time"
    const val SECTION: String = "wakeup.ics.section"
    const val WEEK: String = "wakeup.ics.week"
    const val START_DATE: String = "wakeup.ics.startDate"
}

/* 事件时刻,按本地墙钟理解,分钟为空表示全天 */
data class IcsDateTime(
    val date: LocalDate,
    val minuteOfDay: Int?,
) {
    val allDay: Boolean
        get() = minuteOfDay == null
}

/* 重复规则,只保留周次换算需要的取值 */
data class IcsRule(
    val interval: Int = 1,
    val until: LocalDate? = null,
    val count: Int? = null,
    /* 每周重复的星期集合,1 为周一;为空表示沿用起始日的星期 */
    val byDay: List<Int> = emptyList(),
)

/* 单个课程事件,line 为展开后的行号,用于定位问题 */
data class IcsEvent(
    val line: Int,
    val summary: String,
    val location: String,
    val description: String,
    val start: IcsDateTime?,
    val end: IcsDateTime?,
    val rule: IcsRule?,
)

/* 日历中间模型,与主模型无关 */
data class IcsDocument(
    val productId: String,
    val events: List<IcsEvent>,
    val diagnostics: List<Diagnostic>,
) {
    val blocking: List<Diagnostic>
        get() = diagnostics.filter { it.isBlocking }

    val usable: Boolean
        get() = events.isNotEmpty() && blocking.isEmpty()
}
