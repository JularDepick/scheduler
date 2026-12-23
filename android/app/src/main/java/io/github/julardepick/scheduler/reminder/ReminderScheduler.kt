package io.github.julardepick.scheduler.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.domain.ReminderPlanner
import java.time.ZoneId

/* 课前提醒的闹钟调度: 只保留下一条,触发后再续排下一条 */
object ReminderScheduler {

    const val REQUEST_CODE: Int = 1001

    const val EXTRA_SESSION_ID: String = "sessionId"
    const val EXTRA_COURSE_NAME: String = "courseName"
    const val EXTRA_LOCATION: String = "location"
    const val EXTRA_START_MINUTE: String = "startMinute"
    const val EXTRA_END_MINUTE: String = "endMinute"
    const val EXTRA_START_SECTION: String = "startSection"
    const val EXTRA_END_SECTION: String = "endSection"
    const val EXTRA_START_AT: String = "startAt"
    const val EXTRA_LEAD_MINUTES: String = "leadMinutes"

    /* 重新计算并替换唯一的下一条提醒;无提醒或关闭时取消已有闹钟 */
    fun reschedule(context: Context, data: AppData, nowMillis: Long = System.currentTimeMillis()) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        if (!canNotify) {
            val pending = pendingIntent(context, null)
            manager.cancel(pending)
            return
        }
        val reminder = ReminderPlanner.next(data, nowMillis, ZoneId.systemDefault())
        val pending = pendingIntent(context, reminder)
        manager.cancel(pending)
        if (reminder == null) return
        val triggerAt = reminder.triggerAtMillis
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            return
        }
        runCatching {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }.onFailure {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    private fun pendingIntent(context: Context, reminder: io.github.julardepick.scheduler.domain.ClassReminder?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_REMIND)
        if (reminder != null) {
            intent.putExtra(EXTRA_SESSION_ID, reminder.sessionId)
            intent.putExtra(EXTRA_COURSE_NAME, reminder.courseName)
            intent.putExtra(EXTRA_LOCATION, reminder.location)
            intent.putExtra(EXTRA_START_MINUTE, reminder.startMinute)
            intent.putExtra(EXTRA_END_MINUTE, reminder.endMinute)
            intent.putExtra(EXTRA_START_SECTION, reminder.startSection)
            intent.putExtra(EXTRA_END_SECTION, reminder.endSection)
            intent.putExtra(EXTRA_START_AT, reminder.startAtMillis)
            intent.putExtra(EXTRA_LEAD_MINUTES, reminder.leadMinutes)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
