package io.github.julardepick.scheduler.ui.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.data.import.ImportCounts
import io.github.julardepick.scheduler.data.import.ImportDraft
import io.github.julardepick.scheduler.data.import.ImportPreview
import io.github.julardepick.scheduler.data.import.ImportResult
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.import.ImportStrategy
import io.github.julardepick.scheduler.data.import.ImportTally
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.ui.components.AppMessageHost
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * 导入页,分选择文件、预览与结果三态。
 * 三态共用同一版式: 顶部标题、可滚动内容与贴底动作条;预览显示识别结论、计数、
 * 按级别分组的问题清单与策略选择,阻断时只保留问题清单与关闭。
 */
@Composable
fun ImportScreen(
    importService: ImportService,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val message = LocalAppMessage.current
    val colors = LocalSemanticColors.current
    var stage by remember { mutableStateOf<ImportStage>(ImportStage.Picking) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val payload = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream -> stream.readBytes() }
                    }.getOrNull()
                }
                if (payload == null) {
                    busy = false
                    stage = ImportStage.Failed("无法读取所选文件")
                    return@launch
                }
                val fileName = withContext(Dispatchers.IO) { displayNameOf(context, uri) }
                val draft = importService.inspect(payload, fileName)
                busy = false
                stage = ImportStage.Reviewing(draft = draft, strategy = ImportStrategy.MERGE)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        ImportHeader(onClose = onClose)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (val current = stage) {
                ImportStage.Picking -> ImportPicker(
                    busy = busy,
                    onPick = { picker.launch(arrayOf(ANY_MIME_TYPE)) },
                )

                is ImportStage.Reviewing -> ImportReview(
                    draft = current.draft,
                    strategy = current.strategy,
                    preview = remember(current.draft, current.strategy) {
                        importService.preview(current.draft, current.strategy)
                    },
                    busy = busy,
                    onStrategyChange = { strategy ->
                        stage = ImportStage.Reviewing(draft = current.draft, strategy = strategy)
                    },
                    onApply = { preview ->
                        busy = true
                        scope.launch {
                            val result = importService.apply(preview)
                            busy = false
                            if (result.applied) {
                                stage = ImportStage.Applied(result)
                                message.show(
                                    text = result.message.ifBlank { "导入完成" },
                                    actionLabel = "撤销",
                                    onAction = { undoImport(importService, scope, message) },
                                )
                            } else {
                                message.show(result.message.ifBlank { "导入未写入" })
                            }
                        }
                    },
                    onClose = onClose,
                )

                is ImportStage.Applied -> ImportResultView(
                    result = current.result,
                    busy = busy,
                    onUndo = {
                        busy = true
                        scope.launch {
                            val undone = importService.undo()
                            busy = false
                            if (undone) {
                                stage = ImportStage.Picking
                                message.show("已撤销导入")
                            } else {
                                message.show("撤销不可用")
                            }
                        }
                    },
                    onClose = onClose,
                )

                is ImportStage.Failed -> ImportFailure(
                    message = current.message,
                    onRetry = { stage = ImportStage.Picking },
                )
            }
        }
        AuthorFooter()
    }
}

/* 导入页的界面态: 选择文件、预览与结果,失败态用于文件不可读 */
private sealed interface ImportStage {
    data object Picking : ImportStage
    data class Reviewing(val draft: ImportDraft, val strategy: ImportStrategy) : ImportStage
    data class Applied(val result: ImportResult) : ImportStage
    data class Failed(val message: String) : ImportStage
}

/* 顶部标题与关闭出口 */
@Composable
private fun ImportHeader(onClose: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(text = "导入课表", style = typography.title, color = colors.onSurface)
                Text(
                    text = "选择文件后先预览,确认后再写入",
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClose) {
                Text(text = "关闭", style = typography.label)
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/* 三态共用的版式: 内容区在上,动作条贴底,两者之间用细线分隔 */
@Composable
private fun StageScaffold(
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            content = content,
        )
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/* 选择文件态,给出支持范围与选择入口 */
@Composable
private fun ImportPicker(busy: Boolean, onPick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    StageScaffold(
        content = { EmptyHint(text = PICK_HINT) },
        actions = {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(PROGRESS_SIZE),
                    strokeWidth = StrokeWidth.accentBar,
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = "正在读取文件",
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            PrimaryButton(
                label = "选择文件",
                enabled = !busy,
                onClick = onPick,
            )
        },
    )
}

/* 预览态: 识别结论、计数、问题清单、策略选择与应用出口 */
@Composable
private fun ImportReview(
    draft: ImportDraft,
    strategy: ImportStrategy,
    preview: ImportPreview,
    busy: Boolean,
    onStrategyChange: (ImportStrategy) -> Unit,
    onApply: (ImportPreview) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val blocked = !preview.applicable
    val diagnostics = remember(draft, preview) {
        (draft.diagnostics + preview.diagnostics).distinct()
    }

    StageScaffold(
        content = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                item {
                    SectionCard(title = "识别结论") {
                        Text(
                            text = draft.sourceLabel,
                            style = typography.body,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (blocked) "文件存在阻断问题,不会写入任何数据" else "可继续选择策略后导入",
                            style = typography.caption,
                            color = if (blocked) colors.danger else colors.onSurfaceVariant,
                        )
                    }
                }
                if (!blocked) {
                    item {
                        SectionCard(title = "将写入的数量") {
                            CountTable(counts = preview.counts)
                        }
                    }
                }
                if (diagnostics.isNotEmpty()) {
                    item {
                        SectionCard(title = "问题清单") {
                            DiagnosticGroups(diagnostics = diagnostics)
                        }
                    }
                }
                if (!blocked) {
                    item {
                        SectionCard(title = "冲突策略") {
                            ImportStrategy.entries.forEachIndexed { position, option ->
                                if (position > 0) HorizontalDivider(color = colors.outlineVariant)
                                StrategyRow(
                                    strategy = option,
                                    selected = option == strategy,
                                    onSelect = { onStrategyChange(option) },
                                )
                            }
                            if (strategy == ImportStrategy.REPLACE) {
                                Text(
                                    text = "将删除现有 " + tallyText(preview.counts.removed),
                                    style = typography.caption,
                                    color = colors.danger,
                                )
                            }
                        }
                    }
                }
            }
        },
        actions = {
            TextButton(onClick = onClose) {
                Text(text = "关闭", style = typography.label)
            }
            Spacer(modifier = Modifier.weight(1f))
            when {
                blocked -> Text(
                    text = "仅可关闭",
                    style = typography.caption,
                    color = colors.danger,
                )

                strategy == ImportStrategy.REPLACE -> ConfirmActionButton(
                    label = "清空并导入",
                    confirmLabel = "确认清空并导入",
                    onConfirm = { onApply(preview) },
                )

                else -> PrimaryButton(
                    label = if (busy) "正在导入" else "导入",
                    enabled = !busy,
                    onClick = { onApply(preview) },
                )
            }
        },
    )
}

/* 结果态: 写入数量与撤销出口 */
@Composable
private fun ImportResultView(
    result: ImportResult,
    busy: Boolean,
    onUndo: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    StageScaffold(
        content = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = if (result.applied) "导入完成" else "导入未写入",
                            style = typography.heading,
                            color = colors.onSurface,
                        )
                        Text(
                            text = result.message,
                            style = typography.body,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                item {
                    SectionCard(title = "写入数量") {
                        CountTable(counts = result.counts)
                    }
                }
            }
        },
        actions = {
            TextButton(onClick = onUndo, enabled = result.applied && !busy) {
                Text(text = "撤销导入", style = typography.label, color = colors.danger)
            }
            Spacer(modifier = Modifier.weight(1f))
            PrimaryButton(label = "完成", onClick = onClose)
        },
    )
}

/* 读取失败态,只保留重试与关闭 */
@Composable
private fun ImportFailure(message: String, onRetry: () -> Unit) {
    StageScaffold(
        content = { EmptyHint(text = message) },
        actions = {
            Spacer(modifier = Modifier.weight(1f))
            PrimaryButton(label = "重新选择文件", onClick = onRetry)
        },
    )
}

/* 分区卡片,面板圆角加一条细描边 */
@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.panel)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceVariant)
            .border(StrokeWidth.hairline, colors.outlineVariant, shape)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(text = title, style = typography.heading, color = colors.onSurface)
        content()
    }
}

/* 主操作按钮,底色取今天强调色 */
@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(Radii.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accentToday,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
    ) {
        Text(text = label, style = typography.label)
    }
}

/* 计数表: 首列是类别,其余四列为实体数量 */
@Composable
private fun CountTable(counts: ImportCounts) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = COUNT_LABEL_HEADER,
                style = typography.micro,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(COUNT_LABEL_WEIGHT),
            )
            COUNT_COLUMN_HEADERS.forEach { header ->
                Text(
                    text = header,
                    style = typography.micro,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        CountTableRow(label = "新增", tally = counts.added)
        CountTableRow(label = "覆盖", tally = counts.overwritten)
        CountTableRow(label = "跳过", tally = counts.skipped)
        CountTableRow(label = "删除", tally = counts.removed)
    }
}

/* 计数表的一行,零值淡化以免干扰有效数字 */
@Composable
private fun CountTableRow(label: String, tally: ImportTally) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = typography.caption,
            color = colors.onSurface,
            modifier = Modifier.weight(COUNT_LABEL_WEIGHT),
        )
        CountCell(value = tally.timetables)
        CountCell(value = tally.courses)
        CountCell(value = tally.sessions)
        CountCell(value = tally.events)
    }
}

/* 计数单元格,数字居中 */
@Composable
private fun RowScope.CountCell(value: Int) {
    val colors = LocalSemanticColors.current
    Text(
        text = value.toString(),
        style = LocalAppTypography.current.caption,
        color = if (value == 0) colors.onSurfaceVariant else colors.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f),
    )
}

/* 单个策略选项,选中后立即重算预览 */
@Composable
private fun StrategyRow(
    strategy: ImportStrategy,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (selected) colors.todayTint else Color.Transparent,
                shape = RoundedCornerShape(Radii.xs),
            )
            .clickable(onClick = onSelect)
            .padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = strategyText(strategy),
                style = typography.body,
                color = colors.onSurface,
            )
            Text(
                text = strategyDescription(strategy),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 按级别分组的问题清单,预览与设置页共用 */
@Composable
fun DiagnosticGroups(diagnostics: List<Diagnostic>, modifier: Modifier = Modifier) {
    val typography = LocalAppTypography.current
    val groups = remember(diagnostics) {
        DiagnosticLevel.entries.mapNotNull { level ->
            val items = diagnostics.filter { it.level == level }
            if (items.isEmpty()) null else level to items
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        groups.forEach { (level, items) ->
            val accent = levelColor(level)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = levelLabel(level) + " " + items.size + " 条",
                    style = typography.label,
                    color = accent,
                )
                items.forEach { diagnostic ->
                    Text(
                        text = diagnosticText(diagnostic),
                        style = typography.caption,
                        color = accent,
                        modifier = Modifier.padding(start = Spacing.md),
                    )
                }
            }
        }
    }
}

/* 诊断级别名称 */
fun levelLabel(level: DiagnosticLevel): String = when (level) {
    DiagnosticLevel.ERROR -> "错误"
    DiagnosticLevel.WARNING -> "提示"
    DiagnosticLevel.INFO -> "信息"
}

/* 诊断级别的语义色 */
@Composable
fun levelColor(level: DiagnosticLevel): Color {
    val colors = LocalSemanticColors.current
    return when (level) {
        DiagnosticLevel.ERROR -> colors.danger
        DiagnosticLevel.WARNING -> colors.accentConflict
        DiagnosticLevel.INFO -> colors.onSurfaceVariant
    }
}

/* 单条诊断的展示文本,位置附加在说明之后 */
fun diagnosticText(diagnostic: Diagnostic): String {
    val location = diagnostic.location
    return if (location.isNullOrBlank()) {
        diagnostic.message
    } else {
        diagnostic.message + " (" + location + ")"
    }
}

/* 计数的一行文本 */
fun tallyText(tally: ImportTally): String =
    "课表 " + tally.timetables + " · 课程 " + tally.courses +
        " · 课次 " + tally.sessions + " · 日程 " + tally.events

/* 策略名称 */
private fun strategyText(strategy: ImportStrategy): String = when (strategy) {
    ImportStrategy.MERGE -> "合并"
    ImportStrategy.OVERWRITE -> "覆盖"
    ImportStrategy.REPLACE -> "替换"
}

/* 策略说明 */
private fun strategyDescription(strategy: ImportStrategy): String = when (strategy) {
    ImportStrategy.MERGE -> "冲突标识重新生成后作为新增,现有数据保留"
    ImportStrategy.OVERWRITE -> "同标识以导入项替换,其余作为新增"
    ImportStrategy.REPLACE -> "清空现有课表与日程后写入导入内容"
}

/* 撤销动作,供提示条动作与结果态共用 */
private fun undoImport(
    importService: ImportService,
    scope: CoroutineScope,
    message: AppMessageHost,
) {
    scope.launch {
        val undone = importService.undo()
        message.show(if (undone) "已撤销导入" else "撤销不可用")
    }
}

/* 从文件选择结果取展示用文件名,取不到时返回空 */
private fun displayNameOf(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index < 0) null else cursor.getString(index)
        }

/* 文件选择兜底类型,容纳扩展名未知的备份与日历文件 */
private const val ANY_MIME_TYPE = "*/*"

private const val PICK_HINT = "选择课表文件,格式自动识别"

/* 计数表的表头与列权重,首列承载类别名 */
private const val COUNT_LABEL_HEADER = "类别"
private const val COUNT_LABEL_WEIGHT = 1.6f
private val COUNT_COLUMN_HEADERS = listOf("课表", "课程", "课次", "日程")

/* 进度指示的固定尺寸 */
private val PROGRESS_SIZE = Spacing.lg
