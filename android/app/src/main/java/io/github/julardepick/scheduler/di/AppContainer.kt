package io.github.julardepick.scheduler.di

import android.content.Context
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.JsonFileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/* 应用级依赖容器,集中装配仓库与存储 */
class AppContainer(context: Context) {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val store = JsonFileStore(File(context.filesDir, DATA_FILE_NAME))

    val repository: SchedulerRepository = SchedulerRepository(store, applicationScope)

    private companion object {
        /* 数据文件名 */
        const val DATA_FILE_NAME = "scheduler-data.json"
    }
}