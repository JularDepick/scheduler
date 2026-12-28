package io.github.julardepick.scheduler.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.julardepick.scheduler.MainActivity
import io.github.julardepick.scheduler.R
import io.github.julardepick.scheduler.SchedulerApplication
import io.github.julardepick.scheduler.domain.TimeFormat
import io.github.julardepick.scheduler.ui.AppDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* 提醒接收器: 到达提醒时刻发通知并续排下一条;系统时间与开机变化时重排 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REMIND) {
            runCatching { postNotification(context, intent) }
        }
        try {
            rescheduleAsync(context)
        } finally {
            /* 通知或权限异常不得中断唯一闹钟链的续排 */
        }
    }

    /* 用闹钟携带的快照发通知,不依赖此时是否已加载数据 */
    private fun postNotification(context: Context, intent: Intent) {
        val courseName = intent.getStringExtra(ReminderScheduler.EXTRA_COURSE_NAME) ?: return
        ensureChannel(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        /* Android 13 起需先确认通知权限, 权限被撤回时安静跳过而不是发送失败 */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val startMinute = intent.getIntExtra(ReminderScheduler.EXTRA_START_MINUTE, 0)
        val endMinute = intent.getIntExtra(ReminderScheduler.EXTRA_END_MINUTE, 0)
        val startSection = intent.getIntExtra(ReminderScheduler.EXTRA_START_SECTION, 0)
        val endSection = intent.getIntExtra(ReminderScheduler.EXTRA_END_SECTION, 0)
        val location = intent.getStringExtra(ReminderScheduler.EXTRA_LOCATION).orEmpty()
        val leadMinutes = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD_MINUTES, 0)
        val startAt = intent.getLongExtra(ReminderScheduler.EXTRA_START_AT, 0L)
        val sessionId = intent.getStringExtra(ReminderScheduler.EXTRA_SESSION_ID).orEmpty()
        val sections = if (startSection == endSection) {
            "第 " + startSection + " 节"
        } else {
            "第 " + startSection + "-" + endSection + " 节"
        }
        val detail = buildString {
            append(TimeFormat.clockRange(startMinute, endMinute))
            append(" · ")
            append(sections)
            if (location.isNotBlank()) {
                append(" · ")
                append(location)
            }
        }
        val title = if (leadMinutes > 0) "即将上课 · " + courseName else "现在上课 · " + courseName
        val epochDay = if (startAt > 0L) {
            Instant.ofEpochMilli(startAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        } else {
            LocalDate.now().toEpochDay()
        }
        val tapIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(AppDeepLink.EXTRA_TAB, AppDeepLink.TAB_TODAY)
            .putExtra(AppDeepLink.EXTRA_SESSION_ID, sessionId)
            .putExtra(AppDeepLink.EXTRA_EPOCH_DAY, epochDay)
        val id = (sessionId + ":" + startAt).hashCode()
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_class)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /* 异步等待数据加载后重排下一条;系统广播可能在冷启动进程中到达 */
    private fun rescheduleAsync(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val application = context.applicationContext as? SchedulerApplication ?: return@launch
                val data = application.container.repository.awaitLoaded() ?: return@launch
                ReminderScheduler.reschedule(application, data)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {

        const val ACTION_REMIND: String = "io.github.julardepick.scheduler.action.REMIND"

        private const val CHANNEL_ID: String = "class_reminders"

        /* 创建通知渠道;重复调用无副作用 */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "上课提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "课前课程提醒"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
