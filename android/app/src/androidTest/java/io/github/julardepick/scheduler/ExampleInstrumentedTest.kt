package io.github.julardepick.scheduler

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4

import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.*

/* 仪器测试,运行于已连接的设备 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        /* 校验被测应用的包名 */
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.github.julardepick.scheduler", appContext.packageName)
    }
}