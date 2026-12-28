package io.github.julardepick.scheduler.ui

/*
 * 标签页之外的全屏路由。所有二级页面集中在此声明,
 * 编码为单个字符串后由 rememberSaveable 保存,旋转与进程重建后保留整条返回栈。
 */
sealed interface AppRoute {

    data object CourseManage : AppRoute

    /* 课程编辑,标识为空表示新增;可带预填的星期与起始节次 */
    data class CourseEdit(
        val courseId: String?,
        val weekday: Int? = null,
        val startSection: Int? = null,
    ) : AppRoute

    data object Import : AppRoute

    data object SettingsTimetables : AppRoute

    data object SettingsTerm : AppRoute

    data object SettingsAppearance : AppRoute

    data object SettingsReminders : AppRoute

    data object SettingsData : AppRoute

    data object SettingsAbout : AppRoute

    data object ShareText : AppRoute
}

/* 路由编码为字符串,以竖线分隔栈内路由,以冒号分隔字段 */
internal fun encodeRoute(route: AppRoute): String = when (route) {
    AppRoute.CourseManage -> ROUTE_COURSE_MANAGE
    AppRoute.Import -> ROUTE_IMPORT
    AppRoute.SettingsTimetables -> ROUTE_SETTINGS_TIMETABLES
    AppRoute.SettingsTerm -> ROUTE_SETTINGS_TERM
    AppRoute.SettingsAppearance -> ROUTE_SETTINGS_APPEARANCE
    AppRoute.SettingsReminders -> ROUTE_SETTINGS_REMINDERS
    AppRoute.SettingsData -> ROUTE_SETTINGS_DATA
    AppRoute.SettingsAbout -> ROUTE_SETTINGS_ABOUT
    AppRoute.ShareText -> ROUTE_SHARE_TEXT
    is AppRoute.CourseEdit -> listOf(
        ROUTE_COURSE_EDIT,
        route.courseId.orEmpty(),
        route.weekday?.toString().orEmpty(),
        route.startSection?.toString().orEmpty(),
    ).joinToString(ROUTE_FIELD_SEPARATOR)
}

internal fun decodeRoute(text: String): AppRoute? {
    if (text == ROUTE_COURSE_MANAGE) return AppRoute.CourseManage
    if (text == ROUTE_IMPORT) return AppRoute.Import
    if (text == ROUTE_SETTINGS_TIMETABLES) return AppRoute.SettingsTimetables
    if (text == ROUTE_SETTINGS_TERM) return AppRoute.SettingsTerm
    if (text == ROUTE_SETTINGS_APPEARANCE) return AppRoute.SettingsAppearance
    if (text == ROUTE_SETTINGS_REMINDERS) return AppRoute.SettingsReminders
    if (text == ROUTE_SETTINGS_DATA) return AppRoute.SettingsData
    if (text == ROUTE_SETTINGS_ABOUT) return AppRoute.SettingsAbout
    if (text == ROUTE_SHARE_TEXT) return AppRoute.ShareText
    val parts = text.split(ROUTE_FIELD_SEPARATOR)
    if (parts.firstOrNull() == ROUTE_COURSE_EDIT) {
        return AppRoute.CourseEdit(
            courseId = parts.getOrNull(1)?.ifEmpty { null },
            weekday = parts.getOrNull(2)?.toIntOrNull(),
            startSection = parts.getOrNull(3)?.toIntOrNull(),
        )
    }
    return null
}

/* 整条返回栈编码为字符串,空栈为空串 */
internal fun encodeRouteStack(stack: List<AppRoute>): String =
    stack.joinToString(ROUTE_STACK_SEPARATOR) { encodeRoute(it) }

internal fun decodeRouteStack(text: String): List<AppRoute> {
    if (text.isEmpty()) return emptyList()
    return text.split(ROUTE_STACK_SEPARATOR).mapNotNull { decodeRoute(it) }
}

private const val ROUTE_COURSE_MANAGE = "manage"
private const val ROUTE_COURSE_EDIT = "course_edit"
private const val ROUTE_IMPORT = "import"
private const val ROUTE_SETTINGS_TIMETABLES = "settings_timetables"
private const val ROUTE_SETTINGS_TERM = "settings_term"
private const val ROUTE_SETTINGS_APPEARANCE = "settings_appearance"
private const val ROUTE_SETTINGS_REMINDERS = "settings_reminders"
private const val ROUTE_SETTINGS_DATA = "settings_data"
private const val ROUTE_SETTINGS_ABOUT = "settings_about"
private const val ROUTE_SHARE_TEXT = "share_text"
private const val ROUTE_FIELD_SEPARATOR = ":"
private const val ROUTE_STACK_SEPARATOR = "|"
