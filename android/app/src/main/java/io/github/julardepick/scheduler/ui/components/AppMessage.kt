package io.github.julardepick.scheduler.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Motion
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Shadows
import io.github.julardepick.scheduler.ui.theme.Spacing
import io.github.julardepick.scheduler.ui.theme.StrokeWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* 提示语义,错误提示带左侧状态条 */
enum class MessageTone { Info, Danger }

/* 一条提示的内容与动作 */
@Immutable
data class AppMessage(
    val id: Long,
    val text: String,
    val actionLabel: String?,
    val tone: MessageTone,
    val onAction: (() -> Unit)?,
)

/* 提示宿主,保存当前提示并在停留时长后自动收起,新提示顶替旧提示 */
@Stable
class AppMessageHost(private val scope: CoroutineScope) {
    var current: AppMessage? by mutableStateOf(null)
        private set

    private var holdJob: Job? = null
    private var sequence = 0L

    fun show(text: String) {
        present(text = text, actionLabel = null, onAction = null, tone = MessageTone.Info)
    }

    fun show(text: String, tone: MessageTone) {
        present(text = text, actionLabel = null, onAction = null, tone = tone)
    }

    fun show(text: String, actionLabel: String, onAction: () -> Unit) {
        present(text = text, actionLabel = actionLabel, onAction = onAction, tone = MessageTone.Info)
    }

    fun show(text: String, actionLabel: String, onAction: () -> Unit, tone: MessageTone) {
        present(text = text, actionLabel = actionLabel, onAction = onAction, tone = tone)
    }

    /* 带撤销动作的提示: 停留时长延长,动作文案固定为「撤销」 */
    fun showUndo(text: String, onUndo: () -> Unit) {
        present(
            text = text,
            actionLabel = UNDO_LABEL,
            onAction = onUndo,
            tone = MessageTone.Info,
            holdMillis = Motion.MESSAGE_UNDO_HOLD_MILLIS,
        )
    }

    fun dismiss() {
        holdJob?.cancel()
        holdJob = null
        current = null
    }

    private fun present(
        text: String,
        actionLabel: String?,
        onAction: (() -> Unit)?,
        tone: MessageTone,
        holdMillis: Long = Motion.MESSAGE_HOLD_MILLIS,
    ) {
        holdJob?.cancel()
        sequence += 1
        current = AppMessage(sequence, text, actionLabel, tone, onAction)
        holdJob = scope.launch {
            delay(holdMillis)
            current = null
        }
    }
}

/* 撤销动作文案 */
private const val UNDO_LABEL: String = "撤销"

/* 供根容器创建提示宿主 */
@Composable
fun rememberAppMessageHost(): AppMessageHost {
    val scope = rememberCoroutineScope()
    return remember(scope) { AppMessageHost(scope) }
}

/* 供各界面取用提示宿主 */
val LocalAppMessage = staticCompositionLocalOf<AppMessageHost> {
    error("AppMessageHost 未注入")
}

/* 自绘提示条。悬浮圆角卡片,宽屏限制最大宽度,从底部滑入,读屏按礼貌级别播报 */
@Composable
fun AppMessageBar(host: AppMessageHost, modifier: Modifier = Modifier) {
    val message = host.current
    var shown by remember { mutableStateOf<AppMessage?>(null) }
    LaunchedEffect(message) {
        if (message != null) shown = message
    }
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.sm)) {
        AnimatedVisibility(
            visible = message != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }) +
                fadeIn(tween(durationMillis = Motion.MESSAGE_IN_MILLIS)),
            exit = slideOutVertically(targetOffsetY = { it }) +
                fadeOut(tween(durationMillis = Motion.MESSAGE_IN_MILLIS)),
        ) {
            val content = shown
            if (content != null) {
                MessageBarContent(message = content, onDismiss = host::dismiss)
            }
        }
    }
}

/* 提示条内容,卡片式浮层;危险提示在文字左侧加状态条 */
@Composable
private fun MessageBarContent(message: AppMessage, onDismiss: () -> Unit) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val shape = RoundedCornerShape(Radii.panel)
    Row(
        modifier = Modifier
            .widthIn(max = MAX_MESSAGE_WIDTH)
            .fillMaxWidth()
            .shadow(Shadows.floating, shape, clip = false)
            .clip(shape)
            .background(colors.panel)
            .border(StrokeWidth.hairline, colors.outlineVariant, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(min = Control.messageBarHeight)
            .padding(start = Spacing.lg, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (message.tone == MessageTone.Danger) {
            Box(
                modifier = Modifier
                    .width(STATUS_BAR_WIDTH)
                    .heightIn(min = STATUS_BAR_HEIGHT)
                    .background(colors.danger, RoundedCornerShape(Radii.pill)),
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
        }
        Text(
            text = message.text,
            style = typography.body.copy(fontSize = MESSAGE_TEXT_SIZE),
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val actionLabel = message.actionLabel
        val onAction = message.onAction
        if (actionLabel != null && onAction != null) {
            AppTextButton(
                label = actionLabel,
                onClick = {
                    onAction()
                    onDismiss()
                },
                tone = AppTextTone.Accent,
            )
        }
    }
}

/* 状态条尺寸 */
private val STATUS_BAR_WIDTH = 3.dp
private val STATUS_BAR_HEIGHT = 20.dp

/* 提示条最大宽度与文字字号 */
private val MAX_MESSAGE_WIDTH = 560.dp
private val MESSAGE_TEXT_SIZE = 14.sp
