package io.github.julardepick.scheduler.ui.agenda

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/* 日程页的一次性定位请求: 指向某一日期,进入页面后消费一次 */
internal object AgendaReveal {

    private var pendingEpochDay: Long? = null

    /* 请求版本号供已组合的日程页感知新的定位 */
    var version by mutableIntStateOf(0)
        private set

    fun request(epochDay: Long) {
        pendingEpochDay = epochDay
        version++
    }

    fun take(): Long? {
        val pending = pendingEpochDay
        pendingEpochDay = null
        return pending
    }
}
