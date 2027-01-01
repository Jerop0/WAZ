package com.wadhakkir.core.data.prefs

import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.notice.domain.NoticeForm
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Small app-level settings. Personal content never lives here — it is in Room. */
data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** First column of the weekly schedule. Default Saturday. */
    val firstDayOfWeek: DayOfWeek = DayOfWeek.SATURDAY,
    /** Show times as 24-hour (true) or 12-hour with ص/م (false). */
    val use24hTime: Boolean = false,
    /**
     * Hijri date adjustment in days (−1 / 0 / +1) for local moon-sighting differences.
     * Affects only the displayed Hijri date and calendar — never the Gregorian system
     * date or prayer-time calculations. Default 0 (pure Umm al-Qura).
     */
    val hijriAdjustment: Int = 0,
    /** Last Quran reading position (0 = none). Powers "تابع القراءة". */
    val lastQuranSurah: Int = 0,
    val lastQuranAyah: Int = 0,
    /** The size of the letters in the Quran reader, in sp. */
    val quranTextSize: Int = QURAN_TEXT_DEFAULT,
    /**
     * Master switch for every locally scheduled notification (الإشعارات العامة): general
     * reminders, prayer reminders and adhkar reminders. Default on. When off, all families are
     * silenced but each keeps its own saved on/off state.
     */
    val notificationsEnabled: Boolean = true,
    /** Whether the first-launch "enable notifications" welcome has been shown/acted on. */
    val notificationWelcomeSeen: Boolean = false,
    /** Persisted before launching the system prompt so it can never become an onboarding loop. */
    val notificationPermissionAsked: Boolean = false,
    /** The user dismissed the background-reminder hint; the settings screen still shows the real state. */
    val backgroundHintDismissed: Boolean = false,
    /** «القصير» or «الطويل». Whoever never chose has «القصير», since 1.2.1 also after an update. */
    val noticeForm: NoticeForm = NoticeForm.SHORT,
    /** «إشعار الشروق» and «إشعار الليل». Null: never switched, so they follow the mode (PrayerLocation.dailyByMode). */
    val morningPost: Boolean? = null,
    val eveningPost: Boolean? = null,
    /** At sunrise, or at 7; before sleep at 9, or at the start of the last third of the night. */
    val morningAtSunrise: Boolean = true,
    val eveningAtQiyam: Boolean = true,
    /** Quiet sounds only, and none at the start. */
    val morningSound: AlertSound = AlertSound.NONE,
    val eveningSound: AlertSound = AlertSound.NONE,
    /** Set once by the update to 1.1.0: the app opens with the two steps about the alerts and their sound. */
    val alertStepsPending: Boolean = false,
)

/** The sizes that «الخط» offers in the Quran. */
val QURAN_TEXT_SIZES = 22..44
const val QURAN_TEXT_DEFAULT = 28

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "wadhakkir_prefs", corruptionHandler = startAgain("wadhakkir_prefs"))

class AppPrefs(context: Context) {
    private val store = context.applicationContext.appDataStore

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FIRST_DAY = stringPreferencesKey("first_day_of_week")
        val USE_24H = booleanPreferencesKey("use_24h_time")
        val HIJRI_ADJUSTMENT = intPreferencesKey("hijri_adjustment")
        val LAST_QURAN_SURAH = intPreferencesKey("last_quran_surah")
        val LAST_QURAN_AYAH = intPreferencesKey("last_quran_ayah")
        val QURAN_TEXT_SIZE = intPreferencesKey("quran_text_size")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIF_WELCOME_SEEN = booleanPreferencesKey("notification_welcome_seen")
        val NOTIF_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
        val NOTICE_FORM = stringPreferencesKey("notice_form")
        val MORNING_POST = booleanPreferencesKey("morning_post")
        val EVENING_POST = booleanPreferencesKey("evening_post")
        val MORNING_SOUND = stringPreferencesKey("morning_sound")
        val EVENING_SOUND = stringPreferencesKey("evening_sound")
        val MORNING_SUN = booleanPreferencesKey("morning_at_sunrise")
        val EVENING_QIYAM = booleanPreferencesKey("evening_at_qiyam")
        val ALERT_STEPS = booleanPreferencesKey("alert_steps_pending")
        val CALM_DEFAULTS = booleanPreferencesKey("calm_defaults_110")
        val BACKGROUND_HINT_DISMISSED = booleanPreferencesKey("background_hint_dismissed")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM,
            firstDayOfWeek = DayOfWeek.entries.firstOrNull { it.name == p[Keys.FIRST_DAY] } ?: DayOfWeek.SATURDAY,
            use24hTime = p[Keys.USE_24H] ?: false,
            hijriAdjustment = (p[Keys.HIJRI_ADJUSTMENT] ?: 0).coerceIn(-1, 1),
            lastQuranSurah = p[Keys.LAST_QURAN_SURAH] ?: 0,
            lastQuranAyah = p[Keys.LAST_QURAN_AYAH] ?: 0,
            quranTextSize = (p[Keys.QURAN_TEXT_SIZE] ?: QURAN_TEXT_DEFAULT).coerceIn(QURAN_TEXT_SIZES),
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notificationWelcomeSeen = p[Keys.NOTIF_WELCOME_SEEN] ?: false,
            notificationPermissionAsked = p[Keys.NOTIF_PERMISSION_ASKED] ?: false,
            backgroundHintDismissed = p[Keys.BACKGROUND_HINT_DISMISSED] ?: false,
            noticeForm = NoticeForm.entries.firstOrNull { it.name == p[Keys.NOTICE_FORM] } ?: NoticeForm.SHORT,
            morningPost = p[Keys.MORNING_POST],
            eveningPost = p[Keys.EVENING_POST],
            morningAtSunrise = p[Keys.MORNING_SUN] ?: true,
            eveningAtQiyam = p[Keys.EVENING_QIYAM] ?: true,
            morningSound = AlertSound.QUIET.firstOrNull { it.name == p[Keys.MORNING_SOUND] } ?: AlertSound.NONE,
            eveningSound = AlertSound.QUIET.firstOrNull { it.name == p[Keys.EVENING_SOUND] } ?: AlertSound.NONE,
            alertStepsPending = p[Keys.ALERT_STEPS] ?: false,
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) { store.edit { it[Keys.ONBOARDING_DONE] = done } }
    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[Keys.THEME_MODE] = mode.name } }
    suspend fun setFirstDayOfWeek(day: DayOfWeek) { store.edit { it[Keys.FIRST_DAY] = day.name } }
    suspend fun setUse24hTime(use24h: Boolean) { store.edit { it[Keys.USE_24H] = use24h } }
    suspend fun setHijriAdjustment(days: Int) { store.edit { it[Keys.HIJRI_ADJUSTMENT] = days.coerceIn(-1, 1) } }
    suspend fun setLastQuranPosition(surah: Int, ayah: Int) {
        store.edit { it[Keys.LAST_QURAN_SURAH] = surah; it[Keys.LAST_QURAN_AYAH] = ayah }
    }
    suspend fun setQuranTextSize(size: Int) { store.edit { it[Keys.QURAN_TEXT_SIZE] = size.coerceIn(QURAN_TEXT_SIZES) } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { store.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setNotificationWelcomeSeen(seen: Boolean) { store.edit { it[Keys.NOTIF_WELCOME_SEEN] = seen } }
    suspend fun setNotificationPermissionAsked(asked: Boolean) { store.edit { it[Keys.NOTIF_PERMISSION_ASKED] = asked } }
    suspend fun setNoticeForm(form: NoticeForm) { store.edit { it[Keys.NOTICE_FORM] = form.name } }
    suspend fun setMorningPost(on: Boolean) { store.edit { it[Keys.MORNING_POST] = on } }
    suspend fun setEveningPost(on: Boolean) { store.edit { it[Keys.EVENING_POST] = on } }
    suspend fun setMorningSound(sound: AlertSound) { store.edit { it[Keys.MORNING_SOUND] = sound.name } }
    suspend fun setEveningSound(sound: AlertSound) { store.edit { it[Keys.EVENING_SOUND] = sound.name } }
    suspend fun setMorningAtSunrise(on: Boolean) { store.edit { it[Keys.MORNING_SUN] = on } }
    suspend fun setEveningAtQiyam(on: Boolean) { store.edit { it[Keys.EVENING_QIYAM] = on } }
    suspend fun setAlertStepsPending(pending: Boolean) { store.edit { it[Keys.ALERT_STEPS] = pending } }
    suspend fun calmDefaultsApplied(): Boolean = store.data.first()[Keys.CALM_DEFAULTS] ?: false
    suspend fun setCalmDefaultsApplied() { store.edit { it[Keys.CALM_DEFAULTS] = true } }
    /** Back to a new install. Used by the device tests. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clear() { store.edit { it.clear() } }
    suspend fun setBackgroundHintDismissed(v: Boolean) { store.edit { it[Keys.BACKGROUND_HINT_DISMISSED] = v } }
}
