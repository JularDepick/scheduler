package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.GridDensity
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalCourseColors
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/* 外观页: 深浅模式、品牌或动态取色、周末显示与网格密度,预览随选项即时变化 */
@Composable
fun AppearanceScreen(
    repository: SchedulerRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val settings = data.settings
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val fontScale = LocalDensity.current.fontScale
    val previewColor = LocalCourseColors.current[PREVIEW_COLOR_KEY]

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(title = "外观", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl),
        ) {
            SettingsGroup(label = "主题") {
                SettingSwitchRow(
                    title = "跟随系统深浅色",
                    subtitle = "随系统切换浅色与深色",
                    checked = settings.followSystemDark,
                    onCheckedChange = { value ->
                        repository.updateSettings { it.copy(followSystemDark = value) }
                    },
                )
                io.github.julardepick.scheduler.ui.components.AppDivider()
                SettingSwitchRow(
                    title = "深色模式",
                    subtitle = if (settings.followSystemDark) "跟随系统时不可调整" else null,
                    checked = settings.darkTheme,
                    enabled = !settings.followSystemDark,
                    onCheckedChange = { value ->
                        repository.updateSettings { it.copy(darkTheme = value) }
                    },
                )
                io.github.julardepick.scheduler.ui.components.AppDivider()
                SettingSwitchRow(
                    title = "动态取色",
                    subtitle = "Android 12 及以上跟随壁纸配色替代主色系",
                    checked = settings.dynamicColor,
                    onCheckedChange = { value ->
                        repository.updateSettings { it.copy(dynamicColor = value) }
                    },
                )
            }
            SettingsGroup(label = "课表显示") {
                SettingSwitchRow(
                    title = "显示周末",
                    subtitle = "课表展示周六与周日两列",
                    checked = settings.showWeekend,
                    onCheckedChange = { value ->
                        repository.updateSettings { it.copy(showWeekend = value) }
                    },
                )
                io.github.julardepick.scheduler.ui.components.AppDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(
                        text = "网格密度",
                        style = typography.body,
                        color = colors.onSurface,
                    )
                    SegmentedControl(
                        options = GridDensity.entries.map { density ->
                            Segment(value = density, label = densityName(density))
                        },
                        selected = settings.density,
                        onSelect = { density ->
                            repository.updateSettings { it.copy(density = density) }
                        },
                    )
                    Text(
                        text = "同时决定课表单节高度与课程块字号",
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            SettingsGroup(label = "预览") {
                CourseBlockPreview(
                    density = settings.density,
                    showWeekend = settings.showWeekend,
                    fontScale = fontScale,
                    container = previewColor.container,
                    content = previewColor.content,
                    border = previewColor.border,
                )
            }
        }
    }
}

/* 课程块与网格密度的轻量预览,不写回任何数据 */
@Composable
private fun CourseBlockPreview(
    density: GridDensity,
    showWeekend: Boolean,
    fontScale: Float,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    border: androidx.compose.ui.graphics.Color,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            repeat(if (showWeekend) PREVIEW_DAY_COUNT else PREVIEW_WEEKDAY_COUNT) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(PREVIEW_CELL_HEIGHT)
                        .background(
                            if (index == PREVIEW_DAY_INDEX) colors.todayTint else colors.panel,
                            RoundedCornerShape(Radii.control),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (index == PREVIEW_DAY_INDEX) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(PREVIEW_BLOCK_HEIGHT)
                                .background(container, shape)
                                .border(StrokeWidth.hairline, border, shape)
                                .padding(PREVIEW_BLOCK_PADDING),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                Text(
                                    text = "课程名",
                                    style = densityBlockStyle(density, typography),
                                    color = content,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "A101",
                                    style = typography.caption,
                                    color = content,
                                    maxLines = 1,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = PREVIEW_DAY_LABELS.getOrElse(index) { "" },
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            text = densityName(density) + " · 系统字号 " + formatScale(fontScale),
            style = typography.caption,
            color = colors.onSurfaceVariant,
        )
    }
}

/* 预览课程名的字重档位,与网格口径一致 */
@Composable
private fun densityBlockStyle(
    density: GridDensity,
    typography: io.github.julardepick.scheduler.ui.theme.AppTypography,
): androidx.compose.ui.text.TextStyle = when (density) {
    GridDensity.COMPACT -> typography.label
    GridDensity.STANDARD -> typography.body
    GridDensity.RELAXED -> typography.body
}

/* 字号倍率显示,保留两位小数 */
private fun formatScale(scale: Float): String {
    val hundredths = (scale * 100).toInt()
    val whole = hundredths / 100
    val rest = hundredths % 100
    return whole.toString() + "." + rest.toString().padStart(2, '0') + "x"
}

private const val PREVIEW_COLOR_KEY = "orange"
private const val PREVIEW_DAY_COUNT = 7
private const val PREVIEW_WEEKDAY_COUNT = 5
private const val PREVIEW_DAY_INDEX = 2
private val PREVIEW_DAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")
private val PREVIEW_CELL_HEIGHT = 64.dp
private val PREVIEW_BLOCK_HEIGHT = 52.dp
private val PREVIEW_BLOCK_PADDING = 6.dp
