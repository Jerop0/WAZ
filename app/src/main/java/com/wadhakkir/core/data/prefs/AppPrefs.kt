package com.wadhakkir.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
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
    /** Whether reminders appear as a floating card (when the special access is granted) or as notifications. */
    val presentationMode: com.wadhakkir.core.notifications.PresentationMode =
        com.wadhakkir.core.notifications.PresentationMode.NOTIFICATION,
    /** How long a floating card stays on screen, in seconds. */
    val overlayDurationSec: Int = 10,
    /** The first-launch setup offered the floating-card step already (never forced again). */
    val overlayOffered: Boolean = false,
    /** The user dismissed the background-reminder hint; the settings screen still shows the real state. */
    val backgroundHintDismissed: Boolean = false,
)

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "wadhakkir_prefs")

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
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIF_WELCOME_SEEN = booleanPreferencesKey("notification_welcome_seen")
        val NOTIF_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
        val PRESENTATION = stringPreferencesKey("presentation_mode")
        val OVERLAY_DURATION = intPreferencesKey("overlay_duration_sec")
        val OVERLAY_OFFERED = booleanPreferencesKey("overlay_offered")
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
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notificationWelcomeSeen = p[Keys.NOTIF_WELCOME_SEEN] ?: false,
            notificationPermissionAsked = p[Keys.NOTIF_PERMISSION_ASKED] ?: false,
            presentationMode = com.wadhakkir.core.notifications.PresentationMode.entries
                .firstOrNull { it.name == p[Keys.PRESENTATION] }
                ?: com.wadhakkir.core.notifications.PresentationMode.NOTIFICATION,
            overlayDurationSec = (p[Keys.OVERLAY_DURATION] ?: 10).coerceIn(4, 60),
            overlayOffered = p[Keys.OVERLAY_OFFERED] ?: false,
            backgroundHintDismissed = p[Keys.BACKGROUND_HINT_DISMISSED] ?: false,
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
    suspend fun setNotificationsEnabled(enabled: Boolean) { store.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setNotificationWelcomeSeen(seen: Boolean) { store.edit { it[Keys.NOTIF_WELCOME_SEEN] = seen } }
    suspend fun setNotificationPermissionAsked(asked: Boolean) { store.edit { it[Keys.NOTIF_PERMISSION_ASKED] = asked } }
    suspend fun setPresentationMode(mode: com.wadhakkir.core.notifications.PresentationMode) {
        store.edit { it[Keys.PRESENTATION] = mode.name }
    }
    suspend fun setOverlayDurationSec(sec: Int) { store.edit { it[Keys.OVERLAY_DURATION] = sec.coerceIn(4, 60) } }
    suspend fun setOverlayOffered(offered: Boolean) { store.edit { it[Keys.OVERLAY_OFFERED] = offered } }
    suspend fun setBackgroundHintDismissed(v: Boolean) { store.edit { it[Keys.BACKGROUND_HINT_DISMISSED] = v } }
}
