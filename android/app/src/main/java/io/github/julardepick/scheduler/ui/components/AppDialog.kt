package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
 * 自绘对话框容器。圆角取浮层档 28dp,白色卡片面配轻阴影;
 * 标题 20sp,内容区可滚动,动作区等宽排列,输入法弹出时整体上移。
 */
@Composable
fun AppDialog(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissLabel: String = DISMISS_LABEL,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val fontScale = LocalDensity.current.fontScale
    val shape = RoundedCornerShape(Radii.overlay)
    val titleLine = (typography.heading.lineHeight.value * fontScale).dp
    val chrome = titleLine + TITLE_PADDING * 2 + Control.dialogActionHeight + ACTION_PADDING * 2

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.xl),
            contentAlignment = Alignment.Center,
        ) {
            val dialogMax = maxHeight * Control.dialogMaxHeightRatio
            val contentMax = (dialogMax - chrome).coerceAtLeast(MIN_CONTENT_HEIGHT)
            Column(
                modifier = modifier
                    .widthIn(max = MAX_DIALOG_WIDTH)
                    .fillMaxWidth()
                    .heightIn(max = dialogMax)
                    .shadow(Shadows.dialog, shape, clip = false)
                    .clip(shape)
                    .background(colors.panel)
                    .border(StrokeWidth.hairline, colors.outlineVariant, shape)
                    .semantics { paneTitle = title },
            ) {
                Text(
                    text = title,
                    style = typography.heading,
                    color = colors.onSurface,
                    modifier = Modifier.padding(
                        start = TITLE_PADDING,
                        end = TITLE_PADDING,
                        top = TITLE_PADDING,
                        bottom = Spacing.md,
                    ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = contentMax)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = TITLE_PADDING),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                    content = content,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(ACTION_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    AppButton(
                        label = dismissLabel,
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                        tone = AppButtonTone.Secondary,
                        fillWidth = true,
                    )
                    if (confirmLabel != null && onConfirm != null) {
                        AppButton(
                            label = confirmLabel,
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                            tone = if (destructive) AppButtonTone.Danger else AppButtonTone.Primary,
                            enabled = confirmEnabled,
                            fillWidth = true,
                        )
                    }
                }
                /* 对话框是独立窗口,主窗口的提示条会被遮住,故在对话框内再挂一份 */
                AppMessageBar(
                    host = LocalAppMessage.current,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/* 默认取消动作文案 */
private const val DISMISS_LABEL = "取消"

/* 标题与动作区内边距 */
private val TITLE_PADDING = 24.dp
private val ACTION_PADDING = 20.dp

/* 对话框最大宽度,平板与横屏不再铺满 */
private val MAX_DIALOG_WIDTH = 480.dp

/* 内容区最小高度,避免极端字号下被压缩成一条 */
private val MIN_CONTENT_HEIGHT = 96.dp
