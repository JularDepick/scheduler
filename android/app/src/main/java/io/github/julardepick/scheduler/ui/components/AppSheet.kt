package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth

/*
 * 通用底部面板。贴底对齐,上沿圆角取浮层档,面板色配浮层阴影;
 * 标题与动作条固定,中间内容可滚动,输入法弹出时整体上移。
 * 面板位于独立窗口,内部再挂一份提示条避免被主窗口遮住。
 */
@Composable
fun AppSheet(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(topStart = Radii.overlay, topEnd = Radii.overlay)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val panelMax = maxHeight * PANEL_MAX_HEIGHT_RATIO
            val chrome = PANEL_CHROME_HEIGHT * LocalDensity.current.fontScale
            val contentMax = (panelMax - chrome).coerceAtLeast(MIN_CONTENT_HEIGHT)
            Column(
                modifier = modifier
                    .widthIn(max = MAX_SHEET_WIDTH)
                    .fillMaxWidth()
                    .heightIn(max = panelMax)
                    .shadow(Shadows.dialog, shape, clip = false)
                    .clip(shape)
                    .background(colors.panel, shape)
                    .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                    .navigationBarsPadding()
                    .semantics { paneTitle = title },
            ) {
                Text(
                    text = title,
                    style = typography.heading,
                    color = colors.onSurface,
                    modifier = Modifier.padding(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = Spacing.lg,
                        bottom = Spacing.sm,
                    ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = contentMax)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    content = content,
                )
                if (actions != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(Control.actionGap),
                        content = actions,
                    )
                }
                AppMessageBar(
                    host = LocalAppMessage.current,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/* 面板最多占屏高比例 */
private const val PANEL_MAX_HEIGHT_RATIO = 0.88f

/* 标题与动作条估算高度,用于给滚动内容留出上限 */
private val PANEL_CHROME_HEIGHT = 120.dp

/* 内容区最小高度 */
private val MIN_CONTENT_HEIGHT = 96.dp

/* 宽屏下底部面板最大宽度 */
private val MAX_SHEET_WIDTH = 640.dp
