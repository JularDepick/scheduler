package io.github.julardepick.scheduler.di

import android.content.Context
import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.ContentCodec
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.data.store.StorageLayout
import io.github.julardepick.scheduler.ui.AppMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/* 应用级依赖容器,集中装配存储、迁移与仓库 */
class AppContainer(
    context: Context,
    /* 内容区编解码,默认使用便携格式,使主文件与导出文件结构一致 */
    contentCodec: ContentCodec = PortableContentCodec(),
) {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /* 主文件、备份与损坏文件均位于应用内部存储,路径由布局统一拼装 */
    private val layout = StorageLayout(context.filesDir)

    private val store = JsonFileStore(layout, contentCodec)

    val repository: SchedulerRepository = SchedulerRepository(store, applicationScope)

    val exportService: ExportService = ExportService(
        appName = AppMetadata.APP_NAME,
        appVersion = AppMetadata.APP_VERSION,
        platform = "android",
    )

    val importService: ImportService = ImportService(repository)

    init {
        applicationScope.launch { repository.load() }
    }
}
