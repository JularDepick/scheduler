package io.github.julardepick.scheduler.ui.settings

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.SectionSlot
import io.github.julardepick.scheduler.data.model.TermSettings
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.components.AuthorFooter
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import java.time.LocalDate

/* 设置主界面,按学期、节次时间、外观、数据、关于分区 */
@Composable
fun SettingsScreen(repository: SchedulerRepository, modifier: Modifier = Modifier) {
    val data by repository.data.collectAsState()
    val message = LocalAppMessage.current
    var editingSlot by remember { mutableStateOf<SectionSlot?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle("学期")
        }
        item {
            TermSection(
                term = data.term,
                onNameChange = { name -> repository.updateTerm { it.copy(name = name) } },
                onWeeksChange = { weeks -> repository.updateTerm { it.copy(totalWeeks = weeks) } },
                onPickStartDate = { showStartDatePicker = true },
            )
        }
        item {
            SectionTitle("节次时间")
        }
        item {
            SectionTimeSection(
                sections = data.term.sections,
                onEdit = { slot -> editingSlot = slot },
                onAdd = {
                    val current = repository.data.value.term.sections
                    val lastEnd = current.lastOrNull()?.endMinute ?: DEFAULT_FIRST_START_MINUTE
                    val start = (lastEnd + SECTION_BREAK_MINUTES).coerceAtMost(LATEST_START_MINUTE)
                    val end = (start + SECTION_DURATION_MINUTES).coerceAtMost(DAY_END_MINUTE)
                    val slot = SectionSlot(index = current.size + 1, startMinute = start, endMinute = end)
                    repository.updateTerm { term -> term.copy(sections = normalizeSections(term.sections + slot)) }
                    message.show("已添加第 ${slot.index} 节")
                },
                onDeleteLast = {
                    val current = repository.data.value.term.sections
                    if (current.isEmpty()) {
                        message.show("没有可删除的节次")
                    } else {
                        repository.updateTerm { term -> term.copy(sections = normalizeSections(term.sections.dropLast(1))) }
                        message.show("已删除第 ${current.size} 节")
                    }
                },
            )
        }
        item {
            SectionTitle("外观")
        }
        item {
            AppearanceSection(
                settings = data.settings,
                onChange = { transform -> repository.updateSettings(transform) },
            )
        }
        item {
            SectionTitle("数据")
        }
        item {
            DataSection(
                courseCount = data.courses.size,
                eventCount = data.events.size,
                onClearCourses = {
                    val ids = repository.data.value.courses.map { it.id }
                    ids.forEach { id -> repository.deleteCourse(id) }
                    message.show("已清空全部课程")
                },
                onClearEvents = {
                    val ids = repository.data.value.events.map { it.id }
                    ids.forEach { id -> repository.deleteEvent(id) }
                    message.show("已清空全部日程")
                },
            )
        }
        item {
            SectionTitle("关于")
        }
        item {
            AboutSection()
        }
        item {
            AuthorFooter()
        }
    }

    if (showStartDatePicker) {
        StartDatePickerDialog(
            startEpochDay = data.term.startEpochDay,
            onDismiss = { showStartDatePicker = false },
            onSelect = { date ->
                val monday = WeekMath.startOfWeek(date)
                repository.updateTerm { it.copy(startEpochDay = monday.toEpochDay()) }
                showStartDatePicker = false
                message.show("开学日期已设为 ${TimeFormat.date(monday)}")
            },
        )
    }

    val slot = editingSlot
    if (slot != null) {
        SectionTimeEditorDialog(
            slot = slot,
            onDismiss = { editingSlot = null },
            onConfirm = { startMinute, endMinute ->
                repository.updateTerm { term ->
                    val replaced = term.sections.map {
                        if (it.index == slot.index) it.copy(startMinute = startMinute, endMinute = endMinute) else it
                    }
                    term.copy(sections = normalizeSections(replaced))
                }
                editingSlot = null
                message.show("第 ${slot.index} 节时间已更新")
            },
        )
    }
}

/* 分区小标题 */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/* 学期分区 */
@Composable
private fun TermSection(
    term: TermSettings,
    onNameChange: (String) -> Unit,
    onWeeksChange: (Int) -> Unit,
    onPickStartDate: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = term.name,
                onValueChange = onNameChange,
                label = { Text("学期名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickStartDate)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "开学第一周周一",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = TimeFormat.date(LocalDate.ofEpochDay(term.startEpochDay)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "选择",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            WeekCountRow(
                weeks = term.totalWeeks,
                onWeeksChange = onWeeksChange,
            )
        }
    }
}

/* 总周数步进输入 */
@Composable
private fun WeekCountRow(weeks: Int, onWeeksChange: (Int) -> Unit) {
    var text by remember(weeks) { mutableStateOf(weeks.toString()) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "总周数",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { onWeeksChange((weeks - 1).coerceAtLeast(MIN_WEEKS)) },
            enabled = weeks > MIN_WEEKS,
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
                digits.toIntOrNull()?.let { value -> onWeeksChange(value.coerceIn(MIN_WEEKS, MAX_WEEKS)) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(84.dp),
        )
        IconButton(
            onClick = { onWeeksChange((weeks + 1).coerceAtMost(MAX_WEEKS)) },
            enabled = weeks < MAX_WEEKS,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "增加总周数",
            )
        }
    }
}

/* 节次时间分区 */
@Composable
private fun SectionTimeSection(
    sections: List<SectionSlot>,
    onEdit: (SectionSlot) -> Unit,
    onAdd: () -> Unit,
    onDeleteLast: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            if (sections.isEmpty()) {
                Text(
                    text = "暂无节次,可先添加一节",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                sections.forEachIndexed { position, slot ->
                    if (position > 0) HorizontalDivider()
                    SectionTimeRow(slot = slot, onClick = { onEdit(slot) })
                }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onAdd) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加节次")
                }
                ConfirmActionButton(
                    label = "删除末节",
                    confirmLabel = "确认删除",
                    onConfirm = onDeleteLast,
                )
            }
        }
    }
}

/* 单节时间行,点击进入编辑 */
@Composable
private fun SectionTimeRow(slot: SectionSlot, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "第 ${slot.index} 节",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = "${TimeFormat.clock(slot.startMinute)} - ${TimeFormat.clock(slot.endMinute)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "编辑第 ${slot.index} 节",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/* 外观分区 */
@Composable
private fun AppearanceSection(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            SwitchRow(
                title = "动态取色",
                description = "Android 12 及以上跟随壁纸配色",
                checked = settings.dynamicColor,
                onCheckedChange = { value -> onChange { it.copy(dynamicColor = value) } },
            )
            HorizontalDivider()
            SwitchRow(
                title = "跟随系统深浅色",
                description = "关闭后可手动指定深浅色",
                checked = settings.followSystemDark,
                onCheckedChange = { value -> onChange { it.copy(followSystemDark = value) } },
            )
            HorizontalDivider()
            SwitchRow(
                title = "深色模式",
                description = if (settings.followSystemDark) "跟随系统时不可调整" else "手动指定深色外观",
                checked = settings.darkTheme,
                enabled = !settings.followSystemDark,
                onCheckedChange = { value -> onChange { it.copy(darkTheme = value) } },
            )
            HorizontalDivider()
            SwitchRow(
                title = "显示周末",
                description = "关闭后课程表只展示工作日",
                checked = settings.showWeekend,
                onCheckedChange = { value -> onChange { it.copy(showWeekend = value) } },
            )
        }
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
    ListItem(
        headlineContent = { Text(text = title) },
        supportingContent = {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
        modifier = Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) },
    )
}

/* 数据分区 */
@Composable
private fun DataSection(
    courseCount: Int,
    eventCount: Int,
    onClearCourses: () -> Unit,
    onClearEvents: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "课程 $courseCount 门,日程 $eventCount 条",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                ConfirmActionButton(
                    label = "清空全部课程",
                    confirmLabel = "确认清空课程",
                    onConfirm = onClearCourses,
                )
                ConfirmActionButton(
                    label = "清空全部日程",
                    confirmLabel = "确认清空日程",
                    onConfirm = onClearEvents,
                )
            }
        }
    }
}

/* 关于分区 */
@Composable
private fun AboutSection() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = AppMetadata.APP_NAME,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "版本 $APP_VERSION",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "作者: ${AppMetadata.AUTHOR_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/* 重建节次序号,保证从 1 连续 */
private fun normalizeSections(sections: List<SectionSlot>): List<SectionSlot> =
    sections.mapIndexed { position, slot -> slot.copy(index = position + 1) }

/* 应用版本,展示于关于分区 */
private const val APP_VERSION = "0.1.0"

/* 总周数取值范围 */
private const val MIN_WEEKS = 1
private const val MAX_WEEKS = 30

/* 节次追加规则: 上一节结束后间隔 10 分钟,单节 45 分钟 */
private const val SECTION_BREAK_MINUTES = 10
private const val SECTION_DURATION_MINUTES = 45
private const val DEFAULT_FIRST_START_MINUTE = 8 * 60
private const val LATEST_START_MINUTE = 23 * 60
private const val DAY_END_MINUTE = 24 * 60

/* 每天的毫秒数,用于日期选择器的毫秒与天数换算 */
private const val MILLIS_PER_DAY = 86_400_000L
