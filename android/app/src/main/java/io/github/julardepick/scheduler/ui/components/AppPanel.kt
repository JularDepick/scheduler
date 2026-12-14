package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 面板容器。圆角 20dp,面比页面底高一档,1dp 浅描边加轻阴影;
 * 阴影只用于把卡片从页面底上托起,不叠加过重的高程。
 */
@Composable
fun AppPanel(
    modifier: Modifier = Modifier,
    padding: Dp = Control.panelPadding,
    bordered: Boolean = true,
    elevation: Dp = Shadows.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.panel)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(colors.panel)
            .then(
                if (bordered) {
                    Modifier.border(StrokeWidth.hairline, colors.outlineVariant, shape)
                } else {
                    Modifier
                },
            )
            .padding(padding),
        content = content,
    )
}

/* 极浅 1dp 分隔,只用于同类可点行之间,分区之间改用留白 */
@Composable
fun AppDivider(modifier: Modifier = Modifier) {
    val colors = LocalSemanticColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StrokeWidth.hairline)
            .background(colors.outlineVariant.copy(alpha = DIVIDER_ALPHA))
            .clearAndSetSemantics {},
    )
}

/* 分区留白,替代分区之间的分隔线 */
@Composable
fun SectionGap(modifier: Modifier = Modifier, height: Dp = Spacing.sectionGap) {
    Spacer(modifier = modifier.height(height))
}

/* 分隔线不透明度,比描边更浅 */
private const val DIVIDER_ALPHA = 0.6f
