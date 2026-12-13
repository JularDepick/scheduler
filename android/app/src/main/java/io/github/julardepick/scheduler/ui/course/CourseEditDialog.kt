package io.github.julardepick.scheduler.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Course
import io.github.julardepick.scheduler.data.model.TermSettings
import io.github.julardepick.scheduler.data.model.WeekParity
import io.github.julardepick.scheduler.data.model.WeekRange
import io.github.julardepick.scheduler.data.model.weekdayShortNames
import io.github.julardepick.scheduler.ui.components.ConfirmActionButton
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.theme.CoursePalette

/* 课程编辑对话框,initial 为空表示新增,新增时 id 回传空字符串由调用方生成 */
@Composable
fun CourseEditDialog(
    initial: Course?,
    term: TermSettings,
    onDismiss: () -> Unit,
    onConfirm: (Course) -> Unit,
    onDelete: ((Course) -> Unit)? = null,
) {
    val message = LocalAppMessage.current
    val existing = initial
    val deleteHandler = onDelete
    val sectionIndexes = term.sections.map { it.index }.ifEmpty { listOf(1) }
    val totalWeeks = term.totalWeeks.coerceAtLeast(1)
    val initialWeeks = initial?.weeks

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var teacher by remember { mutableStateOf(initial?.teacher ?: "") }
    var location by remember { mutableStateOf(initial?.location ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var weekday by remember { mutableIntStateOf(initial?.weekday ?: 1) }
    var startSection by remember { mutableIntStateOf(initial?.startSection ?: sectionIndexes.first()) }
    var endSection by remember { mutableIntStateOf(initial?.endSection ?: sectionIndexes.first()) }
    var weekStart by remember { mutableIntStateOf((initialWeeks?.start ?: 1).coerceIn(1, totalWeeks)) }
    var weekEnd by remember { mutableIntStateOf((initialWeeks?.end ?: totalWeeks).coerceIn(1, totalWeeks)) }
    var parity by remember { mutableStateOf(initialWeeks?.parity ?: WeekParity.ALL) }
    var colorIndex by remember { mutableIntStateOf(initial?.colorIndex ?: 0) }

    val submit: () -> Unit = {
        when {
            name.isBlank() -> message.show("请填写课程名称")
            endSection < startSection -> message.show("结束节次不能小于起始节次")
            weekStart > weekEnd -> message.show("周次起始不能大于结束")
            else -> onConfirm(
                Course(
                    id = initial?.id ?: "",
                    name = name.trim(),
                    teacher = teacher.trim(),
                    location = location.trim(),
                    weekday = weekday.coerceIn(1, 7),
                    startSection = startSection,
                    endSection = endSection,
                    weeks = WeekRange(start = weekStart, end = weekEnd, parity = parity),
                    colorIndex = colorIndex,
                    note = note.trim(),
                ),
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = if (initial == null) "添加课程" else "编辑课程") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(text = "课程名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text(text = "教师") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(text = "地点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                FieldLabel(text = "星期")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (day in 1..7) {
                        ChoiceChip(
                            label = weekdayShortNames[day - 1],
                            selected = weekday == day,
                            onClick = { weekday = day },
                        )
                    }
                }
                FieldLabel(text = "起始节次")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sectionIndexes.forEach { index ->
                        ChoiceChip(
                            label = index.toString(),
                            selected = startSection == index,
                            onClick = {
                                startSection = index
                                if (endSection < index) endSection = index
                            },
                        )
                    }
                }
                FieldLabel(text = "结束节次")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sectionIndexes.filter { it >= startSection }.forEach { index ->
                        ChoiceChip(
                            label = index.toString(),
                            selected = endSection == index,
                            onClick = { endSection = index },
                        )
                    }
                }
                FieldLabel(text = "周次")
                StepperRow(
                    label = "起始",
                    value = weekStart,
                    min = 1,
                    max = weekEnd,
                    onChange = { weekStart = it },
                )
                StepperRow(
                    label = "结束",
                    value = weekEnd,
                    min = weekStart,
                    max = totalWeeks,
                    onChange = { weekEnd = it },
                )
                FieldLabel(text = "单双周")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    parityOptions.forEach { option ->
                        ChoiceChip(
                            label = option.second,
                            selected = parity == option.first,
                            onClick = { parity = option.first },
                        )
                    }
                }
                FieldLabel(text = "颜色")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(CoursePalette.size) { index ->
                        val selected = colorIndex == index
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(CoursePalette.container(index))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { colorIndex = index },
                        )
                    }
                }
                FieldLabel(text = "备注")
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(text = "备注") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = submit) {
                Text(text = "保存")
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (existing != null && deleteHandler != null) {
                    ConfirmActionButton(
                        label = "删除课程",
                        confirmLabel = "确认删除",
                        onConfirm = { deleteHandler(existing) },
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(text = "取消")
                }
            }
        },
    )
}

/* 表单分组标题 */
@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

/* 单选胶囊按钮 */
@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val container = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

/* 周次加减控件 */
@Composable
private fun StepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp),
        )
        TextButton(onClick = { if (value > min) onChange(value - 1) }, enabled = value > min) {
            Text(text = "-")
        }
        Text(
            text = "第 $value 周",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = { if (value < max) onChange(value + 1) }, enabled = value < max) {
            Text(text = "+")
        }
    }
}

/* 单双周选项与文案 */
private val parityOptions: List<Pair<WeekParity, String>> = listOf(
    WeekParity.ALL to "每周",
    WeekParity.ODD to "单周",
    WeekParity.EVEN to "双周",
)