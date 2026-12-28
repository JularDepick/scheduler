package io.github.julardepick.scheduler.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.julardepick.scheduler.MainActivity
import io.github.julardepick.scheduler.SchedulerApplication
import io.github.julardepick.scheduler.data.repository.SchedulerRepository
import io.github.julardepick.scheduler.ui.AppDeepLink

/* 组件与宿主共享的取数入口,直接读取应用级仓库 */
internal fun repositoryOf(context: Context): SchedulerRepository =
    (context.applicationContext as SchedulerApplication).container.repository

/* 组件点击深链: 统一携带目标标签与可选定位参数,已存在实例走 onNewIntent */
internal fun widgetLaunchIntent(
    context: Context,
    tab: String,
    sessionId: String? = null,
    week: Int? = null,
    epochDay: Long? = null,
): Intent = Intent(context, MainActivity::class.java)
    .addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )
    .putExtra(AppDeepLink.EXTRA_TAB, tab)
    .apply {
        if (sessionId != null) putExtra(AppDeepLink.EXTRA_SESSION_ID, sessionId)
        if (week != null) putExtra(AppDeepLink.EXTRA_WEEK, week)
        if (epochDay != null) putExtra(AppDeepLink.EXTRA_EPOCH_DAY, epochDay)
    }

/* 三种组件统一刷新,由容器在数据或外观变化时调用 */
internal fun refreshAllWidgets(context: Context) {
    TodayWidget.refresh(context)
    NextClassWidget.refresh(context)
    WeekOverviewWidget.refresh(context)
}

/* 只对已放置的组件发送重算广播,未放置时不唤醒进程 */
internal fun refreshAppWidgets(context: Context, receiver: Class<*>) {
    val manager = AppWidgetManager.getInstance(context)
    val component = ComponentName(context, receiver)
    val ids = manager.getAppWidgetIds(component)
    if (ids.isEmpty()) return
    val intent = Intent(context, receiver)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    context.sendBroadcast(intent)
}

/* 不改变数据来源,只触发组件重算的系统广播 */
internal val REFRESH_ACTIONS: Set<String> = setOf(
    Intent.ACTION_DATE_CHANGED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
)
