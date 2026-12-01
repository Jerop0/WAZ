package com.wadhakkir.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector
import com.wadhakkir.feature.purpose.data.PurposeLevel

/**
 * Bottom navigation, centred on the product pillars: Today, Purpose, Time, Focus.
 * Secondary tools (Worship, Zad, Library, Alarms) and Settings live under المزيد.
 * MY PURPOSE is a permanent tab; Focus is first-class; Settings is one tap from the
 * gear on every primary tab and from المزيد.
 */
enum class TopDestination(val route: String, val labelAr: String, val icon: ImageVector) {
    TODAY("today", "اليوم", Icons.Outlined.Home),
    PURPOSE("purpose", "غايتي", Icons.Outlined.Explore),
    MY_TIME("mytime", "وقتي", Icons.Outlined.CalendarMonth),
    FOCUS("focus", "التركيز", Icons.Outlined.CenterFocusStrong),
    MORE("more", "المزيد", Icons.Outlined.GridView),
}

object Routes {
    const val ONBOARDING = "onboarding?replay={replay}"
    fun onboarding(replay: Boolean) = "onboarding?replay=$replay"

    const val SETTINGS = "settings"
    const val REFLECTIONS = "reflections"
    const val ARCHIVED = "archived_goals"
    const val WORSHIP = "worship"
    const val AVAILABILITY = "availability"
    const val PROTECTED_DAY = "protected_day"
    const val PROTECTED_DAY_TEMPLATE = "protected_day_template"
    const val CARRY_FORWARD = "carry_forward?from={from}&to={to}"
    fun carryForward(from: Long, to: Long) = "carry_forward?from=$from&to=$to"
    const val REMINDER = "reminder"
    const val SENTENCE_LIBRARY = "sentence_library"
    const val PRAYER_TRACKER = "prayer_tracker"
    const val HIJRI_CALENDAR = "hijri_calendar"
    const val DAILY_QURAN = "daily_quran"
    const val MY_WIRD = "my_wird"
    const val DHIKR_TAP = "dhikr_tap"
    const val DHIKR_TAP_GAME = "dhikr_tap/game?dhikrId={dhikrId}&mode={mode}&target={target}"
    fun dhikrTapGame(dhikrId: Long, modeKey: String, target: Int? = null) =
        "dhikr_tap/game?dhikrId=$dhikrId&mode=$modeKey&target=${target ?: -1}"
    const val LEARNING_SESSION = "learning_session?goalId={goalId}"
    fun learningSession(goalId: Long? = null) = "learning_session?goalId=${goalId ?: -1L}"

    const val GOAL_DETAIL = "goal/{goalId}"
    fun goalDetail(id: Long) = "goal/$id"

    const val GOAL_EDIT = "goal_edit?goalId={goalId}&parentId={parentId}&level={level}&today={today}"
    fun goalEdit(
        goalId: Long = 0L,
        parentId: Long? = null,
        level: PurposeLevel? = null,
        today: Boolean = false,
    ): String = buildString {
        append("goal_edit?goalId=").append(goalId)
        append("&parentId=").append(parentId ?: -1L)
        if (level != null) append("&level=").append(level.name)
        append("&today=").append(today)
    }

    const val ARCHIVED_TASKS = "archived_tasks"

    const val TASK_EDIT = "task_edit?taskId={taskId}&day={day}&start={start}&purposeId={purposeId}&occ={occ}"
    /** Only values the user actually chose are passed; -1 means "not set". */
    fun taskEdit(taskId: Long = 0L, day: Long? = null, start: Int? = null, purposeId: Long? = null, occurrence: Long? = null): String =
        "task_edit?taskId=$taskId&day=${day ?: -1L}&start=${start ?: -1}&purposeId=${purposeId ?: -1L}&occ=${occurrence ?: -1L}"
}
