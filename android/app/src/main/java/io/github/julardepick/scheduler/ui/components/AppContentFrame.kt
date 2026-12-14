package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * 内容宽度约束。列表与表单在宽屏上铺满整行会显得松散,
 * 统一限制最大宽度并水平居中;窄屏时自动退化为满宽。
 */
@Composable
fun AppContentFrame(
    modifier: Modifier = Modifier,
    maxContentWidth: Dp = CONTENT_MAX_WIDTH,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxContentWidth)
                .fillMaxHeight(),
            content = content,
        )
    }
}

/* 宽屏下的内容上限,窄屏不受影响 */
private val CONTENT_MAX_WIDTH = 960.dp
