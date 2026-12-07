package com.wadhakkir.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.ui.graphics.vector.ImageVector
import com.wadhakkir.feature.purpose.data.PurposeLevel

/**
 * V1 bottom navigation — five destinations: اليوم, عبادتي, المنشورات, حسن الخلق, النية.
 * عبادتي is a hub holding الصلاة and الأذكار (each opening its own existing screen).
 * Remaining secondary tools (القرآن, الأحاديث, التركيز) and الإعدادات live under المزيد,
 * reached from the top-bar action on each tab. See docs/HANDOFF_V1_RESTRUCTURE.md §3.
 */
enum class TopDestination(val route: String, val labelAr: String, val icon: ImageVector) {
    TODAY("today", "اليوم", Icons.Outlined.Home),
    WORSHIP("worship_hub", "عبادتي", Icons.Outlined.Mosque),
    POSTS("posts", "المنشورات", Icons.AutoMirrored.Outlined.MenuBook),
    CHARACTER("character", "حسن الخلق", Icons.Outlined.Favorite),
    INTENTION("intention", "النية", Icons.Outlined.Spa),
}

object Routes {
    const val ONBOARDING = "onboarding?replay={replay}"
    fun onboarding(replay: Boolean) = "onboarding?replay=$replay"

    const val SETTINGS = "settings"
    const val MORE = "more"
    const val PURPOSE = "purpose"
    const val MY_TIME = "mytime"
    const val FOCUS = "focus"

    const val CONTENT_DETAIL = "content/{id}"
    fun contentDetail(id: Long) = "content/$id"

    const val HADITH_LIST = "hadith_list"
    const val HADITH_DETAIL = "hadith/{id}"
    fun hadithDetail(id: Long) = "hadith/$id"

    const val ADHKAR = "adhkar"
    const val ADHKAR_SECTION = "adhkar/{id}"
    fun adhkarSection(id: String) = "adhkar/$id"

    /** The Quran: the official Madinah Mushaf. Optional page, or sura (+ayah) placed on its verified page. */
    const val MUSHAF = "mushaf?page={page}&surah={surah}&ayah={ayah}"
    fun mushaf(page: Int? = null) = if (page == null) "mushaf" else "mushaf?page=$page"
    fun mushafAt(surah: Int, ayah: Int) = "mushaf?surah=$surah&ayah=$ayah"
    /** Legacy deep link of the retired text reader (already-scheduled notifications); opens the Mushaf. */
    const val QURAN_READER = "quran_reader/{surah}?ayah={ayah}"

    const val REFLECTIONS = "reflections"
    const val ARCHIVED = "archived_goals"
    const val WORSHIP = "worship"
    const val AVAILABILITY = "availability"
    const val PROTECTED_DAY = "protected_day"
    const val PROTECTED_DAY_TEMPLATE = "protected_day_template"
    const val CARRY_FORWARD = "carry_forward?from={from}&to={to}"
    fun carryForward(from: Long, to: Long) = "carry_forward?from=$from&to=$to"
    const val NOTIFICATIONS = "notifications"
    const val REMINDER = "reminder"
    const val SENTENCE_LIBRARY = "sentence_library"
    const val CONTENT_NOTIF_SETTINGS = "content_notif_settings"
    const val PRAYER_TRACKER = "prayer_tracker"
    const val PRAYER_LEARNING = "prayer_learning"
    const val PRAYER_LEARNING_CATEGORY = "prayer_learning/{id}"
    fun prayerLearningCategory(id: String) = "prayer_learning/$id"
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
