package io.github.julardepick.scheduler.ui.today

/* 今日页的一次性定位请求: 指向具体课次或日期,进入页面后消费一次 */
internal data class TodayRevealRequest(
    val sessionId: String? = null,
    val epochDay: Long? = null,
)

internal object TodayReveal {

    private var request: TodayRevealRequest? = null

    fun request(sessionId: String? = null, epochDay: Long? = null) {
        request = TodayRevealRequest(sessionId = sessionId, epochDay = epochDay)
    }

    fun take(): TodayRevealRequest? {
        val pending = request
        request = null
        return pending
    }
}
