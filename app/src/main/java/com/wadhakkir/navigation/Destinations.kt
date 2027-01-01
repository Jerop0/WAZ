package com.wadhakkir.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.feature.purpose.data.PurposeLevel

/** The five pages of the bottom bar. Everything else opens from them or from «المزيد». */
enum class TopDestination(val route: String, val labelAr: String, val icon: ImageVector) {
    TODAY("today", "اليوم", WaIcons.Home),
    QURAN("quran", "القرآن", WaIcons.Quran),
    WORSHIP("worship_hub", "عبادتي", WaIcons.Mosque),
    POSTS("posts", "المنشورات", WaIcons.Posts),
    RAMADAN("ramadan", "رمضان", WaIcons.Moon),
}

object Routes {
    const val ONBOARDING = "onboarding?only={only}"
    fun onboarding(onlyAlerts: Boolean) = "onboarding?only=$onlyAlerts"

    const val SETTINGS = "settings"
    const val MORE = "more"
    const val PURPOSE = "purpose"
    const val MY_TIME = "mytime"

    const val CONTENT_DETAIL = "content/{id}"
    fun contentDetail(id: Long) = "content/$id"

    const val HADITH_LIST = "hadith_list"
    const val HADITH_DETAIL = "hadith/{id}"
    fun hadithDetail(id: Long) = "hadith/$id"
    const val HADITH_SEARCH = "hadith_search?check={words}"
    /** With [check] it opens «هل يصح؟», filled in and not yet sent. */
    fun hadithSearch(check: String? = null) = if (check == null) "hadith_search" else "hadith_search?check=" + android.net.Uri.encode(check)
    const val HADITH_TYPES = "hadith_types"

    const val ADHKAR = "adhkar"
    const val ADHKAR_SECTION = "adhkar/{id}"
    fun adhkarSection(id: String) = "adhkar/$id"

    /** The Quran (text reader): the tab, the reader, the bookmarks and the search. */
    const val QURAN_SURAHS = "quran_surahs"
    const val QURAN_SEARCH = "quran_search"
    const val QURAN_VOICES = "quran_voices/{page}"
    fun quranVoices(page: Int) = "quran_voices/$page"
    const val QURAN_PAUSE = "quran_pause"
    const val QURAN_REFERENCES = "quran_references"
    const val QURAN_MARKS = "quran_marks"
    const val QURAN_KHATMA = "quran_khatma"
    const val QURAN_MEMORISE = "quran_memorise"
    /** The Mushaf with the words of the page hidden. */
    const val QURAN_HIDDEN = "quran_hidden/{page}"
    fun quranHidden(page: Int) = "quran_hidden/$page"
    const val QURAN_BOOKMARKS = "quran_bookmarks"
    const val QURAN_READER = "quran_reader/{surah}?ayah={ayah}&khatma={khatma}"
    /** With [khatma] the pages that are read move the khatma. */
    fun quranReader(surah: Int, ayah: Int? = null, khatma: Boolean = false) = "quran_reader/$surah?ayah=${ayah ?: -1}" + if (khatma) "&khatma=true" else ""
    /** Links saved by the retired page reader ("mushaf?page=N"): open the text at that page's first ayah. */
    const val MUSHAF = "mushaf?page={page}&surah={surah}&ayah={ayah}"

    const val REFLECTIONS = "reflections"
    const val ARCHIVED = "archived_goals"
    const val WORSHIP = "worship"
    const val WORSHIP_GROUP = "worship/group/{index}"
    const val AVAILABILITY = "availability"
    const val NOTIFICATIONS = "notifications?late={late}"
    /** With [late] the page opens at the steps for an alert that came late. */
    fun notifications(late: Boolean = false) = if (late) "notifications?late=true" else "notifications"
    const val PRAYER_TRACKER = "prayer_tracker"
    const val FASTING = "fasting"
    const val FASTING_LESSONS = "fasting/{part}"
    fun fastingLessons(part: String) = "fasting/$part"
    const val RAMADAN_POSTS = "ramadan_posts"
    const val ACCOUNTABILITY = "accountability"
    /** «كيف أستخدم التطبيق؟» */
    const val GUIDE = "guide"
    /** «على شاشة هاتفك»: the widgets and the line of the lock screen. */
    const val WIDGETS = "widgets"
    /** «التحديث»: only in the copy that updates itself from our server. */
    const val UPDATES = "updates"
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
