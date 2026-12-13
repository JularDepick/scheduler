package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.TermSettings
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

/* 周次与日期之间的换算规则 */
object WeekMath {

    /* 取当天日期 */
    fun today(clock: Clock = Clock.systemDefaultZone()): LocalDate = LocalDate.now(clock)

    /* 取某个日期所在周的周一 */
    fun startOfWeek(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    /* 取星期序号,1 为周一,7 为周日 */
    fun weekdayOf(date: LocalDate): Int = date.dayOfWeek.value

    /* 计算日期属于学期的第几周,开学前为 0 或负数 */
    fun weekOf(date: LocalDate, termStartEpochDay: Long): Int {
        val diff = date.toEpochDay() - termStartEpochDay
        val week = Math.floorDiv(diff, 7L).toInt() + 1
        return week
    }

    /* 由周次与星期还原日期 */
    fun dateOf(week: Int, weekday: Int, termStartEpochDay: Long): LocalDate =
        LocalDate.ofEpochDay(termStartEpochDay + (week - 1) * 7L + (weekday - 1))

    /* 当前所处周次,限制在学期范围内 */
    fun currentWeek(term: TermSettings, clock: Clock = Clock.systemDefaultZone()): Int {
        val week = weekOf(today(clock), term.startEpochDay)
        return week.coerceIn(1, term.totalWeeks)
    }

    /* 某周某天是否有课程 */
    fun coursesOf(courses: List<Course>, week: Int, weekday: Int): List<Course> =
        courses.filter { it.weekday == weekday && it.weeks.contains(week) }

    /* 某周是否在学期范围内 */
    fun isWeekInTerm(term: TermSettings, week: Int): Boolean = week in 1..term.totalWeeks
}