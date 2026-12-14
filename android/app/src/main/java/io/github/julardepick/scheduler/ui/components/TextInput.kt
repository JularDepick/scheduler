package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.coroutines.flow.drop

/*
 * 自绘文本输入。浅底圆角填充,高 52dp,标签常驻字段上方;
 * 聚焦时描边换强调色,错误态描边与内联文案同时转危险色并带无障碍错误语义。
 */
@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    errorText: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else MULTILINE_MAX_LINES,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val interaction = remember { MutableInteractionSource() }
    val focusState = interaction.collectIsFocusedAsState()
    val focused = focusState.value
    val invalid = errorText != null
    val shape = RoundedCornerShape(Radii.control)
    val lineColor = when {
        invalid -> colors.danger
        focused -> colors.fieldLineFocused
        else -> colors.outlineVariant
    }
    val lineWidth = if (focused || invalid) StrokeWidth.focus else StrokeWidth.hairline

    /* 焦点只在真正变化时上报: 首次进入组合不回调,避免页面把「未聚焦」当成「失焦」 */
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    LaunchedEffect(interaction) {
        snapshotFlow { focusState.value }.drop(1).collect { currentOnFocusChange.value(it) }
    }

    Column(modifier = modifier) {
        if (label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.xs, bottom = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = typography.label,
                    color = when {
                        invalid -> colors.danger
                        focused -> colors.accentToday
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (required) {
                    Text(
                        text = REQUIRED_MARK,
                        style = typography.caption,
                        color = colors.danger,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = Spacing.xs),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Control.fieldHeight)
                .background(
                    if (enabled) colors.surfaceVariant else colors.surfaceVariant.copy(alpha = DISABLED_ALPHA),
                    shape,
                )
                .border(lineWidth, lineColor, shape)
                .semantics { errorText?.let { error(it) } },
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
                enabled = enabled,
                textStyle = typography.body.copy(
                    color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                ),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                singleLine = singleLine,
                maxLines = maxLines,
                visualTransformation = visualTransformation,
                interactionSource = interaction,
                cursorBrush = SolidColor(colors.accentToday),
                decorationBox = { innerTextField ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (value.isEmpty() && placeholder != null) {
                                Text(
                                    text = placeholder,
                                    style = typography.body,
                                    color = colors.onSurfaceVariant.copy(alpha = PLACEHOLDER_ALPHA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        if (trailing != null) trailing()
                    }
                },
            )
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = typography.caption,
                color = colors.danger,
                modifier = Modifier.padding(start = Spacing.xs, top = Spacing.xs),
            )
        }
    }
}

/* 必填标记文案 */
private const val REQUIRED_MARK = "必填"

/* 多行输入的行数上限 */
private const val MULTILINE_MAX_LINES = 4

/* 占位文案不透明度 */
private const val PLACEHOLDER_ALPHA = 0.72f

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.55f
