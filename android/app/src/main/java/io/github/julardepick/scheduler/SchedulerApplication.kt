package io.github.julardepick.scheduler

import android.app.Application
import io.github.julardepick.scheduler.di.AppContainer

/* 应用入口,持有全局依赖容器 */
class SchedulerApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}