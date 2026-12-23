package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 周次奇偶约束 */
@Serializable
enum class WeekParity {
    /* 每周都生效 */
    ALL,
    /* 仅单周生效 */
    ODD,
    /* 仅双周生效 */
    EVEN,
}

/* 生效周次集合: 区间内按奇偶筛选,再并入区间外的补充周次 */
@Serializable
data class WeekSet(
    val start: Int = 1,
    val end: Int = 1,
    val parity: WeekParity = WeekParity.ALL,
    /* 区间之外的补充周次,升序且不与区间重叠 */
    val extra: List<Int> = emptyList(),
) {
    /* 展开为升序去重的周次列表 */
    fun weeks(): List<Int> {
        val lo = start.coerceAtLeast(1)
        val hi = end.coerceAtMost(Timetable.MAX_TOTAL_WEEKS)
        val base = if (lo > hi) emptyList() else (lo..hi).filter { matchesParity(it) }
        return (base + extra).filter { it >= 1 }.distinct().sorted()
    }

    /* 判断指定周是否生效 */
    fun contains(week: Int): Boolean {
        if (week in extra) return true
        if (week < start || week > end) return false
        return matchesParity(week)
    }

    fun count(): Int = weeks().size

    fun isEmpty(): Boolean = weeks().isEmpty()

    /* 越界截断并化为唯一表示,空集回落为单周 1 */
    fun normalize(totalWeeks: Int = Timetable.MAX_TOTAL_WEEKS): WeekSet = of(weeks(), totalWeeks)

    /* 取两个集合的并集,结果已规范化 */
    fun union(other: WeekSet): WeekSet {
        val limit = maxOf(
            start,
            end,
            other.start,
            other.end,
            extra.maxOrNull() ?: 0,
            other.extra.maxOrNull() ?: 0,
            Timetable.MIN_TOTAL_WEEKS,
        ).coerceAtMost(Timetable.MAX_TOTAL_WEEKS)
        return of(weeks() + other.weeks(), limit)
    }

    /* 可读文本,如 1-16 周、1-15 周(单)、3-5,7 周 */
    fun describe(): String {
        val list = weeks()
        if (list.isEmpty()) return "无周次"
        val canonical = of(list, list.last())
        val range = if (canonical.start == canonical.end) {
            "${canonical.start}"
        } else {
            "${canonical.start}-${canonical.end}"
        }
        val body = if (canonical.extra.isEmpty()) range else range + "," + canonical.extra.joinToString(",")
        val suffix = when (canonical.parity) {
            WeekParity.ALL -> ""
            WeekParity.ODD -> "(单)"
            WeekParity.EVEN -> "(双)"
        }
        return "$body 周$suffix"
    }

    private fun matchesParity(week: Int): Boolean = when (parity) {
        WeekParity.ALL -> true
        WeekParity.ODD -> week % 2 != 0
        WeekParity.EVEN -> week % 2 == 0
    }

    companion object {
        /* 由任意周次构造唯一表示,越界元素丢弃,空集回落为单周 1 */
        fun of(weeks: Collection<Int>, totalWeeks: Int = Timetable.MAX_TOTAL_WEEKS): WeekSet {
            /* 非正数总周数视为不限,避免把有效周次误截为空集 */
            val limit = if (totalWeeks <= 0) Timetable.MAX_TOTAL_WEEKS else totalWeeks
            return canonical(weeks.filter { it in 1..limit }.distinct().sorted())
        }

        private fun canonical(weeks: List<Int>): WeekSet {
            if (weeks.isEmpty()) return WeekSet(1, 1, WeekParity.ALL)
            val lo = weeks.first()
            val hi = weeks.last()
            val span = (lo..hi).toList()
            if (weeks == span) return WeekSet(lo, hi, WeekParity.ALL)
            if (weeks == span.filter { it % 2 != 0 }) return WeekSet(lo, hi, WeekParity.ODD)
            if (weeks == span.filter { it % 2 == 0 }) return WeekSet(lo, hi, WeekParity.EVEN)
            val run = longestRun(weeks)
            return WeekSet(run.first(), run.last(), WeekParity.ALL, weeks.filterNot { it in run })
        }

        /* 取首个最长连续段,保证同一集合的规范化结果唯一 */
        private fun longestRun(weeks: List<Int>): List<Int> {
            var bestStart = 0
            var bestLength = 0
            var index = 0
            while (index < weeks.size) {
                var tail = index
                while (tail + 1 < weeks.size && weeks[tail + 1] == weeks[tail] + 1) tail++
                val length = tail - index + 1
                if (length > bestLength) {
                    bestLength = length
                    bestStart = index
                }
                index = tail + 1
            }
            return weeks.subList(bestStart, bestStart + bestLength)
        }
    }
}
