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

    /* 完整日期时间 */
    fun dateTime(value: LocalDateTime): String = value.format(dateTimeFormatter)

    /* 日期 */
    fun date(value: LocalDate): String = value.format(dateFormatter)

    /* 月日 */
    fun monthDay(value: LocalDate): String = value.format(monthDayFormatter)

    /* 星期全称 */
    fun weekDay(value: LocalDate): String = value.format(weekDayFormatter)

    /* 由分钟数取时:分文本 */
    fun clock(minuteOfDay: Int): String {
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return "%02d:%02d".format(hour, minute)
    }
}