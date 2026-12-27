package io.github.julardepick.scheduler.ui.agenda

/* 日程页的一次性定位请求: 指向某一日期,进入页面后消费一次 */
internal object AgendaReveal {

    private var pendingEpochDay: Long? = null

    fun request(epochDay: Long) {
        pendingEpochDay = epochDay
    }

    fun take(): Long? {
        val pending = pendingEpochDay
        pendingEpochDay = null
        return pending
    }
}
