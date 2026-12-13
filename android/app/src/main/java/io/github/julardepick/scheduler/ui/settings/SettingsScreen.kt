package io.github.julardepick.scheduler.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.KeyboardType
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
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.importing.DiagnosticGroups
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
        detail = "文件版本为 " + result.version + ",高于本应用支持的版本,已拒绝读取,原文件保留。",
        facts = listOf("安装更新版本后可直接读取,或在设置页清空数据后重新开始"),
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

/* 设置页,按学期、节次时间、外观与密度、数据、关于分区 */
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
    val message = LocalAppMessage.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = LocalSemanticColors.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val notice = remember(loadResult) { loadNoticeOf(loadResult) }
    val canUndo = remember(changeCount) { importService.hasUndo() }
    var editingSlot by remember { mutableStateOf<SectionSlot?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var choosingFormat by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<CodecWrite?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val document = pendingExport
        pendingExport = null
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null || document == null) {
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(document.text.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("目标文件不可写")
                }
            }
            message.show(if (written.isSuccess) "已导出 " + document.fileName else "导出失败")
        }
    }

    /* 文件名与 MIME 由所选组件给出,再交给系统文件选择器 */
    fun startExport(codec: ScheduleCodec) {
        val document = codec.write(
            repository.snapshot(),
            data.activeTimetableId.ifEmpty { null },
            OffsetDateTime.now(),
        )
        pendingExport = document
        exportLauncher.launch(
            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = document.mimeType
                putExtra(Intent.EXTRA_TITLE, document.fileName)
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item {
            PageHeader(
                title = "设置",
                description = "学期、节次时间、外观与数据",
            )
        }
        item {
            SectionBlock(title = "学期", description = "课表名、开学日期与总周数") {
                if (timetable == null) {
                    HintRow(text = "暂无课表,数据尚未就绪")
                } else {
                    TermSection(
                        timetable = timetable,
                        onNameChange = { name -> repository.updateTimetable { it.copy(name = name) } },
                        onWeeksChange = { weeks -> repository.updateTimetable { it.copy(totalWeeks = weeks) } },
                        onPickStartDate = { showStartDatePicker = true },
                    )
                }
            }
        }
        item {
            SectionBlock(title = "节次时间", description = "逐节调整上下课时间") {
                SectionTimeSection(
                    sections = timetable?.sections.orEmpty(),
                    onEdit = { slot -> editingSlot = slot },
                    onAdd = {
                        val current = timetable?.sections.orEmpty()
                        val lastEnd = current.lastOrNull()?.endMinute ?: DEFAULT_FIRST_START_MINUTE
                        val start = (lastEnd + SECTION_BREAK_MINUTES).coerceAtMost(LATEST_START_MINUTE)
                        val end = (start + SECTION_DURATION_MINUTES).coerceAtMost(DAY_END_MINUTE)
                        if (end <= start) {
                            message.show("节次已排满一天")
                        } else {
                            val slot = SectionSlot(
                                index = current.size + 1,
                                startMinute = start,
                                endMinute = end,
                            )
                            repository.updateTimetable { it.copy(sections = it.sections + slot) }
                            message.show("已添加第 " + slot.index + " 节")
                        }
                    },
                    onDeleteLast = {
                        val current = timetable?.sections.orEmpty()
                        when {
                            current.isEmpty() -> message.show("没有可删除的节次")
                            current.size <= 1 -> message.show("至少保留一节")
                            else -> {
                                repository.updateTimetable { it.copy(sections = it.sections.dropLast(1)) }
                                message.show("已删除第 " + current.size + " 节")
                            }
                        }
                    },
                )
            }
        }
        item {
            SectionBlock(title = "外观与密度", description = "深浅色与网格档位") {
                AppearanceSection(
                    settings = data.settings,
                    onChange = { transform -> repository.updateSettings(transform) },
                )
            }
        }
        item {
            SectionBlock(title = "数据", description = "导入、导出与加载结论") {
                DataSection(
                    courseCount = data.courses.size,
                    sessionCount = data.sessions.size,
                    eventCount = data.events.size,
                    canUndo = canUndo,
                    notice = notice,
                    formats = codecs.exportable,
                    onImport = onImport,
                    onExport = { choosingFormat = true },
                    onUndo = {
                        scope.launch {
                            val undone = importService.undo()
                            message.show(if (undone) "已撤销导入" else "撤销不可用")
                        }
                    },
                    onClearAll = {
                        val current = repository.snapshot()
                        repository.replaceAll(
                            current.copy(
                                courses = emptyList(),
                                sessions = emptyList(),
                                events = emptyList(),
                            ),
                        )
                        message.show("已清空数据")
                    },
                )
            }
        }
        item { SectionBlock(title = "关于") { AboutSection() } }
        item { AuthorFooter() }
    }

    if (choosingFormat) {
        ExportFormatDialog(
            formats = codecs.exportable,
            onDismiss = { choosingFormat = false },
            onSelect = { codec ->
                choosingFormat = false
                startExport(codec)
            },
        )
    }

    if (showStartDatePicker && timetable != null) {
        StartDatePickerDialog(
            startEpochDay = timetable.startEpochDay,
            onDismiss = { showStartDatePicker = false },
            onSelect = { date ->
                val monday = WeekMath.startOfWeek(date)
                repository.updateTimetable { it.copy(startEpochDay = monday.toEpochDay()) }
                showStartDatePicker = false
                message.show("开学日期已设为 " + TimeFormat.date(monday))
            },
        )
    }

    val slot = editingSlot
    if (slot != null) {
        SectionTimeEditorDialog(
            slot = slot,
            onDismiss = { editingSlot = null },
            onConfirm = { startMinute, endMinute ->
                repository.updateTimetable { current ->
                    val replaced = current.sections.map {
                        if (it.index == slot.index) {
                            it.copy(startMinute = startMinute, endMinute = endMinute)
                        } else {
                            it
                        }
                    }
                    current.copy(sections = replaced)
                }
                editingSlot = null
                message.show("第 " + slot.index + " 节时间已更新")
            },
        )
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(colors.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(StrokeWidth.accentBar)
                .background(noticeAccent(notice.level)),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = notice.title,
                style = typography.label,
                color = noticeAccent(notice.level),
            )
            Text(
                text = notice.detail,
                style = typography.caption,
                color = colors.onSurfaceVariant,
                maxLines = 2,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenSettings) {
                    Text(text = "查看详情", style = typography.label)
                }
                TextButton(onClick = onDismiss) {
                    Text(text = "知道了", style = typography.label)
                }
            }
        }
    }
}

/* 加载结论的完整卡片,含事实与问题清单,设置页数据分区使用 */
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
            .background(colors.surface)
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

/* 页面主标题,每屏只保留这一层标题 */
@Composable
private fun PageHeader(title: String, description: String) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.xxs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Text(text = title, style = typography.title, color = colors.onSurface)
        Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
    }
}

/* 分区: 标题与说明在上,分组面板在下 */
@Composable
private fun SectionBlock(
    title: String,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = title, style = typography.heading, color = colors.onSurface)
            if (description != null) {
                Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
            }
        }
        Panel(content = content)
    }
}

/* 分组面板: 面板圆角加一条细描边,不用阴影 */
@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.panel)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceVariant)
            .border(StrokeWidth.hairline, colors.outlineVariant, shape),
        content = content,
    )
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
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
}

/* 学期分区,课表名、开学第一周周一与总周数 */
@Composable
private fun ColumnScope.TermSection(
    timetable: Timetable,
    onNameChange: (String) -> Unit,
    onWeeksChange: (Int) -> Unit,
    onPickStartDate: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    OutlinedTextField(
        value = timetable.name,
        onValueChange = onNameChange,
        label = { Text(text = "课表名") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
    HorizontalDivider(color = colors.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickStartDate)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.DateRange,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(text = "开学第一周周一", style = typography.body, color = colors.onSurface)
            Text(
                text = TimeFormat.date(LocalDate.ofEpochDay(timetable.startEpochDay)),
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
        Text(text = "选择", style = typography.caption, color = colors.accentToday)
    }
    HorizontalDivider(color = colors.outlineVariant)
    WeekCountRow(weeks = timetable.totalWeeks, onWeeksChange = onWeeksChange)
}

/* 总周数步进输入,取值收敛到课表允许范围 */
@Composable
private fun WeekCountRow(weeks: Int, onWeeksChange: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var text by remember(weeks) { mutableStateOf(weeks.toString()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.md, top = Spacing.xxs, bottom = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "总周数",
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            IconButton(
                onClick = { onWeeksChange((weeks - 1).coerceAtLeast(Timetable.MIN_TOTAL_WEEKS)) },
                enabled = weeks > Timetable.MIN_TOTAL_WEEKS,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "减少总周数",
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    text = digits
                    digits.toIntOrNull()?.let { value ->
                        onWeeksChange(value.coerceIn(Timetable.MIN_TOTAL_WEEKS, Timetable.MAX_TOTAL_WEEKS))
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(WEEK_FIELD_WIDTH),
            )
            IconButton(
                onClick = { onWeeksChange((weeks + 1).coerceAtMost(Timetable.MAX_TOTAL_WEEKS)) },
                enabled = weeks < Timetable.MAX_TOTAL_WEEKS,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "增加总周数",
                )
            }
        }
    }
}

/* 节次时间分区,逐节编辑并支持追加与删除末节 */
@Composable
private fun ColumnScope.SectionTimeSection(
    sections: List<SectionSlot>,
    onEdit: (SectionSlot) -> Unit,
    onAdd: () -> Unit,
    onDeleteLast: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    if (sections.isEmpty()) {
        HintRow(text = "暂无节次,可先添加一节")
    } else {
        sections.forEachIndexed { position, slot ->
            if (position > 0) HorizontalDivider(color = colors.outlineVariant)
            SectionTimeRow(slot = slot, onClick = { onEdit(slot) })
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onAdd) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = colors.accentToday,
                modifier = Modifier.size(Spacing.lg),
            )
            Text(text = "添加节次", style = typography.label)
        }
        ConfirmActionButton(
            label = "删除末节",
            confirmLabel = "确认删除",
            onConfirm = onDeleteLast,
        )
    }
}

/* 单节时间行,点击进入编辑 */
@Composable
private fun SectionTimeRow(slot: SectionSlot, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "第 " + slot.index + " 节",
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.width(SECTION_LABEL_WIDTH),
        )
        Text(
            text = TimeFormat.clockRange(slot.startMinute, slot.endMinute),
            style = typography.caption,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = "编辑", style = typography.caption, color = colors.accentToday)
    }
}

/* 外观与密度分区 */
@Composable
private fun ColumnScope.AppearanceSection(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
) {
    val colors = LocalSemanticColors.current
    SwitchRow(
        title = "动态取色",
        description = "Android 12 及以上跟随壁纸配色",
        checked = settings.dynamicColor,
        onCheckedChange = { value -> onChange { it.copy(dynamicColor = value) } },
    )
    HorizontalDivider(color = colors.outlineVariant)
    SwitchRow(
        title = "跟随系统深浅色",
        description = "关闭后可手动指定深浅色",
        checked = settings.followSystemDark,
        onCheckedChange = { value -> onChange { it.copy(followSystemDark = value) } },
    )
    HorizontalDivider(color = colors.outlineVariant)
    SwitchRow(
        title = "深色模式",
        description = if (settings.followSystemDark) "跟随系统时不可调整" else "手动指定深色外观",
        checked = settings.darkTheme,
        enabled = !settings.followSystemDark,
        onCheckedChange = { value -> onChange { it.copy(darkTheme = value) } },
    )
    HorizontalDivider(color = colors.outlineVariant)
    SwitchRow(
        title = "显示周末",
        description = "关闭后课程表只展示工作日",
        checked = settings.showWeekend,
        onCheckedChange = { value -> onChange { it.copy(showWeekend = value) } },
    )
    HorizontalDivider(color = colors.outlineVariant)
    DensityRow(
        density = settings.density,
        onChange = { density -> onChange { it.copy(density = density) } },
    )
}

/* 单条开关项,开关固定在行尾 */
@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = title,
                style = typography.body,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            )
            Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/* 密度三档选择,只开放预设档位 */
@Composable
private fun DensityRow(density: GridDensity, onChange: (GridDensity) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = "网格密度", style = typography.body, color = colors.onSurface)
        Text(
            text = "只影响课表网格的行高与字号",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.padding(top = Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            GridDensity.entries.forEach { option ->
                DensityChip(
                    label = densityText(option),
                    selected = option == density,
                    onClick = { onChange(option) },
                )
            }
        }
    }
}

/* 密度档位按钮,选中项以强调色描边与浅底标出 */
@Composable
private fun DensityChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.sm)
    Text(
        text = label,
        style = typography.label,
        color = if (selected) colors.accentToday else colors.onSurfaceVariant,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.todayTint else colors.surface)
            .border(
                width = StrokeWidth.hairline,
                color = if (selected) colors.accentToday else colors.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    )
}

/* 密度档位名称 */
private fun densityText(density: GridDensity): String = when (density) {
    GridDensity.COMPACT -> "紧凑"
    GridDensity.STANDARD -> "标准"
    GridDensity.RELAXED -> "宽松"
}

/* 数据分区,承载导入、导出、撤销与清空,并显示加载结论 */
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
    onClearAll: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Text(
        text = "课程 " + courseCount + " 门 · 课次 " + sessionCount + " 条 · 日程 " + eventCount + " 条",
        style = typography.caption,
        color = colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
    HorizontalDivider(color = colors.outlineVariant)
    ActionRow(
        title = "导入文件",
        description = "选择文件后自动识别格式",
        actionLabel = "导入",
        onClick = onImport,
    )
    HorizontalDivider(color = colors.outlineVariant)
    ActionRow(
        title = "导出课表",
        description = exportHint(formats),
        actionLabel = "导出",
        onClick = onExport,
    )
    if (canUndo) {
        HorizontalDivider(color = colors.outlineVariant)
        ActionRow(
            title = "撤销上次导入",
            description = "回到导入前的数据,再次编辑后失效",
            actionLabel = "撤销",
            onClick = onUndo,
        )
    }
    HorizontalDivider(color = colors.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(text = "清空数据", style = typography.body, color = colors.onSurface)
            Text(
                text = "删除全部课程、课次与日程,保留学期设置",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        ConfirmActionButton(
            label = "清空",
            confirmLabel = "确认清空",
            onConfirm = onClearAll,
        )
    }
    HorizontalDivider(color = colors.outlineVariant)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.md),
    ) {
        if (notice != null) {
            LoadNoticeCard(notice = notice)
        } else {
            Text(
                text = "数据读取正常",
                style = typography.caption,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/* 一行动作项,标题与说明在左,动作在右 */
@Composable
private fun ActionRow(
    title: String,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(text = title, style = typography.body, color = colors.onSurface)
            Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        TextButton(onClick = onClick) {
            Text(text = actionLabel, style = typography.label, color = colors.accentToday)
        }
    }
}

/* 导出格式选择的说明文本,格式清单来自注册表 */
private fun exportHint(formats: List<ScheduleCodec>): String =
    if (formats.isEmpty()) "没有可导出的格式" else "可选格式: " + formats.joinToString("、") { it.displayName }

/* 导出格式选择对话框,选中后由对应组件给出文件名与 MIME */
@Composable
private fun ExportFormatDialog(
    formats: List<ScheduleCodec>,
    onDismiss: () -> Unit,
    onSelect: (ScheduleCodec) -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radii.lg),
        containerColor = colors.surface,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = typography.label)
            }
        },
        title = {
            Text(text = "选择导出格式", style = typography.heading, color = colors.onSurface)
        },
        text = {
            Column {
                formats.forEachIndexed { position, codec ->
                    if (position > 0) HorizontalDivider(color = colors.outlineVariant)
                    Text(
                        text = codec.displayName,
                        style = typography.body,
                        color = colors.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(codec) }
                            .padding(vertical = Spacing.md),
                    )
                }
            }
        },
    )
}

/* 关于分区 */
@Composable
private fun ColumnScope.AboutSection() {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = AppMetadata.APP_NAME, style = typography.heading, color = colors.onSurface)
        Text(
            text = "版本 " + AppMetadata.APP_VERSION,
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = AppMetadata.AUTHOR_LABEL,
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = AppMetadata.AUTHOR_URL,
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
    }
}

/* 开学日期选择对话框,选中后归到该周周一 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDatePickerDialog(
    startEpochDay: Long,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = startEpochDay * MILLIS_PER_DAY,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis == null) {
                        onDismiss()
                    } else {
                        onSelect(LocalDate.ofEpochDay(Math.floorDiv(millis, MILLIS_PER_DAY)))
                    }
                },
            ) {
                Text(text = "确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/* 节次追加规则: 上一节结束后间隔 10 分钟,单节 45 分钟 */
private const val SECTION_BREAK_MINUTES = 10
private const val SECTION_DURATION_MINUTES = 45
private const val DEFAULT_FIRST_START_MINUTE = 8 * 60
private const val LATEST_START_MINUTE = 23 * 60
private const val DAY_END_MINUTE = 24 * 60

/* 每天的毫秒数,用于日期选择器的毫秒与天数换算 */
private const val MILLIS_PER_DAY = 86_400_000L

/* 步进输入框与节次标签的固定宽度,由间距刻度累加 */
private val WEEK_FIELD_WIDTH = Spacing.xxl * 2 + Spacing.xl
private val SECTION_LABEL_WIDTH = Spacing.xxl * 2 + Spacing.sm
