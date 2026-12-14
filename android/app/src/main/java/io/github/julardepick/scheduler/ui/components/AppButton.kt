package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii

/* 按钮语义,主次与破坏性动作区分底色与描边 */
enum class AppButtonTone { Primary, Secondary, Danger }

/* 文字按钮语义,中性用于次要动作,强调用于撤销等一次性出口 */
enum class AppTextTone { Neutral, Accent, Danger }

/*
 * 自绘按钮。视觉高 48dp,命中区由外层撑到 48dp;
 * 主按钮实心强调色,次按钮浅底,破坏性按钮实心危险色,按下时颜色向文字色混合。
 */
@Composable
fun AppButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: AppButtonTone = AppButtonTone.Primary,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    onClickLabel: String? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val baseContainer = when (tone) {
        AppButtonTone.Primary -> colors.accentToday
        AppButtonTone.Secondary -> colors.accentContainer
        AppButtonTone.Danger -> colors.danger
    }
    val baseContent = when (tone) {
        AppButtonTone.Primary -> colors.onAccent
        AppButtonTone.Secondary -> colors.onAccentContainer
        AppButtonTone.Danger -> colors.onDanger
    }
    val container = when {
        !enabled -> baseContainer.copy(alpha = DISABLED_ALPHA)
        pressed -> lerp(baseContainer, baseContent, PRESSED_CONTENT_MIX)
        else -> baseContainer
    }
    val content = if (enabled) baseContent else baseContent.copy(alpha = DISABLED_ALPHA)
    Box(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = Control.touchTarget)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .height(Control.buttonHeight)
                .background(container, shape)
                .padding(horizontal = Control.buttonPaddingH),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = typography.label.copy(fontSize = BUTTON_TEXT_SIZE, fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* 行内文字按钮,命中区 48dp,无最小宽度限制以贴合行内排版 */
@Composable
fun AppTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: AppTextTone = AppTextTone.Neutral,
    enabled: Boolean = true,
    onClickLabel: String? = null,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val base = when (tone) {
        AppTextTone.Neutral -> colors.onSurfaceVariant
        AppTextTone.Accent -> colors.accentToday
        AppTextTone.Danger -> colors.danger
    }
    val tint = if (enabled) base else base.copy(alpha = DISABLED_ALPHA)
    Box(
        modifier = modifier
            .heightIn(min = Control.touchTarget)
            .background(if (pressed && enabled) colors.pressed else Color.Transparent, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = Control.buttonPaddingH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = typography.label.copy(fontSize = TEXT_BUTTON_SIZE, fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* 图标按钮,命中区固定 48dp,图标视觉 24dp;tonal 为真时带浅色底 */
@Composable
fun AppIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalSemanticColors.current.onSurfaceVariant,
    onClickLabel: String? = null,
    tonal: Boolean = false,
) {
    val colors = LocalSemanticColors.current
    val shape = RoundedCornerShape(Radii.control)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background = when {
        pressed && enabled -> colors.pressed
        tonal -> colors.surfaceVariant
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .size(Control.touchTarget)
            .background(background, shape)
            /* 描述挂在整个命中区上, 读屏聚焦到 48dp 按钮而不是里面的 24dp 图标 */
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = DISABLED_ALPHA),
            modifier = Modifier.size(Control.iconSize),
        )
    }
}

/* 按下时底色向文字色混合的比例 */
private const val PRESSED_CONTENT_MIX = 0.12f

/* 禁用态不透明度 */
private const val DISABLED_ALPHA = 0.38f

/* 按钮与文字按钮字号 */
private val BUTTON_TEXT_SIZE = 14.sp
private val TEXT_BUTTON_SIZE = 14.sp
