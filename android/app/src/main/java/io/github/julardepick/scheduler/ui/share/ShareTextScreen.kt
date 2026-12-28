package io.github.julardepick.scheduler.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import io.github.julardepick.scheduler.R
import io.github.julardepick.scheduler.data.import.ImportCounts
import io.github.julardepick.scheduler.data.import.ImportDraft
import io.github.julardepick.scheduler.data.import.ImportPreview
import io.github.julardepick.scheduler.data.import.ImportResult
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.import.ImportStrategy
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.share.ScheduleTextShare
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
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.importing.DiagnosticGroups
import io.github.julardepick.scheduler.ui.importing.tallyText
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.launch

/*
 * 文本分享与口令导入页: 同页提供课程表摘要与压缩口令,
 * 粘贴口令后经统一草稿、预览与应用链路写入,保留撤销入口。
 */
@Composable
fun ShareTextScreen(
    repository: SchedulerRepository,
    importService: ImportService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    val guard = LocalExitGuard.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current

    var shareAll by rememberSaveable { mutableStateOf(false) }
    val activeTable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val shareTimetableId = if (shareAll) null else activeTable?.id
    val shareable = remember(data, shareTimetableId) { ScheduleTextShare.hasContent(data, shareTimetableId) }
    val summary = remember(data, shareTimetableId) { ScheduleTextShare.summary(data, shareTimetableId) }
    val passphrase = remember(data, shareTimetableId) {
        if (shareable) ScheduleTextShare.passphrase(data, shareTimetableId) else ""
    }

    var tokenInput by rememberSaveable { mutableStateOf("") }
    var tokenError by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<ImportDraft?>(null) }
    var strategy by rememberSaveable { mutableStateOf(ImportStrategy.MERGE) }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val preview = remember(draft, strategy) {
        draft?.let { current -> importService.preview(current, strategy) }
    }
    val canUndo = remember(data, result) { importService.hasUndo() }

    /* 已解析但尚未应用的草稿存在时,退出前经由宿主确认 */
    LaunchedEffect(draft) { guard.setDirty(draft != null) }
    DisposableEffect(Unit) { onDispose { guard.setDirty(false) } }

    fun inspectToken() {
        val raw = tokenInput.trim()
        if (raw.isEmpty()) {
            tokenError = context.getString(R.string.share_passphrase_required)
            return
        }
        tokenError = null
        result = null
        busy = true
        scope.launch {
            runCatching { importService.inspect(raw.toByteArray(Charsets.UTF_8), null) }
                .onSuccess { inspected ->
                    busy = false
                    draft = inspected
                    if (!inspected.usable) {
                        tokenError = context.getString(
                            R.string.share_passphrase_inspect_failed,
                            inspected.blocking.firstOrNull()?.message.orEmpty()
                                .ifBlank { context.getString(R.string.share_unknown_error) },
                        )
                    }
                }
                .onFailure { failure ->
                    busy = false
                    draft = null
                    tokenError = context.getString(
                        R.string.share_passphrase_inspect_failed,
                        failure.message.orEmpty().ifBlank { context.getString(R.string.share_unknown_error) },
                    )
                }
        }
    }

    fun applyPreview(target: ImportPreview) {
        busy = true
        scope.launch {
            runCatching { importService.apply(target) }
                .onSuccess { applied ->
                    busy = false
                    if (applied.applied) {
                        draft = null
                        result = applied
                        tokenInput = ""
                        tokenError = null
                        message.showUndo(
                            text = applied.message.ifBlank { context.getString(R.string.share_import_done) },
                            onUndo = {
                                scope.launch {
                                    val undone = importService.undo()
                                    if (undone) {
                                        result = null
                                        message.show(context.getString(R.string.share_import_undone))
                                    } else {
                                        message.show(context.getString(R.string.share_import_undo_unavailable))
                                    }
                                }
                            },
                        )
                    } else {
                        message.show(
                            text = applied.message.ifBlank { context.getString(R.string.share_import_not_written) },
                            tone = MessageTone.Danger,
                        )
                    }
                }
                .onFailure { failure ->
                    busy = false
                    message.show(
                        text = context.getString(
                            R.string.share_import_failed,
                            failure.message.orEmpty().ifBlank { context.getString(R.string.share_unknown_error) },
                        ),
                        tone = MessageTone.Danger,
                    )
                }
        }
    }

    fun undoInline() {
        busy = true
        scope.launch {
            runCatching { importService.undo() }
                .onSuccess { undone ->
                    busy = false
                    if (undone) {
                        result = null
                        message.show(context.getString(R.string.share_import_undone))
                    } else {
                        message.show(context.getString(R.string.share_import_undo_unavailable))
                    }
                }
                .onFailure { failure ->
                    busy = false
                    message.show(
                        text = context.getString(
                            R.string.share_import_undo_failed,
                            failure.message.orEmpty().ifBlank { context.getString(R.string.share_unknown_error) },
                        ),
                        tone = MessageTone.Danger,
                    )
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        AppTopBar(
            title = stringResource(R.string.share_text_title),
            onBack = { guard.requestExit(onBack) },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.pageHorizontal)
                .padding(bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(R.string.share_text_intro),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )

            AppPanel {
                Text(
                    text = stringResource(R.string.share_scope_label),
                    style = typography.label,
                    color = colors.onSurfaceVariant,
                )
                if (data.timetables.size > 1) {
                    val scopeOptions = listOf(
                        Segment(false, stringResource(R.string.share_scope_current)),
                        Segment(true, stringResource(R.string.share_scope_all)),
                    )
                    SegmentedControl(
                        options = scopeOptions,
                        selected = shareAll,
                        onSelect = { shareAll = it },
                        modifier = Modifier.padding(top = Spacing.sm),
                    )
                } else {
                    Text(
                        text = activeTable?.name?.ifBlank { stringResource(R.string.share_unnamed_timetable) }
                            ?: stringResource(R.string.share_unnamed_timetable),
                        style = typography.body,
                        color = colors.onSurface,
                        modifier = Modifier.padding(top = Spacing.xs),
                    )
                }
                Text(
                    text = stringResource(R.string.share_summary_label),
                    style = typography.label,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
                AppPanel(
                    modifier = Modifier.padding(top = Spacing.xs),
                    padding = Spacing.md,
                    bordered = false,
                    elevation = Spacing.xxs,
                ) {
                    SelectionContainer {
                        Text(
                            text = if (shareable) summary else stringResource(R.string.share_summary_empty),
                            style = typography.body,
                            color = if (shareable) colors.onSurface else colors.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
                ) {
                    AppButton(
                        label = stringResource(R.string.share_action_text),
                        onClick = { shareText(context, summary, message) },
                        modifier = Modifier.weight(1f),
                        enabled = shareable,
                        fillWidth = true,
                    )
                    AppButton(
                        label = stringResource(R.string.share_action_copy),
                        onClick = {
                            copyPassphrase(context, passphrase)
                            message.show(context.getString(R.string.share_passphrase_copied))
                        },
                        modifier = Modifier.weight(1f),
                        tone = AppButtonTone.Secondary,
                        enabled = shareable,
                        fillWidth = true,
                    )
                }
            }

            AppPanel {
                Text(
                    text = stringResource(R.string.share_import_title),
                    style = typography.label,
                    color = colors.onSurface,
                )
                TextInput(
                    value = tokenInput,
                    onValueChange = { value ->
                        tokenInput = value
                        tokenError = null
                        draft = null
                        result = null
                    },
                    label = stringResource(R.string.share_passphrase_label),
                    placeholder = stringResource(R.string.share_passphrase_hint),
                    errorText = tokenError,
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
                ) {
                    AppButton(
                        label = if (busy) {
                            stringResource(R.string.share_passphrase_busy)
                        } else {
                            stringResource(R.string.share_passphrase_inspect)
                        },
                        onClick = { inspectToken() },
                        modifier = Modifier.weight(1f),
                        enabled = tokenInput.isNotBlank() && !busy,
                        fillWidth = true,
                    )
                    AppTextButton(
                        label = stringResource(R.string.share_passphrase_clear),
                        onClick = {
                            tokenInput = ""
                            tokenError = null
                            draft = null
                            result = null
                        },
                        enabled = tokenInput.isNotEmpty() || draft != null || result != null,
                    )
                }
            }

            val currentResult = result
            val currentDraft = draft
            if (currentResult != null) {
                AppPanel {
                    Text(
                        text = if (currentResult.applied) {
                            stringResource(R.string.share_import_done)
                        } else {
                            stringResource(R.string.share_import_not_written)
                        },
                        style = typography.heading,
                        color = colors.onSurface,
                    )
                    Text(
                        text = currentResult.message,
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xs),
                    )
                    ImportCountsList(counts = currentResult.counts)
                    if (currentResult.applied && canUndo) {
                        AppDivider(modifier = Modifier.padding(top = Spacing.md))
                        AppTextButton(
                            label = stringResource(R.string.share_import_undo),
                            onClick = { undoInline() },
                            tone = AppTextTone.Danger,
                            enabled = !busy,
                            modifier = Modifier.padding(top = Spacing.xs),
                        )
                    }
                }
            } else if (currentDraft != null && preview != null) {
                val currentPreview = preview
                AppPanel {
                    Text(
                        text = stringResource(R.string.share_import_preview),
                        style = typography.label,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = currentDraft.sourceLabel,
                        style = typography.body,
                        color = colors.onSurface,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                    Text(
                        text = if (currentPreview.applicable) {
                            stringResource(R.string.share_import_ready)
                        } else {
                            stringResource(R.string.share_import_blocked)
                        },
                        style = typography.caption,
                        color = if (currentPreview.applicable) colors.onSurfaceVariant else colors.danger,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                    if (currentPreview.applicable) {
                        Text(
                            text = stringResource(R.string.share_import_strategy),
                            style = typography.label,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.lg),
                        )
                        val strategyOptions = listOf(
                            Segment(ImportStrategy.MERGE, stringResource(R.string.share_import_strategy_merge)),
                            Segment(ImportStrategy.OVERWRITE, stringResource(R.string.share_import_strategy_overwrite)),
                            Segment(ImportStrategy.REPLACE, stringResource(R.string.share_import_strategy_replace)),
                        )
                        SegmentedControl(
                            options = strategyOptions,
                            selected = strategy,
                            onSelect = { strategy = it },
                            modifier = Modifier.padding(top = Spacing.xs),
                        )
                        ImportCountsList(counts = currentPreview.counts, modifier = Modifier.padding(top = Spacing.md))
                    }
                    val diagnostics = remember(currentDraft, currentPreview) {
                        (currentDraft.diagnostics + currentPreview.diagnostics).distinct()
                    }
                    if (diagnostics.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.share_import_diagnostics),
                            style = typography.label,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.lg),
                        )
                        DiagnosticGroups(
                            diagnostics = diagnostics,
                            modifier = Modifier.padding(top = Spacing.xs),
                        )
                    }
                    if (currentPreview.applicable) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
                        ) {
                            if (currentPreview.strategy == ImportStrategy.REPLACE) {
                                ConfirmActionButton(
                                    label = stringResource(R.string.share_import_replace),
                                    confirmLabel = stringResource(R.string.share_import_replace_confirm),
                                    onConfirm = { applyPreview(currentPreview) },
                                )
                            } else {
                                AppButton(
                                    label = if (busy) {
                                        stringResource(R.string.share_import_applying)
                                    } else {
                                        stringResource(R.string.share_import_action)
                                    },
                                    onClick = { applyPreview(currentPreview) },
                                    enabled = !busy,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* 计数列表: 只展示非零项,沿用统一计数文案 */
@Composable
private fun ImportCountsList(
    counts: ImportCounts,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val addedLabel = stringResource(R.string.share_count_added)
    val overwrittenLabel = stringResource(R.string.share_count_overwritten)
    val skippedLabel = stringResource(R.string.share_count_skipped)
    val removedLabel = stringResource(R.string.share_count_removed)
    val lines = buildList {
        if (counts.added.total > 0) add(addedLabel + " " + tallyText(counts.added))
        if (counts.overwritten.total > 0) add(overwrittenLabel + " " + tallyText(counts.overwritten))
        if (counts.skipped.total > 0) add(skippedLabel + " " + tallyText(counts.skipped))
        if (counts.removed.total > 0) add(removedLabel + " " + tallyText(counts.removed))
    }
    if (lines.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        lines.forEach { line ->
            Text(
                text = line,
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 系统分享 Intent,由系统选择器承载目标应用 */
private fun shareText(context: Context, text: String, message: AppMessageHost) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_system_subject))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.share_system_chooser))
    runCatching {
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }.onFailure { failure ->
        message.show(
            text = context.getString(
                R.string.share_system_failed,
                failure.message.orEmpty().ifBlank { context.getString(R.string.share_unknown_error) },
            ),
            tone = MessageTone.Danger,
        )
    }
}

/* 将口令写入系统剪贴板 */
private fun copyPassphrase(context: Context, passphrase: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.share_clip_label), passphrase))
}
