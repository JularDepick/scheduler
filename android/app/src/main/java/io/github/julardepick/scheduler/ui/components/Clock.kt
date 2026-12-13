package io.github.julardepick.scheduler.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime

/*
 * 组合期时钟。界面中所有依赖当前时刻的状态(今天、当前节次、已结束)统一从这里取,
 * 每 30 秒推进一次,跨节次与跨天都能自动刷新,避免各页面各写一套时钟。
 */
@Composable
fun rememberNow(tickMillis: Long = CLOCK_TICK_MILLIS): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(tickMillis) {
        while (true) {
            delay(tickMillis)
            now = LocalDateTime.now()
        }
    }
    return now
}

/* 当天日期,随时钟推进 */
@Composable
fun rememberToday(): LocalDate = rememberNow().toLocalDate()

/* 时钟推进间隔,与节次粒度匹配 */
private const val CLOCK_TICK_MILLIS: Long = 30_000L