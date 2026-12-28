package io.github.julardepick.scheduler.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/* 全屏路由编解码: 单路由往返、返回栈整体保存、非法项丢弃与分享路由 */
class AppRouteTest {

    private val objectRoutes: List<AppRoute> = listOf(
        AppRoute.CourseManage,
        AppRoute.Import,
        AppRoute.SettingsTimetables,
        AppRoute.SettingsTerm,
        AppRoute.SettingsAppearance,
        AppRoute.SettingsReminders,
        AppRoute.SettingsData,
        AppRoute.SettingsAbout,
        AppRoute.ShareText,
    )

    @Test
    fun objectRoutesRoundTrip() {
        objectRoutes.forEach { route ->
            assertEquals(route, decodeRoute(encodeRoute(route)))
        }
    }

    @Test
    fun courseEditRoundTripsAllFieldCombinations() {
        val edits = listOf(
            AppRoute.CourseEdit(courseId = null),
            AppRoute.CourseEdit(courseId = "c-1"),
            AppRoute.CourseEdit(courseId = "c-1", weekday = 2, startSection = 3),
            AppRoute.CourseEdit(courseId = null, weekday = 5),
            AppRoute.CourseEdit(courseId = "c-2", startSection = 4),
        )

        edits.forEach { route ->
            assertEquals(route, decodeRoute(encodeRoute(route)))
        }
    }

    @Test
    fun routeStackRoundTripsIncludingShareText() {
        val stack = objectRoutes + listOf(
            AppRoute.CourseEdit(courseId = "c-9", weekday = 1, startSection = 2),
        )

        assertEquals(stack, decodeRouteStack(encodeRouteStack(stack)))
        assertEquals(emptyList<AppRoute>(), decodeRouteStack(""))
        assertEquals("", encodeRouteStack(emptyList()))
    }

    @Test
    fun unknownOrMalformedEntriesAreDropped() {
        assertNull(decodeRoute("unknown"))
        assertNull(decodeRoute(""))
        assertEquals(
            AppRoute.CourseEdit(courseId = "c-1", weekday = null, startSection = null),
            decodeRoute("course_edit:c-1:bad:value"),
        )
        val mixed = encodeRoute(AppRoute.Import) + "|broken|" + encodeRoute(AppRoute.ShareText)
        assertEquals(listOf(AppRoute.Import, AppRoute.ShareText), decodeRouteStack(mixed))
    }
}
