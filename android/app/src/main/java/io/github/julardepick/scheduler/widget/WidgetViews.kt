package io.github.julardepick.scheduler.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 组件共用字号,与界面字号阶梯对应 */
internal val WIDGET_HEADER_TEXT = 12.sp
internal val WIDGET_TITLE_TEXT = 14.sp
internal val WIDGET_BODY_TEXT = 12.sp

/* 单条课次卡片,底色取课程色,文字取该配色的内容色 */
@Composable
internal fun WidgetCourseRow(
    entry: WidgetEntry,
    modifier: GlanceModifier = GlanceModifier,
) {
    val palette = WidgetPalette.course(entry.colorKey)
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(palette.container)
                .cornerRadius(Radii.control)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        ) {
            Text(
                text = entry.name,
                style = TextStyle(
                    color = palette.content,
                    fontSize = WIDGET_TITLE_TEXT,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Text(
                text = widgetSubtitle(entry),
                style = TextStyle(color = palette.content, fontSize = WIDGET_BODY_TEXT),
                maxLines = 1,
            )
        }
    }
}

/* 占满剩余空间的居中提示区 */
@Composable
internal fun ColumnScope.WidgetHintBox(text: String) {
    Box(
        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
        contentAlignment = Alignment.Center,
    ) {
        WidgetHintText(text)
    }
}

@Composable
internal fun WidgetHintText(
    text: String,
    modifier: GlanceModifier = GlanceModifier,
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = GlanceTheme.colors.onSurfaceVariant,
            fontSize = WIDGET_BODY_TEXT,
        ),
        maxLines = 2,
    )
}

/* 时间与地点拼接,地点为空时只留时间 */
internal fun widgetSubtitle(entry: WidgetEntry): String {
    val time = TimeFormat.clockRange(entry.startMinute, entry.endMinute)
    return if (entry.location.isBlank()) time else time + " · " + entry.location
}
