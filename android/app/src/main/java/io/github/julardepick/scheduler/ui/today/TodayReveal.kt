package io.github.julardepick.scheduler.ui.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/* 今日页的一次性定位请求: 指向具体课次或日期,进入页面后消费一次 */
internal data class TodayRevealRequest(
    val sessionId: String? = null,
    val epochDay: Long? = null,
)

internal object TodayReveal {

    private var request: TodayRevealRequest? = null

    /* 请求版本号供已组合的今日页感知新的定位 */
    var version by mutableIntStateOf(0)
        private set

    fun request(sessionId: String? = null, epochDay: Long? = null) {
        request = TodayRevealRequest(sessionId = sessionId, epochDay = epochDay)
        version++
    }

    fun take(): TodayRevealRequest? {
        val pending = request
        request = null
        return pending
    }
}
