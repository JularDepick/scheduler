package io.github.julardepick.scheduler.ui.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.ui.LocalExitGuard
import io.github.julardepick.scheduler.ui.components.AppButton
import io.github.julardepick.scheduler.ui.components.AppButtonTone
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppMessageHost
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.EmptyHint
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * 导入页。三态共用同一版式: 顶部标题与状态行、中部可滚动内容、底部固定动作;
 * 退出统一走返回确认通道,不再同时保留上下两个关闭出口。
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
    val guard = LocalExitGuard.current
    var draft by remember { mutableStateOf<ImportDraft?>(null) }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var strategy by rememberSaveable { mutableStateOf(ImportStrategy.MERGE) }
    var pickedUri by rememberSaveable { mutableStateOf<String?>(null) }
    var loadedUri by remember { mutableStateOf<String?>(null) }

    /* 预览态存在未写入的草稿,退出前需要确认 */
    LaunchedEffect(draft) { guard.setDirty(draft != null) }
    DisposableEffect(Unit) { onDispose { guard.setDirty(false) } }

    fun close() = guard.requestExit(onClose)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri.toString()
            result = null
            failure = null
        }
    }

    /* 选择结果或旋转后的还原都经同一入口读取,读到后立即识别 */
    LaunchedEffect(pickedUri) {
        val uriText = pickedUri ?: return@LaunchedEffect
        if (uriText == loadedUri) return@LaunchedEffect
        loadedUri = uriText
        val uri = Uri.parse(uriText)
        busy = true
        val payload = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    CodecText.readBytesLimited(stream)
                }
            }.getOrNull()
        }
        if (payload == null) {
            busy = false
            draft = null
            failure = "无法读取所选文件"
            return@LaunchedEffect
        }
        val fileName = withContext(Dispatchers.IO) { displayNameOf(context, uri) }
        draft = importService.inspect(payload, fileName)
        failure = null
        result = null
        busy = false
    }

    /* 草稿或策略变化时重算预览,预览不写入任何数据 */
    val preview = remember(draft, strategy) {
        val current = draft
        if (current == null) null else importService.preview(current, strategy)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        AppTopBar(title = "导入", onBack = { close() })
        Text(
            text = statusTextOf(draft, result, failure, busy),
            style = LocalAppTypography.current.caption,
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                start = Spacing.pageHorizontal,
                end = Spacing.pageHorizontal,
                bottom = Spacing.sm,
            ),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val currentResult = result
            val currentDraft = draft
            when {
                currentResult != null -> ImportResultBody(result = currentResult)
                currentDraft != null -> ImportReviewBody(
                    draft = currentDraft,
                    preview = preview,
                    strategy = strategy,
                    onStrategyChange = { strategy = it },
                )
                failure != null -> EmptyHint(text = failure.orEmpty())
                else -> EmptyHint(text = "尚未选择文件")
            }
        }
        AppDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
        ) {
            ImportActions(
                busy = busy,
                draft = draft,
                preview = preview,
                result = result,
                failure = failure,
                onPick = { picker.launch(arrayOf(ANY_MIME_TYPE)) },
                onClose = { close() },
                onApply = { target ->
                    busy = true
                    scope.launch {
                        runCatching { importService.apply(target) }
                            .onSuccess { applied ->
                                busy = false
                                if (applied.applied) {
                                    result = applied
                                    draft = null
                                    message.showUndo(
                                        text = applied.message.ifBlank { "导入完成" },
                                        onUndo = { undoImport(importService, scope, message) },
                                    )
                                } else {
                                    message.show(applied.message.ifBlank { "导入未写入" })
                                }
                            }
                            .onFailure { failure ->
                                busy = false
                                message.show(
                                    text = "导入失败: " + (failure.message.orEmpty().ifBlank { "未知错误" }),
                                    tone = MessageTone.Danger,
                                )
                            }
                    }
                },
                onUndo = {
                    busy = true
                    scope.launch {
                        runCatching { importService.undo() }
                            .onSuccess { undone ->
                                busy = false
                                if (undone) {
                                    result = null
                                    draft = null
                                    pickedUri = null
                                    loadedUri = null
                                    message.show("已撤销导入")
                                } else {
                                    message.show("撤销不可用")
                                }
                            }
                            .onFailure { failure ->
                                busy = false
                                message.show(
                                    text = "撤销失败: " + (failure.message.orEmpty().ifBlank { "未知错误" }),
                                    tone = MessageTone.Danger,
                                )
                            }
                    }
                },
            )
        }
    }
}

/* 底部动作条按当前态给出唯一的主动作 */
@Composable
private fun RowScope.ImportActions(
    busy: Boolean,
    draft: ImportDraft?,
    preview: ImportPreview?,
    result: ImportResult?,
    failure: String?,
    onPick: () -> Unit,
    onClose: () -> Unit,
    onApply: (ImportPreview) -> Unit,
    onUndo: () -> Unit,
) {
    val currentPreview = preview
    val blocked = currentPreview != null && !currentPreview.applicable
    when {
        result != null -> {
            AppTextButton(
                label = "撤销导入",
                onClick = onUndo,
                tone = AppTextTone.Danger,
                enabled = result.applied && !busy,
            )
            Spacer(modifier = Modifier.weight(1f))
            AppButton(label = "完成", onClick = onClose)
        }

        draft != null && currentPreview != null -> {
            AppTextButton(label = "关闭", onClick = onClose)
            Spacer(modifier = Modifier.weight(1f))
            when {
                blocked -> Unit

                currentPreview.strategy == ImportStrategy.REPLACE -> ConfirmActionButton(
                    label = "清空并导入",
                    confirmLabel = "确认清空并导入",
                    onConfirm = { onApply(currentPreview) },
                )

                else -> AppButton(
                    label = if (busy) "正在导入" else "导入",
                    onClick = { onApply(currentPreview) },
                    enabled = !busy,
                )
            }
        }

        draft != null -> {
            AppTextButton(label = "关闭", onClick = onClose)
            Spacer(modifier = Modifier.weight(1f))
            AppButton(label = "导入", onClick = {}, enabled = false, tone = AppButtonTone.Secondary)
        }

        else -> {
            if (failure != null) AppTextButton(label = "关闭", onClick = onClose)
            Spacer(modifier = Modifier.weight(1f))
            AppButton(
                label = if (failure != null) "重新选择文件" else "选择文件",
                onClick = onPick,
                enabled = !busy,
            )
        }
    }
}

/* 预览态主体: 识别结论、计数、问题清单与冲突策略 */
@Composable
private fun ImportReviewBody(
    draft: ImportDraft,
    preview: ImportPreview?,
    strategy: ImportStrategy,
    onStrategyChange: (ImportStrategy) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val blocked = preview != null && !preview.applicable
    val diagnostics = remember(draft, preview) {
        (draft.diagnostics + preview?.diagnostics.orEmpty()).distinct()
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.pageHorizontal, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item {
            ImportSection(label = "识别结论") {
                Text(
                    text = draft.sourceLabel,
                    style = typography.body,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (blocked) "存在阻断问题,不会写入任何数据" else "可写入,选择策略后导入",
                    style = typography.caption,
                    color = if (blocked) colors.danger else colors.onSurfaceVariant,
                )
            }
        }
        if (preview != null && !blocked) {
            item { ImportSection(label = "将写入的数量") { CountTable(counts = preview.counts) } }
        }
        if (diagnostics.isNotEmpty()) {
            item { ImportSection(label = "问题清单") { DiagnosticGroups(diagnostics = diagnostics) } }
        }
        if (!blocked) {
            item {
                ImportSection(label = "冲突策略") {
                    ImportStrategy.entries.forEach { option ->
                        StrategyRow(
                            strategy = option,
                            selected = option == strategy,
                            onSelect = { onStrategyChange(option) },
                        )
                    }
                    if (strategy == ImportStrategy.REPLACE && preview != null) {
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
}

/* 结果态主体: 结论与写入数量 */
@Composable
private fun ImportResultBody(result: ImportResult) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.pageHorizontal, vertical = Spacing.md),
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
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        item { ImportSection(label = "写入数量") { CountTable(counts = result.counts) } }
    }
}

/* 分区: 小号标签在上,内容紧跟 */
@Composable
private fun ImportSection(label: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalSemanticColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = label,
            style = LocalAppTypography.current.label,
            color = colors.onSurface,
            modifier = Modifier.padding(start = Spacing.xs),
        )
        AppPanel(padding = Spacing.lg) {
            content()
        }
    }
}

/* 计数表: 首列是类别,其余四列为实体数量,数字右对齐并取等宽数字 */
@Composable
private fun CountTable(counts: ImportCounts) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = COUNT_LABEL_HEADER,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(COUNT_LABEL_WEIGHT),
            )
            COUNT_COLUMN_HEADERS.forEach { header ->
                Text(
                    text = header,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        AppDivider()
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

/* 计数单元格,数字右对齐 */
@Composable
private fun RowScope.CountCell(value: Int) {
    val colors = LocalSemanticColors.current
    Text(
        text = value.toString(),
        style = LocalAppTypography.current.numeric,
        color = if (value == 0) colors.onSurfaceVariant else colors.onSurface,
        textAlign = TextAlign.End,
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
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .background(if (selected) colors.todayTint else Color.Transparent)
            .background(pressedColor)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(StrokeWidth.accentBar)
                .height(Control.iconSize)
                .background(if (selected) colors.accentToday else Color.Transparent),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(text = strategyText(strategy), style = typography.body, color = colors.onSurface)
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

/* 顶部状态行,陈述当前所处阶段 */
private fun statusTextOf(
    draft: ImportDraft?,
    result: ImportResult?,
    failure: String?,
    busy: Boolean,
): String = when {
    busy -> "正在读取"
    result != null -> if (result.applied) "已写入" else "未写入"
    draft != null -> "预览"
    failure != null -> "读取失败"
    else -> "选择文件"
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

/* 计数表的表头与列权重,首列承载类别名 */
private const val COUNT_LABEL_HEADER = "类别"
private const val COUNT_LABEL_WEIGHT = 1.6f
private val COUNT_COLUMN_HEADERS = listOf("课表", "课程", "课次", "日程")
