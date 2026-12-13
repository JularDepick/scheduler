package io.github.julardepick.scheduler.ui.timetable

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 周次切换条: 左侧切换周次,右侧回到本周;当前周次取强调色,与今天同源 */
@Composable
fun WeekSelector(
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typography = LocalAppTypography.current
    val semantic = LocalSemanticColors.current
    val isCurrent = week == currentWeek
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = week > FIRST_WEEK) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "上一周",
                tint = if (week > FIRST_WEEK) semantic.onSurface else semantic.outlineVariant,
            )
        }
        Text(
            text = "第 $week 周",
            style = typography.title,
            color = if (isCurrent) semantic.accentToday else semantic.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Spacing.xs),
        )
        IconButton(onClick = onNext, enabled = week < totalWeeks) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "下一周",
                tint = if (week < totalWeeks) semantic.onSurface else semantic.outlineVariant,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onCurrent, enabled = !isCurrent) {
            Text(
                text = "本周",
                style = typography.label,
                color = if (isCurrent) semantic.outline else semantic.accentToday,
            )
        }
    }
}

/* 学期首周序号 */
private const val FIRST_WEEK = 1