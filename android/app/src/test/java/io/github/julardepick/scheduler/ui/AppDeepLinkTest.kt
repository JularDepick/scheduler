package io.github.julardepick.scheduler.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* 深链携带参数: 空判定、单字段触发与标签加课次日期组合 */
class AppDeepLinkTest {

    @Test
    fun defaultLinkIsEmpty() {
        val link = AppDeepLink()

        assertTrue(link.isEmpty)
        assertEquals(null, link.tab)
        assertEquals(null, link.courseId)
        assertEquals(null, link.sessionId)
        assertEquals(null, link.week)
        assertEquals(null, link.epochDay)
    }

    @Test
    fun anySingleFieldMakesLinkNonEmpty() {
        assertFalse(AppDeepLink(tab = AppTab.TODAY).isEmpty)
        assertFalse(AppDeepLink(courseId = "c-1").isEmpty)
        assertFalse(AppDeepLink(sessionId = "sn-1").isEmpty)
        assertFalse(AppDeepLink(week = 3).isEmpty)
        assertFalse(AppDeepLink(epochDay = 20454L).isEmpty)
    }

    @Test
    fun combinedLinkKeepsAllFields() {
        val link = AppDeepLink(
            tab = AppTab.TODAY,
            sessionId = "sn-1",
            epochDay = 20454L,
        )

        assertFalse(link.isEmpty)
        assertEquals(AppTab.TODAY, link.tab)
        assertEquals("sn-1", link.sessionId)
        assertEquals(20454L, link.epochDay)
    }
}
