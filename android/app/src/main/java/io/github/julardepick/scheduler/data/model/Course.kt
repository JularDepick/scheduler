package io.github.julardepick.scheduler.data.model

import kotlinx.serialization.Serializable

/* 课程,承载课次共有的属性 */
@Serializable
data class Course(
    val id: String,
    val timetableId: String,
    val name: String,
    /* 别名,窄列优先展示 */
    val shortName: String = "",
    val teacher: String = "",
    val note: String = "",
    val colorKey: String = CourseColorKey.DEFAULT,
) {
    /* 窄列与列表共用的展示名 */
    val displayName: String
        get() = shortName.ifEmpty { name }
}
