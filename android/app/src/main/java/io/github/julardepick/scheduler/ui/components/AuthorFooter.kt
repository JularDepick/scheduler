package io.github.julardepick.scheduler.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 页面底部的作者信息,字号取字体阶梯最末档 */
@Composable
fun AuthorFooter(modifier: Modifier = Modifier) {
    Text(
        text = AppMetadata.AUTHOR_LABEL,
        style = LocalAppTypography.current.caption,
        color = LocalSemanticColors.current.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
    )
}