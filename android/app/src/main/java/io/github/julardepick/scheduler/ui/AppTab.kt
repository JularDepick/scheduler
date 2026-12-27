package io.github.julardepick.scheduler.ui

import androidx.annotation.DrawableRes
import io.github.julardepick.scheduler.R

/*
 * 底部与侧边导航的四个主目标。顺序固定为今日、课表、日程与设置;
 * 课程管理与多课表管理作为全屏二级页,不再占用主标签。
 */
enum class AppTab(val label: String, @param:DrawableRes val iconRes: Int) {
    TODAY("今日", R.drawable.ic_tab_today),
    TIMETABLE("课表", R.drawable.ic_tab_timetable),
    AGENDA("日程", R.drawable.ic_tab_agenda),
    SETTINGS("设置", R.drawable.ic_tab_settings),
}
