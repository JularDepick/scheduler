package io.github.julardepick.scheduler.data.transcode.wakeup

import io.github.julardepick.scheduler.data.model.Diagnostic

/* 作息表元数据段,记录节次归属与单节时长 */
data class WakeupTimeTableMeta(
    val id: Int?,
    val name: String,
    val sameLen: Boolean?,
    val courseLen: Int?,
)

/* 节次时刻段的一行,node 为原始节点号 */
data class WakeupTimeNode(
    val node: Int?,
    val startTime: String,
    val endTime: String,
    val timeTable: Int?,
)

/* 课表元数据段,承载课表名、学期开始日与总周数 */
data class WakeupTableMeta(
    val id: Int?,
    val name: String,
    val startDate: String,
    val maxWeek: Int?,
    val timeTable: Int?,
    val sundayFirst: Boolean?,
)

/* 课程定义段的一行,保留原始标识与配色 */
data class WakeupCourseDef(
    val id: Int?,
    val name: String,
    val color: String,
    val tableId: Int?,
    val credit: String,
    val note: String,
)

/* 排课明细段的一行,行号与序号用于定位问题 */
data class WakeupDetail(
    val line: Int,
    val index: Int,
    val courseRef: Int?,
    val day: Int?,
    val startNode: Int?,
    val step: Int?,
    val startWeek: Int?,
    val endWeek: Int?,
    val type: Int?,
    val room: String,
    val teacher: String,
    val ownTime: Boolean?,
    val startTime: String,
    val endTime: String,
    val tableId: Int?,
)

/* 五段中间模型,保留源文件原始取值,与主模型无关 */
data class WakeupDocument(
    val timeTable: WakeupTimeTableMeta?,
    val nodes: List<WakeupTimeNode>,
    val table: WakeupTableMeta?,
    val courses: List<WakeupCourseDef>,
    val details: List<WakeupDetail>,
    val diagnostics: List<Diagnostic>,
) {
    val blocking: List<Diagnostic>
        get() = diagnostics.filter { it.isBlocking }

    val usable: Boolean
        get() = table != null && blocking.isEmpty()
}
