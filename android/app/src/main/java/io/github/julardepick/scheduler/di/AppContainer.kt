package io.github.julardepick.scheduler.di

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.ContentCodec
import io.github.julardepick.scheduler.data.store.JsonFileStore
import io.github.julardepick.scheduler.data.store.StorageLayout
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.data.transcode.csv.CsvScheduleCodec
import io.github.julardepick.scheduler.data.transcode.ics.IcsCodec
import io.github.julardepick.scheduler.data.transcode.passphrase.PassphraseCodec
import io.github.julardepick.scheduler.data.transcode.privateformat.PrivateFormatCodec
import io.github.julardepick.scheduler.data.transcode.wakeup.WakeupCodec
import io.github.julardepick.scheduler.reminder.ReminderReceiver
import io.github.julardepick.scheduler.reminder.ReminderScheduler
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.widget.refreshAllWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/* 应用级依赖容器,集中装配存储、仓库、转码组件与服务 */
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

    /* 转码组件在此装配,顺序即识别顺序,首个可导入且可导出的组件为默认格式 */
    val codecRegistry: CodecRegistry = CodecRegistry(
        listOf(
            PrivateFormatCodec(exportService),
            IcsCodec(),
            WakeupCodec(),
            CsvScheduleCodec(),
            PassphraseCodec(),
        ),
    )

    val importService: ImportService = ImportService(repository, codecRegistry)

    /* 夜间模式与字号变化只对已注册接收器可见,组件据此重取配色 */
    private val appearanceReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshAllWidgets(context)
        }
    }

    init {
        ReminderReceiver.ensureChannel(context)
        applicationScope.launch {
            repository.load()
            ReminderScheduler.reschedule(context, repository.snapshot())
        }
        /* 数据落盘后立即刷新组件与提醒,不必等待周期更新 */
        applicationScope.launch {
            repository.changeCount.drop(1).collect {
                refreshAllWidgets(context)
                ReminderScheduler.reschedule(context, repository.snapshot())
            }
        }
        ContextCompat.registerReceiver(
            context,
            appearanceReceiver,
            IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}
