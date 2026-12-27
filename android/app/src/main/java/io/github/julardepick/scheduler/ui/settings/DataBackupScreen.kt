package io.github.julardepick.scheduler.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

/*
 * 数据与备份页: 集中导入、导出、撤销、清空与加载异常详情。
 * 导入入口只在本页与空态次要动作出现,导出只在本页。
 */
@Composable
fun DataBackupScreen(
    repository: SchedulerRepository,
    importService: ImportService,
    codecs: CodecRegistry,
    onImport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onShareText: (() -> Unit)? = null,
) {
    val data by repository.data.collectAsState()
    val loadResult by repository.loadResult.collectAsState()
    val changeCount by repository.changeCount.collectAsState()
    val readOnly by repository.readOnly.collectAsState()
    val message = LocalAppMessage.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val canUndo = remember(changeCount) { importService.hasUndo() }
    var choosingFormat by rememberSaveable { mutableStateOf(false) }
    var choosingScope by rememberSaveable { mutableStateOf(false) }
    var exportTimetableId by rememberSaveable { mutableStateOf<String?>(null) }
    var clearingData by rememberSaveable { mutableStateOf(false) }
    var exportRequest by remember { mutableStateOf<ScheduleCodec?>(null) }
    var pendingExport by remember { mutableStateOf<CodecWrite?>(null) }
    var pendingCodecId by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val document = pendingExport
        val codecId = pendingCodecId
        pendingExport = null
        pendingCodecId = null
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null || document == null) {
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(document.text.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException(REASON_NOT_WRITABLE)
                }.exceptionOrNull()?.message.orEmpty()
            }
            if (failure.isEmpty()) {
                message.show("已导出 " + document.fileName)
            } else {
                message.show(
                    text = "导出失败: " + failure,
                    actionLabel = "重试",
                    onAction = { exportRequest = codecs.exportable.firstOrNull { it.id == codecId } },
                    tone = MessageTone.Danger,
                )
            }
        }
    }

    /* 导出请求先落到状态,再由下面的副作用组装文本并交给系统文件选择器 */
    LaunchedEffect(exportRequest) {
        val codec = exportRequest ?: return@LaunchedEffect
        exportRequest = null
        runCatching {
            val snapshot = repository.snapshot()
            val document = codec.write(snapshot, exportTimetableId, OffsetDateTime.now())
            pendingExport = document
            pendingCodecId = codec.id
            exportLauncher.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = document.mimeType
                    putExtra(Intent.EXTRA_TITLE, document.fileName)
                },
            )
        }.onFailure { failure ->
            pendingExport = null
            pendingCodecId = null
            message.show(
                text = "无法打开导出: " + (failure.message.orEmpty().ifBlank { "未知错误" }),
                tone = MessageTone.Danger,
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(title = "数据与备份", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl),
        ) {
            SettingsGroup(label = "数据概览") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                ) {
                    Text(
                        text = "课表 " + data.timetables.size + " 张 · 课程 " + data.courses.size +
                            " 门 · 课次 " + data.sessions.size + " 条 · 日程 " + data.events.size + " 条",
                        style = typography.body,
                        color = colors.onSurface,
                    )
                    Text(
                        text = if (readOnly) "当前为只读状态,修改不会保存" else "数据仅保存在本机",
                        style = typography.caption,
                        color = if (readOnly) colors.danger else colors.onSurfaceVariant,
                    )
                }
            }
            SettingsGroup(label = "导入与分享") {
                AppListRow(
                    title = "导入文件",
                    subtitle = "选择文件后先预览再写入",
                    onClick = onImport,
                    onClickLabel = "导入文件",
                )
                if (onShareText != null) {
                    AppDivider()
                    AppListRow(
                        title = "文本分享与口令",
                        subtitle = "生成课程表文本摘要或口令,也可粘贴口令导入",
                        onClick = onShareText,
                        onClickLabel = "打开文本分享与口令",
                    )
                }
            }
            SettingsGroup(label = "导出") {
                AppListRow(
                    title = "导出课表",
                    subtitle = formatListText(codecs.exportable),
                    onClick = {
                        val activeId = timetable?.id
                        if (data.timetables.size <= 1) {
                            exportTimetableId = activeId
                            choosingFormat = true
                        } else {
                            choosingScope = true
                        }
                    },
                    onClickLabel = "导出课表",
                )
            }
            if (canUndo) {
                SettingsGroup(label = "导入撤销") {
                    AppListRow(
                        title = "撤销上次导入",
                        subtitle = "再次编辑后失效",
                        trailing = {
                            AppTextButton(
                                label = "撤销",
                                onClick = {
                                    scope.launch {
                                        val undone = importService.undo()
                                        message.show(if (undone) "已撤销导入" else "撤销不可用")
                                    }
                                },
                                tone = AppTextTone.Accent,
                            )
                        },
                    )
                }
            }
            SettingsGroup(label = "清空") {
                AppListRow(
                    title = if (readOnly) "另存原文件并重新开始" else "清空数据",
                    subtitle = if (readOnly) {
                        "把不可读的原文件另存到 corrupt 目录后以空数据开始"
                    } else {
                        "删除全部课程、课次与日程,保留学期设置与节次时间"
                    },
                    trailing = {
                        AppTextButton(
                            label = if (readOnly) "另存" else "清空",
                            onClick = { clearingData = true },
                            tone = AppTextTone.Danger,
                        )
                    },
                )
            }
            if (notice != null) {
                SettingsGroup(label = "加载状态") {
                    Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
                        LoadNoticeCard(notice = notice)
                    }
                }
            }
        }
    }

    if (choosingFormat) {
        ExportFormatDialog(
            formats = codecs.exportable,
            onDismiss = { choosingFormat = false },
            onSelect = { codec ->
                choosingFormat = false
                exportRequest = codec
            },
        )
    }

    if (choosingScope) {
        ExportScopeDialog(
            timetableName = timetable?.name.orEmpty(),
            timetableId = timetable?.id,
            timetableCount = data.timetables.size,
            onDismiss = { choosingScope = false },
            onSelect = { id ->
                exportTimetableId = id
                choosingScope = false
                choosingFormat = true
            },
        )
    }

    if (clearingData) {
        ClearDataDialog(
            courseCount = data.courses.size,
            sessionCount = data.sessions.size,
            eventCount = data.events.size,
            rejected = readOnly,
            onDismiss = { clearingData = false },
            onConfirm = {
                val previous = repository.snapshot()
                clearingData = false
                if (readOnly) {
                    /* 只读态下清空即另存原文件后重新开始,不提供撤销 */
                    scope.launch {
                        val archived = repository.resetRejectedData()
                        if (archived != null) {
                            message.show("已清空数据,原文件已另存为 " + archived.name)
                        } else {
                            message.show(
                                text = "清空失败: 原文件未能另存,数据保持不变",
                                tone = MessageTone.Danger,
                            )
                        }
                    }
                } else {
                    repository.replaceAll(
                        previous.copy(courses = emptyList(), sessions = emptyList(), events = emptyList()),
                    )
                    message.showUndo(
                        text = "已清空 课程 " + previous.courses.size + " 门、课次 " +
                            previous.sessions.size + " 条、日程 " + previous.events.size + " 条",
                        onUndo = { repository.replaceAll(previous) },
                    )
                }
            },
        )
    }
}

/* 导出格式的说明文本,清单来自注册表 */
private fun formatListText(formats: List<ScheduleCodec>): String =
    if (formats.isEmpty()) "没有可导出的格式" else "可选 " + formats.joinToString("、") { it.displayName }

/* 导出格式选择,选中后交给系统文件选择器 */
@Composable
private fun ExportFormatDialog(
    formats: List<ScheduleCodec>,
    onDismiss: () -> Unit,
    onSelect: (ScheduleCodec) -> Unit,
) {
    val colors = LocalSemanticColors.current
    AppDialog(
        title = "选择导出格式",
        onDismissRequest = onDismiss,
        dismissLabel = "关闭",
    ) {
        formats.forEach { codec ->
            AppListRow(
                title = codec.displayName,
                onClick = { onSelect(codec) },
                onClickLabel = "导出为 " + codec.displayName,
            )
        }
        if (formats.isEmpty()) {
            Text(
                text = "没有可导出的格式",
                style = LocalAppTypography.current.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 导出范围选择: 当前课表与全部课表 */
@Composable
private fun ExportScopeDialog(
    timetableName: String,
    timetableId: String?,
    timetableCount: Int,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppDialog(
        title = "选择导出范围",
        onDismissRequest = onDismiss,
        dismissLabel = "关闭",
    ) {
        AppListRow(
            title = "当前课表",
            subtitle = timetableName.ifEmpty { "未命名课表" },
            onClick = { onSelect(timetableId) },
            onClickLabel = "导出当前课表",
        )
        AppListRow(
            title = "全部课表",
            subtitle = "共 " + timetableCount + " 张课表",
            onClick = { onSelect(null) },
            onClickLabel = "导出全部课表",
        )
        Text(
            text = "导出全部课表时,日程一并写入同一份文件。",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
    }
}

/* 清空数据确认: 需输入确认词,并写明影响范围 */
@Composable
private fun ClearDataDialog(
    courseCount: Int,
    sessionCount: Int,
    eventCount: Int,
    rejected: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var word by rememberSaveable { mutableStateOf("") }
    val matched = word.trim() == CLEAR_WORD
    AppDialog(
        title = if (rejected) "另存并重新开始" else "清空数据",
        onDismissRequest = onDismiss,
        confirmLabel = if (rejected) "另存并继续" else "清空",
        onConfirm = onConfirm,
        confirmEnabled = matched,
        destructive = true,
    ) {
        Text(
            text = if (rejected) {
                "当前数据文件来自更新版本,无法读取。清空会先把原文件另存到 corrupt 目录," +
                    "再以空数据重新开始,原文件不会被删除。"
            } else {
                "将删除 课程 " + courseCount + " 门、课次 " + sessionCount +
                    " 条、日程 " + eventCount + " 条,学期设置与节次时间保留。"
            },
            style = typography.caption,
            color = colors.onSurface,
        )
        TextInput(
            value = word,
            onValueChange = { word = it },
            label = "输入「" + CLEAR_WORD + "」以继续",
            placeholder = CLEAR_WORD,
            errorText = if (word.isNotEmpty() && !matched) "需与确认词一致" else null,
        )
    }
}

private const val CLEAR_WORD = "清空"
private const val REASON_NOT_WRITABLE = "目标文件不可写"
