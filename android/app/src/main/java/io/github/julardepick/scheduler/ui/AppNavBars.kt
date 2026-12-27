package io.github.julardepick.scheduler.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.components.rememberPressedColor
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/* 宽屏左侧导航栏: 顶部品牌块,下方每个目标为图标加文字 */
@Composable
internal fun AppNavRail(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(NAV_RAIL_WIDTH)
            .background(colors.surface)
            .statusBarsPadding()
            .padding(vertical = Spacing.md, horizontal = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(BRAND_SIZE)
                .background(colors.accentToday, RoundedCornerShape(Radii.control)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = BRAND_LETTER,
                style = typography.heading,
                color = colors.onAccent,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.lg))
        AppTab.entries.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            val pressedColor = rememberPressedColor(interaction)
            val background by animateColorAsState(
                targetValue = if (selected) colors.accentContainer else Color.Transparent,
                animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
                label = "railBackground",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) colors.accentToday else colors.onSurfaceVariant,
                animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
                label = "railContent",
            )
            val icon = ImageVector.vectorResource(tab.iconRes)
            val shape = RoundedCornerShape(Radii.control)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xs)
                    .clip(shape)
                    .background(background)
                    .background(pressedColor)
                    .selectable(
                        selected = selected,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(NAV_RAIL_ICON_SIZE),
                )
                Spacer(modifier = Modifier.height(Spacing.xxs))
                Text(
                    text = tab.label,
                    style = typography.caption,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* 窄屏底部导航: 悬浮圆角面板,选中项填充浅强调色 */
@Composable
internal fun AppBottomBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.panel)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(Shadows.floating, shape, clip = false)
                .clip(shape)
                .background(colors.panel)
                .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                .padding(BOTTOM_BAR_INSET),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTab.entries.forEachIndexed { index, tab ->
                BottomTabItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* 单个导航项: 图标与标签上下排列,选中态由浅底与强调色共同表达 */
@Composable
private fun BottomTabItem(
    tab: AppTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val pressedColor = rememberPressedColor(interaction)
    val background by animateColorAsState(
        targetValue = if (selected) colors.accentContainer else Color.Transparent,
        animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
        label = "tabBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accentToday else colors.onSurfaceVariant,
        animationSpec = tween(durationMillis = Motion.SEGMENT_MILLIS),
        label = "tabContent",
    )
    val icon = ImageVector.vectorResource(tab.iconRes)
    val shape = RoundedCornerShape(Radii.control)
    Column(
        modifier = modifier
            .heightIn(min = TAB_MIN_HEIGHT)
            .clip(shape)
            .background(background)
            .background(pressedColor)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(TAB_ICON_SIZE),
        )
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = tab.label,
            style = typography.caption,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 宽屏断点: 横向空间足够时改用左侧导航栏 */
internal val WIDE_LAYOUT_MIN_WIDTH = 840.dp

/* 左侧导航栏宽度与品牌块 */
private val NAV_RAIL_WIDTH = 92.dp
private val NAV_RAIL_ICON_SIZE = 24.dp
private val BRAND_SIZE = 44.dp
internal const val BRAND_LETTER = "S"

/* 底部导航项尺寸 */
private val TAB_MIN_HEIGHT = 56.dp
private val TAB_ICON_SIZE = 24.dp
private val BOTTOM_BAR_INSET = 4.dp
