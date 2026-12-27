package io.github.julardepick.scheduler.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.julardepick.scheduler.ui.AppMetadata
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppPanel
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Radii
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 关于页: 品牌标识、版本、作者与本地离线说明 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(title = "关于", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl),
        ) {
            AppPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.pageHorizontal, vertical = Spacing.md),
                padding = Spacing.lg,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(BRAND_BADGE_SIZE)
                            .background(colors.accentToday, RoundedCornerShape(Radii.panel)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = BRAND_LETTER,
                            style = typography.title,
                            color = colors.onAccent,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    ) {
                        Text(
                            text = AppMetadata.APP_NAME,
                            style = typography.body.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface,
                        )
                        Text(
                            text = "版本 " + AppMetadata.APP_VERSION,
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = "离线课表与日程",
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            SettingsGroup(label = "作者") {
                AppListRow(
                    title = AppMetadata.AUTHOR_NAME,
                    subtitle = AppMetadata.AUTHOR_URL,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(AppMetadata.AUTHOR_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    onClickLabel = "打开作者主页",
                )
            }
            SettingsGroup(label = "数据与隐私") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        text = "全部课表、日程与设置仅保存在本机应用私有目录。",
                        style = typography.caption,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "导入与导出由本机文件选择器完成,不上传任何服务器,不含账号、广告与统计。",
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            SettingsGroup(label = "格式兼容") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        text = "私有 JSON 完整保存课表结构与调课记录,可备份与恢复。",
                        style = typography.caption,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "ICS 日历与 WakeUp 课表可导入导出,CSV 模板可批量录入课程。",
                        style = typography.caption,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            AppDivider(modifier = Modifier.padding(top = Spacing.sm))
        }
    }
}

private val BRAND_BADGE_SIZE = 56.dp
private const val BRAND_LETTER = "S"
