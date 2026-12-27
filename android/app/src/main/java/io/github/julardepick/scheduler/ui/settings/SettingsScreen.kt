package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.domain.WeekMath
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.PageHeader
import io.github.julardepick.scheduler.ui.icons.AppIcons
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import java.time.LocalDate

/*
 * 设置首页。分组入口直通各二级页,每项只给一行当前状态摘要;
 * 导入、导出与清空等数据操作集中在数据与备份页。
 */
@Composable
fun SettingsScreen(
    repository: SchedulerRepository,
    onOpenTimetables: () -> Unit,
    onOpenTerm: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val colors = LocalSemanticColors.current
    val timetable = data.timetables.firstOrNull { it.id == data.activeTimetableId }
        ?: data.timetables.firstOrNull()
    val today = LocalDate.now()
    val termSummary = remember(timetable, today) {
        if (timetable == null) {
            "还没有课表"
        } else {
            val week = WeekMath.weekOf(timetable, today)
            val status = when {
                week < 1 -> "学期未开始"
                week > timetable.totalWeeks -> "学期已结束"
                else -> "第 " + week + " 周"
            }
            timetable.name + " · " + status + " · " + TimeFormat.date(LocalDate.ofEpochDay(timetable.startEpochDay))
        }
    }
    val appearanceSummary = buildString {
        append(if (data.settings.followSystemDark) "跟随系统" else if (data.settings.darkTheme) "深色" else "浅色")
        append(" · ")
        append(if (data.settings.dynamicColor) "动态取色" else "品牌主题")
        append(" · ")
        append(densityName(data.settings.density))
    }
    val reminderSummary = if (data.settings.reminderEnabled) {
        "已开启 · 提前 " + data.settings.reminderLeadMinutes + " 分钟"
    } else {
        "未开启"
    }
    val dataSummary = "课程 " + data.courses.size + " 门 · 课次 " + data.sessions.size +
        " 条 · 日程 " + data.events.size + " 条"

    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = Control.contentMaxWidth),
    ) {
        PageHeader(
            title = "设置",
            subtitle = AppMetadata.APP_NAME + " " + AppMetadata.APP_VERSION,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            item {
                SettingsGroup(label = "课表") {
                    SettingsEntry(
                        icon = AppIcons.Layers,
                        title = "课表管理",
                        subtitle = data.timetables.size.toString() + " 张课表 · 当前 " +
                            (timetable?.name ?: "无"),
                        onClick = onOpenTimetables,
                    )
                    AppDivider()
                    SettingsEntry(
                        icon = AppIcons.Clock,
                        title = "学期与节次时间",
                        subtitle = termSummary,
                        onClick = onOpenTerm,
                    )
                }
            }
            item {
                SettingsGroup(label = "偏好") {
                    SettingsEntry(
                        icon = AppIcons.Palette,
                        title = "外观",
                        subtitle = appearanceSummary,
                        onClick = onOpenAppearance,
                    )
                    AppDivider()
                    SettingsEntry(
                        icon = AppIcons.Bell,
                        title = "提醒",
                        subtitle = reminderSummary,
                        onClick = onOpenReminders,
                    )
                }
            }
            item {
                SettingsGroup(label = "数据") {
                    SettingsEntry(
                        icon = AppIcons.Data,
                        title = "数据与备份",
                        subtitle = dataSummary,
                        onClick = onOpenData,
                    )
                }
            }
            item {
                SettingsGroup(label = "关于") {
                    SettingsEntry(
                        icon = AppIcons.Info,
                        title = "关于 " + AppMetadata.APP_NAME,
                        subtitle = "版本 " + AppMetadata.APP_VERSION,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

/* 设置入口行,左侧图标置于浅色圆角块中 */
@Composable
private fun SettingsEntry(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.control)
    AppListRow(
        title = title,
        subtitle = subtitle,
        leading = {
            Box(
                modifier = Modifier
                    .size(ENTRY_ICON_BOX)
                    .background(colors.accentContainer, shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentToday,
                    modifier = Modifier.size(Control.iconSize),
                )
            }
        },
        onClick = onClick,
        onClickLabel = "打开" + title,
    )
}

/* 密度档位名称 */
internal fun densityName(density: GridDensity): String = when (density) {
    GridDensity.COMPACT -> "紧凑"
    GridDensity.STANDARD -> "标准"
    GridDensity.RELAXED -> "宽松"
}

private val ENTRY_ICON_BOX = 40.dp
