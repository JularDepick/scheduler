package io.github.julardepick.scheduler.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.platform.LocalContext
import io.github.julardepick.scheduler.data.model.UserSettings
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.ui.components.AppDivider
import io.github.julardepick.scheduler.ui.components.AppListRow
import io.github.julardepick.scheduler.ui.components.AppTextButton
import io.github.julardepick.scheduler.ui.components.AppTextTone
import io.github.julardepick.scheduler.ui.components.AppTopBar
import io.github.julardepick.scheduler.ui.components.LocalAppMessage
import io.github.julardepick.scheduler.ui.components.Segment
import io.github.julardepick.scheduler.ui.components.SegmentedControl
import io.github.julardepick.scheduler.ui.theme.Control
import io.github.julardepick.scheduler.ui.theme.LocalAppTypography
import io.github.julardepick.scheduler.ui.theme.LocalSemanticColors
import io.github.julardepick.scheduler.ui.theme.Spacing

/* 提醒页: 上课提醒开关、提前量、通知与精确闹钟权限、电池优化引导 */
@Composable
fun RemindersScreen(
    repository: SchedulerRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val data by repository.data.collectAsState()
    val readOnly by repository.readOnly.collectAsState()
    val message = LocalAppMessage.current
    val context = LocalContext.current
    val colors = LocalSemanticColors.current
    val typography = LocalAppTypography.current
    val settings = data.settings

    /* 回到前台刷新权限与电池优化状态,系统设置里调整后立即反映 */
    var permissionTick by remember { mutableIntStateOf(0) }
    val notificationsGranted = remember(permissionTick) { areNotificationsAllowed(context) }
    val exactAllowed = remember(permissionTick) { isExactAlarmAllowed(context) }
    val batteryUnrestricted = remember(permissionTick) { isIgnoringBatteryOptimizations(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionTick++
        if (granted) message.show("通知权限已开启")
    }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    /* 开启提醒前先确认通知权限,未授权时当场发起请求 */
    val onEnable: (Boolean) -> Unit = { enabled ->
        if (readOnly) {
            message.show("当前为只读状态,无法修改提醒")
        } else if (enabled && !areNotificationsAllowed(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                message.show("通知权限未开启,提醒不会显示")
            }
        } else {
            repository.updateSettings { it.copy(reminderEnabled = enabled) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .widthIn(max = Control.contentMaxWidth),
    ) {
        AppTopBar(title = "提醒", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl),
        ) {
            SettingsGroup(label = "上课提醒") {
                SettingSwitchRow(
                    title = "上课提醒",
                    subtitle = "课前按提前量发送本机通知",
                    checked = settings.reminderEnabled,
                    enabled = !readOnly,
                    onCheckedChange = onEnable,
                )
                if (settings.reminderEnabled) {
                    AppDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(
                            text = "提前提醒",
                            style = typography.body,
                            color = colors.onSurface,
                        )
                        SegmentedControl(
                            options = UserSettings.REMINDER_LEAD_OPTIONS.map { minutes ->
                                Segment(value = minutes, label = minutes.toString() + " 分钟")
                            },
                            selected = settings.reminderLeadMinutes,
                            onSelect = { minutes ->
                                repository.updateSettings { it.copy(reminderLeadMinutes = minutes) }
                            },
                        )
                        Text(
                            text = "课程被调课或停课时,提醒按当日实际安排计算",
                            style = typography.caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (settings.reminderEnabled) {
                SettingsGroup(label = "权限与系统设置") {
                    AppListRow(
                        title = "通知权限",
                        subtitle = if (notificationsGranted) "已开启" else "未开启,提醒不会显示",
                        trailing = {
                            if (!notificationsGranted) {
                                AppTextButton(
                                    label = "去开启",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                                            )
                                        }.onFailure {
                                            message.show("无法打开通知设置")
                                        }
                                    },
                                    tone = AppTextTone.Accent,
                                )
                            } else {
                                Text(
                                    text = "已开启",
                                    style = typography.caption,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        },
                    )
                    AppDivider()
                    AppListRow(
                        title = "精确闹钟",
                        subtitle = if (exactAllowed) "已授权,可准时提醒" else "未授权,提醒时间可能延迟",
                        trailing = {
                            if (!exactAllowed) {
                                AppTextButton(
                                    label = "去开启",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(
                                                    Uri.parse("package:" + context.packageName),
                                                ),
                                            )
                                        }.onFailure {
                                            message.show("无法打开精确闹钟设置")
                                        }
                                    },
                                    tone = AppTextTone.Accent,
                                )
                            } else {
                                Text(
                                    text = "已授权",
                                    style = typography.caption,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        },
                    )
                    AppDivider()
                    AppListRow(
                        title = "电池优化",
                        subtitle = if (batteryUnrestricted) "已允许后台运行" else "系统省电可能推迟提醒",
                        trailing = {
                            if (!batteryUnrestricted) {
                                AppTextButton(
                                    label = "去设置",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                            )
                                        }.onFailure {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(
                                                        Uri.parse("package:" + context.packageName),
                                                    ),
                                                )
                                            }.onFailure {
                                                message.show("无法打开电池优化设置")
                                            }
                                        }
                                    },
                                    tone = AppTextTone.Accent,
                                )
                            } else {
                                Text(
                                    text = "不受限",
                                    style = typography.caption,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/* 通知权限与系统通知总开关同时开启才视为可用 */
private fun areNotificationsAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/* 精确闹钟能力,Android 12 起需要单独授权 */
private fun isExactAlarmAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val manager = context.getSystemService(AlarmManager::class.java) ?: return false
    return manager.canScheduleExactAlarms()
}

/* 电池优化白名单状态,Android 6 起可用 */
private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val manager = context.getSystemService(PowerManager::class.java) ?: return false
    return manager.isIgnoringBatteryOptimizations(context.packageName)
}
