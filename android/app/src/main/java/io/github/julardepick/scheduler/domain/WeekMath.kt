package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.Timetable
import java.time.Clock
import java.time.LocalDate

/* 周次与日期之间的换算规则,入参统一为课表实体 */
object WeekMath {

    /* 取当天日期 */
    fun today(clock: Clock = Clock.systemDefaultZone()): LocalDate = LocalDate.now(clock)

    /* 取某个日期所在周的周一 */
    fun startOfWeek(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    /* 取星期序号,1 为周一,7 为周日 */
    fun weekdayOf(date: LocalDate): Int = date.dayOfWeek.value

    /* 课表第一周的周一 */
    fun startDate(timetable: Timetable): LocalDate = LocalDate.ofEpochDay(timetable.startEpochDay)

    /* 计算日期属于课表的第几周,开学前为 0 或负数 */
    fun weekOf(date: LocalDate, startEpochDay: Long): Int {
        val diff = date.toEpochDay() - startEpochDay
        return Math.floorDiv(diff, WEEK_DAYS).toInt() + 1
    }

    /* 计算日期属于课表的第几周 */
    fun weekOf(timetable: Timetable, date: LocalDate): Int = weekOf(date, timetable.startEpochDay)

    /* 由周次与星期还原日期 */
    fun dateOf(week: Int, weekday: Int, startEpochDay: Long): LocalDate =
        LocalDate.ofEpochDay(startEpochDay + (week - 1) * WEEK_DAYS + (weekday - 1))

    /* 由周次与星期在指定课表中还原日期 */
    fun dateOf(timetable: Timetable, week: Int, weekday: Int): LocalDate =
        dateOf(week, weekday, timetable.startEpochDay)

    /* 某周周一的日期 */
    fun weekStart(timetable: Timetable, week: Int): LocalDate = dateOf(timetable, week, 1)

    /* 某周周一到周日的日期 */
    fun datesOf(timetable: Timetable, week: Int): List<LocalDate> =
        (1..WEEK_DAYS.toInt()).map { dateOf(timetable, week, it) }

    /* 当前所处周次,限制在课表范围内 */
    fun currentWeek(timetable: Timetable, clock: Clock = Clock.systemDefaultZone()): Int {
        val week = weekOf(today(clock), timetable.startEpochDay)
        val last = timetable.totalWeeks.coerceAtLeast(Timetable.MIN_TOTAL_WEEKS)
        return week.coerceIn(Timetable.MIN_TOTAL_WEEKS, last)
    }

    /* 某周是否在课表范围内 */
    fun isWeekInRange(timetable: Timetable, week: Int): Boolean = week in 1..timetable.totalWeeks

    private const val WEEK_DAYS: Long = 7L
}
