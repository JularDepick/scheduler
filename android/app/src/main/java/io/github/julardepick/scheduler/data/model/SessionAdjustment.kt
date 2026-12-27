package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 日期级覆盖类型: 停课只移除当日,调课把当日课次改到目标日期与时间 */
@Serializable
enum class AdjustmentKind {
    CANCEL,
    RESCHEDULE,
}

/*
 * 日期级调课/停课记录,以课次与原始日期定位;
 * 目标日期缺失时按停课处理,目标节次与时间可分别省略。
 */
@Serializable
data class SessionAdjustment(
    val id: String,
    val sessionId: String,
    /* 课次原本发生的日期,纪元日 */
    val originalEpochDay: Long,
    val kind: AdjustmentKind = AdjustmentKind.CANCEL,
    /* 调课目标日期,纪元日 */
    val targetEpochDay: Long? = null,
    val targetStartSection: Int? = null,
    val targetEndSection: Int? = null,
    val targetStartMinute: Int? = null,
    val targetEndMinute: Int? = null,
    val note: String = "",
) {
    val isCancel: Boolean
        get() = kind == AdjustmentKind.CANCEL

    /* 目标时间可用的显式范围 */
    val targetRange: ClockRange?
        get() {
            val start = targetStartMinute ?: return null
            val end = targetEndMinute ?: return null
            val range = ClockRange(start, end)
            return range.takeIf { it.isValid }
        }

    /* 有效调课需要目标日期 */
    val isEffectiveReschedule: Boolean
        get() = kind == AdjustmentKind.RESCHEDULE && targetEpochDay != null
}
