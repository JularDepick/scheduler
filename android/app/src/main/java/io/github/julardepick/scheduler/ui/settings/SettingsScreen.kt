package io.github.julardepick.scheduler.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.export.ExportDocument
import io.github.julardepick.scheduler.data.export.ExportService
import io.github.julardepick.scheduler.data.import.ImportService
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.Timetable
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.data.store.LoadResult
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.importing.DiagnosticGroups
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/* 加载结论的级别,决定提示的强调色 */
enum class LoadNoticeLevel {
    INFO,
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
    is LoadResult.Migrated -> LoadNotice(
        level = LoadNoticeLevel.INFO,
        title = "旧数据已迁移",
        detail = "已把旧版本数据整理为课程与课次,主文件按当前版本保存。",
        facts = buildList {
            add("课表 " + result.report.timetableCount + " 张")
            add("课程 " + result.report.courseCount + " 门")
            add("课次 " + result.report.sessionCount + " 条")
            add("日程 " + result.report.eventCount + " 条")
            val backup = result.report.backupFile
            if (backup != null) add("迁移前备份: " + backup.absolutePath)
        },
        diagnostics = result.report.diagnostics,
    )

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

    is LoadResult.MigrationFailed -> LoadNotice(
        level = LoadNoticeLevel.ERROR,
        title = "旧数据迁移失败",
        detail = result.message.ifBlank { "迁移未完成,主文件保持原样。" },
        facts = listOfNotNull(result.backupFile?.let { "迁移前备份: " + it.absolutePath }),
        diagnostics = result.diagnostics,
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
    exportService: ExportService,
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
    var pendingExport by remember { mutableStateOf<ExportDocument?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportService.MIME_TYPE),
    ) { uri ->
        val document = pendingExport
        pendingExport = null
        if (uri != null && document != null) {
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
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item { SectionTitle(text = "学期") }
        item {
            if (timetable == null) {
                HintCard(text = "暂无课表,数据尚未就绪")
            } else {
                TermSection(
                    timetable = timetable,
                    onNameChange = { name -> repository.updateTimetable { it.copy(name = name) } },
                    onWeeksChange = { weeks -> repository.updateTimetable { it.copy(totalWeeks = weeks) } },
                    onPickStartDate = { showStartDatePicker = true },
                )
            }
        }
        item { SectionTitle(text = "节次时间") }
        item {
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
        item { SectionTitle(text = "外观与密度") }
        item {
            AppearanceSection(
                settings = data.settings,
                onChange = { transform -> repository.updateSettings(transform) },
            )
        }
        item { SectionTitle(text = "数据") }
        item {
            DataSection(
                courseCount = data.courses.size,
                sessionCount = data.sessions.size,
                eventCount = data.events.size,
                canUndo = canUndo,
                notice = notice,
                onImport = onImport,
                onExport = {
                    val document = exportService.export(repository.snapshot())
                    pendingExport = document
                    exportLauncher.launch(document.fileName)
                },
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
        item { SectionTitle(text = "关于") }
        item { AboutSection() }
        item { AuthorFooter() }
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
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
            overflow = TextOverflow.Ellipsis,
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

/* 加载结论的完整卡片,含事实与问题清单,设置页数据分区使用 */
@Composable
private fun LoadNoticeCard(notice: LoadNotice, modifier: Modifier = Modifier) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = notice.title,
            style = typography.label,
            color = noticeAccent(notice.level),
        )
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
        LoadNoticeLevel.INFO -> colors.accentToday
        LoadNoticeLevel.WARNING -> colors.accentConflict
        LoadNoticeLevel.ERROR -> colors.danger
    }
}

/* 分区小标题 */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = LocalAppTypography.current.heading,
        color = LocalSemanticColors.current.onSurface,
        modifier = Modifier.padding(start = Spacing.xxs, top = Spacing.xs),
    )
}

/* 单段说明卡片,用于无数据可编辑的分区 */
@Composable
private fun HintCard(text: String) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Text(
        text = text,
        style = typography.caption,
        color = colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
            .padding(Spacing.md),
    )
}

/* 学期分区,课表名、开学第一周周一与总周数 */
@Composable
private fun TermSection(
    timetable: Timetable,
    onNameChange: (String) -> Unit,
    onWeeksChange: (Int) -> Unit,
    onPickStartDate: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OutlinedTextField(
            value = timetable.name,
            onValueChange = onNameChange,
            label = { Text(text = "课表名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPickStartDate)
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "开学第一周周一", style = typography.body, color = colors.onSurface)
                Text(
                    text = TimeFormat.date(LocalDate.ofEpochDay(timetable.startEpochDay)),
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(text = "选择", style = typography.label, color = colors.accentToday)
        }
        WeekCountRow(weeks = timetable.totalWeeks, onWeeksChange = onWeeksChange)
    }
}

/* 总周数步进输入,取值收敛到课表允许范围 */
@Composable
private fun WeekCountRow(weeks: Int, onWeeksChange: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    var text by remember(weeks) { mutableStateOf(weeks.toString()) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "总周数",
            style = typography.body,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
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

/* 节次时间分区,逐节编辑并支持追加与删除末节 */
@Composable
private fun SectionTimeSection(
    sections: List<SectionSlot>,
    onEdit: (SectionSlot) -> Unit,
    onAdd: () -> Unit,
    onDeleteLast: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant),
    ) {
        if (sections.isEmpty()) {
            Text(
                text = "暂无节次,可先添加一节",
                style = typography.caption,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(Spacing.md),
            )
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
        Text(
            text = "编辑",
            style = typography.label,
            color = colors.accentToday,
        )
    }
}

/* 外观与密度分区 */
@Composable
private fun AppearanceSection(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
) {
    val colors = LocalSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant),
    ) {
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
}

/* 单条开关项 */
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
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.body,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            )
            Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
        }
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
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = "网格密度", style = typography.body, color = colors.onSurface)
        Text(
            text = "只影响课表网格的行高与字号",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            GridDensity.entries.forEach { option ->
                FilterChip(
                    selected = option == density,
                    onClick = { onChange(option) },
                    label = { Text(text = densityText(option), style = typography.label) },
                )
            }
        }
    }
}

/* 密度档位名称 */
private fun densityText(density: GridDensity): String = when (density) {
    GridDensity.COMPACT -> "紧凑"
    GridDensity.STANDARD -> "标准"
    GridDensity.RELAXED -> "宽松"
}

/* 数据分区,承载导入、导出、撤销与清空,并显示加载结论 */
@Composable
private fun DataSection(
    courseCount: Int,
    sessionCount: Int,
    eventCount: Int,
    canUndo: Boolean,
    notice: LoadNotice?,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onUndo: () -> Unit,
    onClearAll: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = "课程 " + courseCount + " 门 · 课次 " + sessionCount + " 条 · 日程 " + eventCount + " 条",
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
        ActionRow(
            title = "导入文件",
            description = "本应用导出文件、WakeUp 备份与日历",
            actionLabel = "导入",
            onClick = onImport,
        )
        HorizontalDivider(color = colors.outlineVariant)
        ActionRow(
            title = "导出课表",
            description = "导出当前课表为私有格式文件",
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
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "清空数据", style = typography.body, color = colors.onSurface)
                Text(
                    text = "删除全部课程、课次与日程,保留学期设置",
                    style = typography.caption,
                    color = colors.onSurfaceVariant,
                )
            }
            ConfirmActionButton(
                label = "清空",
                confirmLabel = "确认清空",
                onConfirm = onClearAll,
            )
        }
        if (notice != null) {
            HorizontalDivider(color = colors.outlineVariant)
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = typography.body, color = colors.onSurface)
            Text(text = description, style = typography.caption, color = colors.onSurfaceVariant)
        }
        TextButton(onClick = onClick) {
            Text(text = actionLabel, style = typography.label)
        }
    }
}

/* 关于分区 */
@Composable
private fun AboutSection() {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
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

/* 固定列宽 */
private val WEEK_FIELD_WIDTH = 84.dp
private val SECTION_LABEL_WIDTH = 72.dp
