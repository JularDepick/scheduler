package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.AppData
import java.time.LocalDate

/* 某周单日的展示数据: 星期序号、日期与按日解析结果 */
data class WeekDay(
    val weekday: Int,
    val date: LocalDate,
    val schedule: DaySchedule,
)

/*
 * 周视图逐日取数: 内部只调用 DayScheduleQuery.of,与今日、提醒、组件共用同一套
 * 调停课与时间覆盖解析;TimetableQuery.weekBlocks 保留原语义供既有测试与聚合使用。
 */
object WeekScheduleQuery {

    /* 某课表某周七天的课次,日期按开学日与周次换算;课表缺失时为空列表 */
    fun daysOf(data: AppData, timetableId: String, week: Int): List<WeekDay> {
        val timetable = data.timetables.firstOrNull { it.id == timetableId } ?: return emptyList()
        return (1..WEEK_DAYS).map { weekday ->
            val date = WeekMath.dateOf(timetable, week, weekday)
            WeekDay(
                weekday = weekday,
                date = date,
                schedule = DayScheduleQuery.of(data, timetableId, date),
            )
        }
    }

    private const val WEEK_DAYS = 7
}
