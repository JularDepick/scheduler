package io.github.julardepick.scheduler.domain

import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.CourseColorKey

/* 撞色治理: 只在创建课程时分配配色键,结果确定且不随其他课程增删改变 */
object CourseColorAssigner {

    /* 未占用的键优先,全部占用时取占用最少的键,次数相同时按键清单顺序 */
    fun assign(courses: Collection<Course>): String {
        val usage = counts(courses)
        return CourseColorKey.all.firstOrNull { usage[it] == 0 } ?: leastUsed(usage)
    }

    /* 统计各配色键的占用数量,未知键归一到默认键 */
    fun counts(courses: Collection<Course>): Map<String, Int> {
        val usage = LinkedHashMap<String, Int>()
        CourseColorKey.all.forEach { usage[it] = 0 }
        courses.forEach { course ->
            val key = CourseColorKey.normalize(course.colorKey)
            usage[key] = (usage[key] ?: 0) + 1
        }
        return usage
    }

    /* 取占用最少的键,平局取清单中靠前者 */
    private fun leastUsed(usage: Map<String, Int>): String =
        CourseColorKey.all.reduce { best, key ->
            if ((usage[key] ?: 0) < (usage[best] ?: 0)) key else best
        }
}
