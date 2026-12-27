package io.github.julardepick.scheduler.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.store.LoadResult
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppSwitch
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.importing.DiagnosticGroups
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/* 加载结论的级别,决定提示的强调色 */
enum class LoadNoticeLevel {
    WARNING,
    ERROR,
}

/* 加载结论的可读描述,提示条与数据备份页共用 */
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
            "或在数据与备份页清空数据: 会先把原文件另存到 corrupt 目录,再以空数据开始",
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

/* 加载结论提示条,出现在标签页顶部,可进入数据与备份页查看详情 */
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

/* 加载结论的完整内容,含事实与问题清单,数据与备份页使用 */
@Composable
fun LoadNoticeCard(notice: LoadNotice, modifier: Modifier = Modifier) {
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
internal fun noticeAccent(level: LoadNoticeLevel): Color {
    val colors = LocalSemanticColors.current
    return when (level) {
        LoadNoticeLevel.WARNING -> colors.accentConflict
        LoadNoticeLevel.ERROR -> colors.danger
    }
}

/* 设置分组: 小号标题在上,面板紧跟 */
@Composable
internal fun SettingsGroup(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = LocalAppTypography.current.label,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(
                start = Spacing.pageHorizontal + Spacing.lg,
                end = Spacing.pageHorizontal,
                top = Spacing.md,
                bottom = Spacing.xs,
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

/* 开关行,开关是唯一命中区,整行不再叠加点击以避免重复切换 */
@Composable
internal fun SettingSwitchRow(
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

/* 无数据可编辑时的单行说明 */
@Composable
internal fun SettingsHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalAppTypography.current.caption,
        color = LocalSemanticColors.current.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.md),
    )
}

/* 数值步进行,取值收敛到允许范围 */
@Composable
internal fun StepRow(
    title: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    unit: String = "",
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.pageHorizontal, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = typography.body, color = colors.onSurface)
            if (subtitle != null) {
                Text(text = subtitle, style = typography.caption, color = colors.onSurfaceVariant)
            }
        }
        io.github.julardepick.scheduler.ui.components.AppIconButton(
            icon = io.github.julardepick.scheduler.ui.icons.AppIcons.ChevronLeft,
            contentDescription = "减少" + title,
            enabled = enabled && value > range.first,
            onClick = { onChange((value - 1).coerceAtLeast(range.first)) },
        )
        Text(
            text = value.toString() + unit,
            style = typography.numeric,
            color = colors.onSurface,
            modifier = Modifier.width(STEP_VALUE_WIDTH),
        )
        io.github.julardepick.scheduler.ui.components.AppIconButton(
            icon = io.github.julardepick.scheduler.ui.icons.AppIcons.ChevronRight,
            contentDescription = "增加" + title,
            enabled = enabled && value < range.last,
            onClick = { onChange((value + 1).coerceAtMost(range.last)) },
        )
    }
}

private val STATUS_BAR_WIDTH = 4.dp
private val STATUS_BAR_HEIGHT = 48.dp
private val STEP_VALUE_WIDTH = 64.dp
