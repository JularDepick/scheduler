package io.github.julardepick.scheduler.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/* 时间与日期的展示格式,统一在此定义 */
object TimeFormat {

    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss+HH:mm")
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val monthDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
    private val weekDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE")

    /* HH:mm 的解析格式,小时允许一位 */
    private val clockPattern: Regex = Regex("(\\d{1,2}):(\\d{2})")

    /* 完整日期时间 */
    fun dateTime(value: LocalDateTime): String = value.format(dateTimeFormatter)

    /* 日期 */
    fun date(value: LocalDate): String = value.format(dateFormatter)

    /* 月日 */
    fun monthDay(value: LocalDate): String = value.format(monthDayFormatter)

    /* 中文月日,如 12月14日 */
    fun monthDayLabel(value: LocalDate): String =
        value.monthValue.toString() + "月" + value.dayOfMonth + "日"

    /* 星期全称 */
    fun weekDay(value: LocalDate): String = value.format(weekDayFormatter)

    /* 由分钟数取时:分文本 */
    fun clock(minuteOfDay: Int): String {
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return "%02d:%02d".format(hour, minute)
    }

    /* 由起止分钟数取时间段文本 */
    fun clockRange(startMinute: Int, endMinute: Int): String =
        clock(startMinute) + RANGE_SEPARATOR + clock(endMinute)

    /* 解析时:分文本为当天分钟数,取值非法或格式不符时为空 */
    fun parseClock(text: String): Int? {
        val match = clockPattern.matchEntire(text.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..MAX_HOUR || minute !in 0..MAX_MINUTE) return null
        return hour * MINUTES_PER_HOUR + minute
    }

    private const val MAX_HOUR: Int = 23
    private const val MAX_MINUTE: Int = 59
    private const val MINUTES_PER_HOUR: Int = 60
    private const val RANGE_SEPARATOR: String = "-"
}
