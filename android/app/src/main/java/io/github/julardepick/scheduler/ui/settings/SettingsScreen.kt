package io.github.julardepick.scheduler.ui.settings

import android.app.Activity
import android.app.AlarmManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.LoadResult
import io.github.julardepick.scheduler.data.transcode.CodecRegistry
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.components.DatePickerPanel
import io.github.julardepick.scheduler.ui.components.AppDialog
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppIconButton
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.MessageTone
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.components.TextInput
import io.github.julardepick.scheduler.ui.importing.DiagnosticGroups
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.OffsetDateTime

/* 加载结论的级别,决定提示的强调色 */
enum class LoadNoticeLevel {
    WARNING,
    ERROR,
}

/* 加载结论的可读描述,提示条与设置页共用 */
data class LoadNotice(
    val level: LoadNoticeLevel,
    val title: String,
    val detail: String,
    val facts: List<String> = emptyList(),
    val diagnostics: List<Diagnostic> = emptyList(),
)

/* 由加载结论生成提示,正常读取与空启动不提示 */
fun loadNoticeOf(result: LoadResult?): LoadNotice? = when (result) {
    null -> null
    is LoadResult.Loaded -> null
    is LoadResult.Recovered -> LoadNotice(
        level = LoadNoticeLevel.WARNING,
        title = "主文件损坏,已回退备份",
        detail = "已用备份副本启动,主文件保持原样,便于手工修复后再写回。",
        facts = buildList {
            add("使用的备份: " + result.backupFile.absolutePath)
            val corrupt = result.corruptFile
            if (corrupt != null) add("损坏文件: " + corrupt.absolutePath)
        },
        diagnostics = result.diagnostics,
    )

    is LoadResult.UnsupportedVersion -> LoadNotice(
        level = LoadNoticeLevel.ERROR,
        title = "数据来自更新版本",
        detail = "文件版本为 " + result.version +
            ",高于本应用支持的版本,已拒绝读取。为避免覆盖,当前为只读模式,任何修改都不会保存。",
        facts = listOf(
            "原文件未改动,安装更新版本后可直接读取",
            "或在设置页清空数据: 会先把原文件另存到 corrupt 目录,再以空数据开始",
        ),
    )

    is LoadResult.Missing -> if (result.corruptFile == null && result.diagnostics.isEmpty()) {
        null
    } else {
        LoadNotice(
            level = LoadNoticeLevel.ERROR,
            title = "数据不可读",
            detail = "没有可读取的数据文件,已以空数据启动。",
            facts = listOfNotNull(result.corruptFile?.let { "损坏文件: " + it.absolutePath }),
            diagnostics = result.diagnostics,
        )
    }
}

/*
 * 设置页。分区标题取小号标签,分区之间靠留白分隔,不再写同义说明;
 * 文本类设置提交时才落盘,开关与档位即时生效。
 */
@Composable
fun SettingsScreen(
    repository: SchedulerRepository,
    importService: ImportService,
    codecs: CodecRegistry,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val loadResult by repository.loadResult.collectAsState()
    val changeCount by repository.changeCount.collectAsState()
    val readOnly by repository.readOnly.collectAsState()
    val message = LocalAppMessage.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = LocalSemanticColors.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val canUndo = remember(changeCount) { importService.hasUndo() }
    var editingSection by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickingStartDate by rememberSaveable { mutableStateOf(false) }
    var choosingFormat by rememberSaveable { mutableStateOf(false) }
    var choosingScope by rememberSaveable { mutableStateOf(false) }
    var exportTimetableId by rememberSaveable { mutableStateOf<String?>(null) }
    var clearingData by rememberSaveable { mutableStateOf(false) }
    var deletingSection by rememberSaveable { mutableStateOf(false) }
    var exportRequest by remember { mutableStateOf<ScheduleCodec?>(null) }
    var pendingExport by remember { mutableStateOf<CodecWrite?>(null) }
    var pendingCodecId by remember { mutableStateOf<String?>(null) }

    /* 权限状态随回到前台刷新,用户在系统设置里授权后立即反映 */
    var permissionTick by remember { mutableIntStateOf(0) }
    val notificationsGranted = remember(permissionTick) { areNotificationsAllowed(context) }
    val exactAllowed = remember(permissionTick) { isExactAlarmAllowed(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permissionTick++ }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val courseCounts = remember(data.courses) { data.courses.groupingBy { it.timetableId }.eachCount() }
    val sessionCounts = remember(data.courses, data.sessions) {
        val owner = data.courses.associate { it.id to it.timetableId }
        data.sessions.groupingBy { owner[it.courseId] ?: "" }.eachCount()
    }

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
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth)
            .background(colors.surface),
    ) {
        PageHeader(
            title = "设置",
            subtitle = "Scheduler " + AppMetadata.APP_VERSION + " · 外观、学期与数据",
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
        item {
            SettingsSection(label = "课表") {
                TimetableListSection(
                    timetables = data.timetables,
                    activeId = data.activeTimetableId,
                    courseCounts = courseCounts,
                    sessionCounts = sessionCounts,
                    readOnly = readOnly,
                    onSelect = { id ->
                        repository.setActiveTimetable(id)
                        val name = data.timetables.firstOrNull { it.id == id }?.name.orEmpty()
                        if (name.isNotEmpty()) message.show("已切换到「" + name + "」")
                    },
                    onAdd = {
                        val id = repository.addTimetable()
                        if (id != null) message.show("已新建并切换到新课程表")
                    },
                    onDuplicate = {
                        val sourceId = timetable?.id
                        if (sourceId != null) {
                            val id = repository.addTimetable(duplicateOf = sourceId)
                            if (id != null) message.show("已复制当前课表")
                        }
                    },
                    onDelete = { target ->
                        val deletion = repository.deleteTimetableWithUndo(target.id)
                        if (deletion == null) {
                            message.show("课表已不存在")
                        } else {
                            message.showUndo(
                                text = "已删除课表「" + target.name + "」与 " + deletion.courses.size + " 门课程",
                                onUndo = { repository.restoreTimetable(deletion) },
                            )
                        }
                    },
                )
            }
        }
        item {
            SettingsSection(label = "学期") {
                if (timetable == null) {
                    HintRow(text = "暂无课表")
                } else {
                    TermSection(
                        timetable = timetable,
                        onNameCommit = { name ->
                            repository.updateTimetable { it.copy(name = name) }
                            message.show("课表名已更新")
                        },
                        onWeeksChange = { weeks -> repository.updateTimetable { it.copy(totalWeeks = weeks) } },
                        onPickStartDate = { pickingStartDate = true },
                    )
                }
            }
        }
        item {
            SettingsSection(label = "节次时间") {
                SectionTimeSection(
                    sections = timetable?.sections.orEmpty(),
                    onEdit = { slot -> editingSection = slot.index },
                    onAdd = {
                        val current = timetable?.sections.orEmpty()
                        val lastEnd = current.lastOrNull()?.endMinute ?: DEFAULT_FIRST_START_MINUTE
                        val start = (lastEnd + SECTION_BREAK_MINUTES).coerceAtMost(LATEST_START_MINUTE)
                        val end = (start + SECTION_DURATION_MINUTES).coerceAtMost(DAY_END_MINUTE)
                        if (end <= start) {
                            message.show("节次已排满一天")
                        } else {
                            val slot = SectionSlot(index = current.size + 1, startMinute = start, endMinute = end)
                            repository.updateTimetable { it.copy(sections = it.sections + slot) }
                            message.show("已添加第 " + slot.index + " 节")
                        }
                    },
                    onDeleteLast = {
                        val current = timetable?.sections.orEmpty()
                        when {
                            current.isEmpty() -> message.show("没有可删除的节次")
                            current.size <= 1 -> message.show("至少保留一节")
                            /* 结构性删除先给出影响条数,再由弹层确认 */
                            else -> deletingSection = true
                        }
                    },
                )
            }
        }
        item {
            SettingsSection(label = "外观与密度") {
                AppearanceSection(
                    settings = data.settings,
                    onChange = { transform -> repository.updateSettings(transform) },
                )
            }
        }
        item {
            SettingsSection(label = "提醒") {
                ReminderSection(
                    settings = data.settings,
                    notificationsGranted = notificationsGranted,
                    exactAllowed = exactAllowed,
                    readOnly = readOnly,
                    onChange = { transform -> repository.updateSettings(transform) },
                    onEnable = { enabled ->
                        if (enabled && !areNotificationsAllowed(context)) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                message.show("通知权限未开启,提醒不会显示")
                            }
                            return@ReminderSection
                        }
                        repository.updateSettings { it.copy(reminderEnabled = enabled) }
                    },
                    onRequestNotifications = {
                        runCatching {
                            context.startActivity(
                                Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    },
                    onOpenExactAlarm = {
                        runCatching {
                            context.startActivity(
                                Intent(SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(
                                    Uri.parse("package:" + context.packageName),
                                ),
                            )
                        }
                    },
                )
            }
        }
        item {
            SettingsSection(label = "数据") {
                DataSection(
                    courseCount = data.courses.size,
                    sessionCount = data.sessions.size,
                    eventCount = data.events.size,
                    canUndo = canUndo,
                    notice = notice,
                    formats = codecs.exportable,
                    onImport = onImport,
                    onExport = {
                        val activeId = timetable?.id
                        if (data.timetables.size <= 1) {
                            exportTimetableId = activeId
                            choosingFormat = true
                        } else {
                            choosingScope = true
                        }
                    },
                    onUndo = {
                        scope.launch {
                            val undone = importService.undo()
                            message.show(if (undone) "已撤销导入" else "撤销不可用")
                        }
                    },
                    onClear = { clearingData = true },
                )
            }
        }
        item { SettingsSection(label = "关于") { AboutSection() } }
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

    if (pickingStartDate && timetable != null) {
        DatePickerPanel(
            epochDay = timetable.startEpochDay,
            onDismiss = { pickingStartDate = false },
            onSelect = { day ->
                val monday = WeekMath.startOfWeek(LocalDate.ofEpochDay(day))
                repository.updateTimetable { it.copy(startEpochDay = monday.toEpochDay()) }
                pickingStartDate = false
                message.show("开学日期已设为 " + TimeFormat.date(monday))
            },
        )
    }

    val slot = editingSection?.let { index -> timetable?.sections?.firstOrNull { it.index == index } }
    if (slot != null) {
        SectionTimeEditorDialog(
            slot = slot,
            onDismiss = { editingSection = null },
            onConfirm = { startMinute, endMinute ->
                repository.updateTimetable { current ->
                    current.copy(
                        sections = current.sections.map {
                            if (it.index == slot.index) it.copy(startMinute = startMinute, endMinute = endMinute) else it
                        },
                    )
                }
                editingSection = null
                message.show("第 " + slot.index + " 节时间已更新")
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

    /* 删除末节: 写明受影响的课次条数,删除后仍可撤销 */
    if (deletingSection) {
        val current = timetable?.sections.orEmpty()
        val lastIndex = current.lastOrNull()?.index ?: 0
        val courseIds = data.courses.filter { it.timetableId == timetable?.id }.map { it.id }.toSet()
        val affected = data.sessions.count { it.courseId in courseIds && it.endSection >= lastIndex }
        AppDialog(
            title = "删除末节",
            onDismissRequest = { deletingSection = false },
            confirmLabel = "删除",
            onConfirm = {
                deletingSection = false
                repository.updateTimetable { it.copy(sections = it.sections.dropLast(1)) }
                message.showUndo(
                    text = "已删除第 " + lastIndex + " 节,涉及课次 " + affected + " 条",
                    onUndo = { repository.updateTimetable { it.copy(sections = current) } },
                )
            },
            destructive = true,
        ) {
            Text(
                text = "将删除第 " + lastIndex + " 节。落在该节的 " + affected +
                    " 条课次会失去对应节次时间,并在网格中挤到最后一节。",
                style = LocalAppTypography.current.caption,
                color = colors.onSurface,
            )
        }
    }
}

/* 加载结论提示条,出现在标签页顶部,可进入设置查看详情 */
@Composable
fun LoadNoticeBanner(
    notice: LoadNotice,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AppPanel(
        modifier = modifier.padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xs),
        padding = Spacing.lg,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(STATUS_BAR_WIDTH)
                    .height(STATUS_BAR_HEIGHT)
                    .background(noticeAccent(notice.level), RoundedCornerShape(Radii.pill)),
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    text = notice.title,
                    style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = noticeAccent(notice.level),
                )
                Text(
                    text = notice.detail,
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppTextButton(label = "查看详情", onClick = onOpenSettings, tone = AppTextTone.Accent)
                    AppTextButton(label = "知道了", onClick = onDismiss)
                }
            }
        }
    }
}

/* 加载结论的完整内容,含事实与问题清单,设置页数据分区使用 */
@Composable
private fun LoadNoticeCard(notice: LoadNotice, modifier: Modifier = Modifier) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val accent = noticeAccent(notice.level)
    val shape = RoundedCornerShape(Radii.panel)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(StrokeWidth.hairline, accent, shape)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = notice.title, style = typography.label, color = accent)
        Text(text = notice.detail, style = typography.caption, color = colors.onSurface)
        notice.facts.forEach { fact ->
            Text(text = fact, style = typography.caption, color = colors.onSurfaceVariant)
        }
        if (notice.diagnostics.isNotEmpty()) {
            DiagnosticGroups(diagnostics = notice.diagnostics)
        }
    }
}

/* 提示级别对应的强调色 */
@Composable
private fun noticeAccent(level: LoadNoticeLevel): Color {
    val colors = LocalSemanticColors.current
    return when (level) {
        LoadNoticeLevel.WARNING -> colors.accentConflict
        LoadNoticeLevel.ERROR -> colors.danger
    }
}

/* 分区: 小号标签在上,内容紧跟,不再配同义说明 */
@Composable
private fun SettingsSection(label: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalSemanticColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = LocalAppTypography.current.heading,
            color = colors.onSurface,
            modifier = Modifier.padding(
                start = Spacing.pageHorizontal + Spacing.lg,
                end = Spacing.pageHorizontal,
                top = Spacing.xs,
                bottom = Spacing.sm,
            ),
        )
        AppPanel(
            modifier = Modifier.padding(horizontal = Spacing.pageHorizontal),
            padding = 0.dp,
        ) {
            content()
        }
    }
}

/* 无数据可编辑时的单行说明 */
@Composable
private fun HintRow(text: String) {
    val colors = LocalSemanticColors.current
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.md),
    )
}

/* 学期分区: 课表名失焦提交,开学日期与总周数各占一行 */
@Composable
private fun ColumnScope.TermSection(
    timetable: Timetable,
    onNameCommit: (String) -> Unit,
    onWeeksChange: (Int) -> Unit,
    onPickStartDate: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    var nameDraft by rememberSaveable(timetable.id) { mutableStateOf(timetable.name) }
    var nameFocused by remember { mutableStateOf(false) }

    /* 外部改动课表名时同步草稿,编辑期间不覆盖输入 */
    LaunchedEffect(timetable.name) {
        if (!nameFocused) nameDraft = timetable.name
    }

    fun commitName() {
        val trimmed = nameDraft.trim()
        if (trimmed.isEmpty()) {
            nameDraft = timetable.name
            return
        }
        if (trimmed == timetable.name) return
        nameDraft = trimmed
        onNameCommit(trimmed)
    }

    Column(
        modifier = Modifier.padding(
            start = Spacing.pageHorizontal,
            end = Spacing.pageHorizontal,
            top = Spacing.xs,
            bottom = Spacing.sm,
        ),
    ) {
        TextInput(
            value = nameDraft,
            onValueChange = { nameDraft = it },
            label = "课表名",
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commitName() }),
            onFocusChange = { focused ->
                nameFocused = focused
                if (!focused) commitName()
            },
        )
    }
    AppDivider()
    AppListRow(
        title = "开学第一周周一",
        subtitle = TimeFormat.date(LocalDate.ofEpochDay(timetable.startEpochDay)),
        onClick = onPickStartDate,
    )
    AppDivider()
    WeekCountRow(weeks = timetable.totalWeeks, onWeeksChange = onWeeksChange)
}

/* 总周数步进行,取值收敛到课表允许范围,不做文本输入 */
@Composable
private fun WeekCountRow(weeks: Int, onWeeksChange: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Control.touchTarget)
            .padding(start = Spacing.pageHorizontal, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "总周数",
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        AppIconButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "减少总周数",
            enabled = weeks > Timetable.MIN_TOTAL_WEEKS,
            onClick = { onWeeksChange((weeks - 1).coerceAtLeast(Timetable.MIN_TOTAL_WEEKS)) },
        )
        Text(
            text = weeks.toString(),
            style = typography.numeric,
            color = colors.onSurface,
            modifier = Modifier.width(WEEK_VALUE_WIDTH),
        )
        AppIconButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "增加总周数",
            enabled = weeks < Timetable.MAX_TOTAL_WEEKS,
            onClick = { onWeeksChange((weeks + 1).coerceAtMost(Timetable.MAX_TOTAL_WEEKS)) },
        )
    }
}

/* 节次时间分区: 逐节可点编辑,底部给出追加与删除末节 */
@Composable
private fun ColumnScope.SectionTimeSection(
    sections: List<SectionSlot>,
    onEdit: (SectionSlot) -> Unit,
    onAdd: () -> Unit,
    onDeleteLast: () -> Unit,
) {
    if (sections.isEmpty()) {
        HintRow(text = "暂无节次")
    } else {
        sections.forEachIndexed { position, slot ->
            if (position > 0) AppDivider()
            AppListRow(
                title = "第 " + slot.index + " 节",
                subtitle = TimeFormat.clockRange(slot.startMinute, slot.endMinute),
                onClick = { onEdit(slot) },
                onClickLabel = "编辑第 " + slot.index + " 节时间",
            )
        }
    }
    AppDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTextButton(label = "添加节次", onClick = onAdd, tone = AppTextTone.Accent)
        Spacer(modifier = Modifier.weight(1f))
        AppTextButton(label = "删除末节", onClick = onDeleteLast, tone = AppTextTone.Danger)
    }
}

/* 外观与密度分区: 开关即时生效,密度取分段选择 */
@Composable
private fun ColumnScope.AppearanceSection(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
) {
    SwitchRow(
        title = "动态取色",
        subtitle = "Android 12 及以上跟随壁纸配色",
        checked = settings.dynamicColor,
        onCheckedChange = { value -> onChange { it.copy(dynamicColor = value) } },
    )
    SwitchRow(
        title = "跟随系统深浅色",
        checked = settings.followSystemDark,
        onCheckedChange = { value -> onChange { it.copy(followSystemDark = value) } },
    )
    SwitchRow(
        title = "深色模式",
        subtitle = if (settings.followSystemDark) "跟随系统时不可调整" else null,
        checked = settings.darkTheme,
        enabled = !settings.followSystemDark,
        onCheckedChange = { value -> onChange { it.copy(darkTheme = value) } },
    )
    SwitchRow(
        title = "显示周末",
        checked = settings.showWeekend,
        onCheckedChange = { value -> onChange { it.copy(showWeekend = value) } },
    )
    DensityRow(
        density = settings.density,
        onChange = { density -> onChange { it.copy(density = density) } },
    )
}

/* 开关项,开关是唯一命中区,整行不再叠加点击以避免重复切换 */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    AppListRow(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        trailing = { AppSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled) },
    )
}

/* 密度三档分段选择 */
@Composable
private fun DensityRow(density: GridDensity, onChange: (GridDensity) -> Unit) {
    val colors = LocalSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = "网格密度",
            style = LocalAppTypography.current.body,
            color = colors.onSurface,
        )
        SegmentedControl(
            options = GridDensity.entries.map { density -> Segment(value = density, label = densityText(density)) },
            selected = density,
            onSelect = onChange,
        )
    }
}

/* 密度档位名称 */
private fun densityText(density: GridDensity): String = when (density) {
    GridDensity.COMPACT -> "紧凑"
    GridDensity.STANDARD -> "标准"
    GridDensity.RELAXED -> "宽松"
}

/* 数据分区: 计数、导入导出、撤销与清空,以及加载结论 */
@Composable
private fun ColumnScope.DataSection(
    courseCount: Int,
    sessionCount: Int,
    eventCount: Int,
    canUndo: Boolean,
    notice: LoadNotice?,
    formats: List<ScheduleCodec>,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    Text(
        text = "课程 " + courseCount + " 门 · 课次 " + sessionCount + " 条 · 日程 " + eventCount + " 条",
        style = LocalAppTypography.current.caption,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(
            start = Spacing.pageHorizontal,
            end = Spacing.pageHorizontal,
            bottom = Spacing.sm,
        ),
    )
    AppListRow(title = "导入文件", subtitle = "选择文件后先预览再写入", onClick = onImport)
    AppDivider()
    AppListRow(title = "导出课表", subtitle = formatListText(formats), onClick = onExport)
    if (canUndo) {
        AppDivider()
        AppListRow(
            title = "撤销上次导入",
            subtitle = "再次编辑后失效",
            trailing = { AppTextButton(label = "撤销", onClick = onUndo, tone = AppTextTone.Accent) },
        )
    }
    AppDivider()
    AppListRow(
        title = "清空数据",
        subtitle = "删除全部课程、课次与日程,保留学期设置",
        trailing = { AppTextButton(label = "清空", onClick = onClear, tone = AppTextTone.Danger) },
    )
    if (notice != null) {
        Box(
            modifier = Modifier.padding(
                start = Spacing.pageHorizontal,
                end = Spacing.pageHorizontal,
                top = Spacing.md,
            ),
        ) {
            LoadNoticeCard(notice = notice)
        }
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

/* 课表分区: 列表行可切换当前课表,行尾删除,底部为新建与复制入口 */
@Composable
private fun ColumnScope.TimetableListSection(
    timetables: List<Timetable>,
    activeId: String,
    courseCounts: Map<String, Int>,
    sessionCounts: Map<String, Int>,
    readOnly: Boolean,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: (Timetable) -> Unit,
) {
    val colors = LocalSemanticColors.current
    if (timetables.isEmpty()) {
        HintRow(text = "还没有课表")
        return
    }
    timetables.forEach { timetable ->
        val active = timetable.id == activeId
        val summary = buildString {
            if (active) append("当前 · ")
            append(courseCounts[timetable.id] ?: 0)
            append(" 门课程 · ")
            append(sessionCounts[timetable.id] ?: 0)
            append(" 个课次")
        }
        val click: (() -> Unit)? = if (active) null else { { onSelect(timetable.id) } }
        AppListRow(
            title = timetable.name,
            subtitle = summary,
            leading = {
                Box(
                    modifier = Modifier
                        .width(TIMETABLE_BAR_WIDTH)
                        .height(TIMETABLE_BAR_HEIGHT)
                        .background(
                            if (active) colors.accentToday else colors.outlineVariant,
                            RoundedCornerShape(Radii.control),
                        ),
                )
            },
            onClick = click,
            onClickLabel = "切换到 " + timetable.name,
            mergeSemantics = false,
            trailing = if (timetables.size > 1 && !readOnly) {
                {
                    ConfirmActionButton(
                        label = "删除",
                        confirmLabel = "确认删除",
                        onConfirm = { onDelete(timetable) },
                        icon = Icons.Default.Delete,
                    )
                }
            } else {
                null
            },
        )
        AppDivider()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTextButton(label = "新建课表", onClick = onAdd, tone = AppTextTone.Accent, enabled = !readOnly)
        Spacer(modifier = Modifier.weight(1f))
        AppTextButton(
            label = "复制当前",
            onClick = onDuplicate,
            tone = AppTextTone.Accent,
            enabled = !readOnly && activeId.isNotEmpty(),
        )
    }
}

/* 提醒分区: 开关、提前量选择与两类权限状态 */
@Composable
private fun ColumnScope.ReminderSection(
    settings: UserSettings,
    notificationsGranted: Boolean,
    exactAllowed: Boolean,
    readOnly: Boolean,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    onEnable: (Boolean) -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    SwitchRow(
        title = "上课提醒",
        subtitle = "课前按提前量发送本机通知",
        checked = settings.reminderEnabled,
        enabled = !readOnly,
        onCheckedChange = onEnable,
    )
    if (settings.reminderEnabled) {
        if (!notificationsGranted) {
            AppDivider()
            AppListRow(
                title = "通知权限未开启",
                subtitle = "提醒不会显示",
                trailing = {
                    AppTextButton(
                        label = "去开启",
                        onClick = onRequestNotifications,
                        tone = AppTextTone.Accent,
                    )
                },
            )
        }
        if (!exactAllowed) {
            AppDivider()
            AppListRow(
                title = "精确闹钟未开启",
                subtitle = "提醒时间可能延迟",
                trailing = {
                    AppTextButton(
                        label = "去开启",
                        onClick = onOpenExactAlarm,
                        tone = AppTextTone.Accent,
                    )
                },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(text = "提前提醒", style = typography.body, color = colors.onSurface)
            SegmentedControl(
                options = UserSettings.REMINDER_LEAD_OPTIONS.map { minutes ->
                    Segment(value = minutes, label = minutes.toString() + " 分钟")
                },
                selected = settings.reminderLeadMinutes,
                onSelect = { minutes -> onChange { it.copy(reminderLeadMinutes = minutes) } },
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

/* 通知权限与系统通知总开关同时开启才视为可用 */
private fun areNotificationsAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/* 精确闹钟能力,Android 12 起需要单独授权 */
private fun isExactAlarmAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val manager = context.getSystemService(AlarmManager::class.java) ?: return false
    return manager.canScheduleExactAlarms()
}

/* 关于分区 */
@Composable
private fun ColumnScope.AboutSection() {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(BRAND_BADGE_SIZE)
                .background(colors.accentToday, RoundedCornerShape(Radii.control)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = BRAND_LETTER,
                style = typography.title,
                color = colors.onAccent,
            )
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = AppMetadata.APP_NAME,
                style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            Text(
                text = "版本 " + AppMetadata.APP_VERSION,
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = AppMetadata.AUTHOR_LABEL + " · " + AppMetadata.AUTHOR_URL,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/* 节次追加规则: 上一节结束后间隔 10 分钟,单节 45 分钟 */
private const val SECTION_BREAK_MINUTES = 10
private const val SECTION_DURATION_MINUTES = 45
private const val DEFAULT_FIRST_START_MINUTE = 8 * 60
private const val LATEST_START_MINUTE = 23 * 60
private const val DAY_END_MINUTE = 24 * 60

/* 清空确认词与导出失败原因 */
private const val CLEAR_WORD = "清空"
private const val REASON_NOT_WRITABLE = "目标文件不可写"

/* 总周数数值宽度 */
private val WEEK_VALUE_WIDTH = Spacing.xxl + Spacing.sm
private val TIMETABLE_BAR_WIDTH = 4.dp
private val TIMETABLE_BAR_HEIGHT = 40.dp
private val STATUS_BAR_WIDTH = 4.dp
private val STATUS_BAR_HEIGHT = 48.dp
private val BRAND_BADGE_SIZE = 52.dp
private const val BRAND_LETTER = "S"
