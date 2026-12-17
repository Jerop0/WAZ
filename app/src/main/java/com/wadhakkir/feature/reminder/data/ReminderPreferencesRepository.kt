package com.wadhakkir.feature.reminder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.reminder.domain.CategoryFilter
import com.wadhakkir.feature.reminder.domain.DailyCapMigration
import com.wadhakkir.feature.reminder.domain.NotificationContentSelector
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.RotationMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Bounded history that keeps the general content reminder from repeating the same item and helps
 * it diversify type/topic. Separate from the sentence [com.wadhakkir.feature.reminder.domain.RotationState]
 * so the 100-sentence rotation and its preferences are never disturbed.
 */
data class ContentReminderHistory(
    val recentRefs: List<String> = emptyList(),
    val lastType: String? = null,
    val lastTopicId: String? = null,
)

/**
 * User-facing controls for blending content into general reminders. All default to a sensible
 * on-state; they never touch the 100-sentence rotation, prayer or adhkar schedules.
 */
data class ContentNotificationSettings(
    val includeContent: Boolean = true,
    val postsEnabled: Boolean = true,
    val intentionEnabled: Boolean = true,
    val characterEnabled: Boolean = true,
    /** Show a content item on roughly 1 in [everyN] reminders; the rest stay sentences. */
    val everyN: Int = 3,
) {
    /** Content source types (matching NotificationCandidate.type) the user currently allows. */
    fun enabledTypes(): Set<String> = buildSet {
        if (postsEnabled) add("POST")
        if (intentionEnabled) add("INTENTION")
        if (characterEnabled) add("CHARACTER")
    }
}

/**
 * DataStore-backed repository for reminder settings and rotation state.
 *
 * It deliberately uses its own DataStore file (`reminder_prefs`) so the
 * app-level settings in [com.wadhakkir.core.data.prefs.AppPrefs] are not mixed
 * with high-churn reminder state.
 */
private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "reminder_prefs")

class ReminderPreferencesRepository(context: Context) {

    private val store = context.applicationContext.reminderDataStore

    private object Keys {
        val ENABLED = booleanPreferencesKey("reminder_enabled")
        val MODE = stringPreferencesKey("reminder_mode")
        val FIXED_TIMES = stringPreferencesKey("reminder_fixed_times")
        val WEEKDAYS = stringPreferencesKey("reminder_weekdays")
        val CATEGORY_FILTER = stringPreferencesKey("reminder_category_filter")
        val ROTATION_MODE = stringPreferencesKey("reminder_rotation_mode")
        val INTERVAL_MINUTES = intPreferencesKey("reminder_interval_minutes")
        val RHYTHM_SAVED = booleanPreferencesKey("daily_rhythm_saved")
        val QUIET_START = intPreferencesKey("reminder_quiet_start")
        val QUIET_END = intPreferencesKey("reminder_quiet_end")
        val ACTIVE_START = intPreferencesKey("reminder_active_start")
        val ACTIVE_END = intPreferencesKey("reminder_active_end")
        /** Legacy key: read only through [DailyCapMigration]; never written again. */
        val DAILY_MAX = intPreferencesKey("reminder_daily_max")
        /** Resolved daily cap, 0 = unlimited. */
        val DAILY_CAP = intPreferencesKey("reminder_daily_cap_v2")
        val PAUSED_UNTIL = longPreferencesKey("reminder_paused_until")
        val LAST_REMINDER = longPreferencesKey("reminder_last_reminder")
        val TODAY_SHOWN_COUNT = intPreferencesKey("reminder_today_shown_count")
        val TODAY_COUNT_DAY = longPreferencesKey("reminder_today_count_day")
        val ROTATION_INDEX = intPreferencesKey("reminder_rotation_index")
        val ROTATION_ORDER = stringPreferencesKey("reminder_rotation_order")
        val ROTATION_LAST_REF = stringPreferencesKey("reminder_rotation_last_ref")
        // General content reminders (Posts/Intention/Good Character) — separate from sentences.
        val INCLUDE_CONTENT = booleanPreferencesKey("reminder_include_content")
        val CONTENT_RECENT_REFS = stringPreferencesKey("reminder_content_recent_refs")
        val CONTENT_LAST_TYPE = stringPreferencesKey("reminder_content_last_type")
        val CONTENT_LAST_TOPIC = stringPreferencesKey("reminder_content_last_topic")
        val TICK_INDEX = intPreferencesKey("reminder_tick_index")
        val CONTENT_POSTS = booleanPreferencesKey("reminder_content_posts")
        val CONTENT_INTENTION = booleanPreferencesKey("reminder_content_intention")
        val CONTENT_CHARACTER = booleanPreferencesKey("reminder_content_character")
        val CONTENT_EVERY_N = intPreferencesKey("reminder_content_every_n")
    }

    val settings: Flow<ReminderSettings> = store.data.map { p ->
        val fixedTimes = parseFixedTimes(p[Keys.FIXED_TIMES], p[Keys.RHYTHM_SAVED] == true)
        ReminderSettings(
            enabled = p[Keys.ENABLED] ?: false,
            mode = parseEnum(p[Keys.MODE], ReminderMode.FIXED_TIMES),
            fixedTimes = fixedTimes,
            weekdays = parseWeekdays(p[Keys.WEEKDAYS]),
            categoryFilter = parseEnum(p[Keys.CATEGORY_FILTER], CategoryFilter.BOTH),
            rotationMode = parseEnum(p[Keys.ROTATION_MODE], RotationMode.SEQUENTIAL),
            intervalMinutes = ReminderSchedule.interval(p[Keys.INTERVAL_MINUTES]),
            quietHoursStart = p[Keys.QUIET_START],
            quietHoursEnd = p[Keys.QUIET_END],
            activeHoursStart = p[Keys.ACTIVE_START],
            activeHoursEnd = p[Keys.ACTIVE_END],
            dailyMax = DailyCapMigration.resolve(p[Keys.DAILY_CAP], p[Keys.DAILY_MAX]),
            pausedUntilEpochMs = p[Keys.PAUSED_UNTIL],
            lastReminderEpochMs = p[Keys.LAST_REMINDER],
            todayShownCount = p[Keys.TODAY_SHOWN_COUNT] ?: 0,
            todayCountEpochDay = p[Keys.TODAY_COUNT_DAY],
        )
    }

    val rotationState: Flow<com.wadhakkir.feature.reminder.domain.RotationState> = store.data.map { p ->
        com.wadhakkir.feature.reminder.domain.RotationState(
            mode = parseEnum(p[Keys.ROTATION_MODE], RotationMode.SEQUENTIAL),
            index = p[Keys.ROTATION_INDEX] ?: 0,
            order = p[Keys.ROTATION_ORDER]?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
            lastRef = p[Keys.ROTATION_LAST_REF],
        )
    }

    suspend fun updateSettings(transform: (ReminderSettings) -> ReminderSettings) {
        store.edit { prefs ->
            val current = ReminderSettings(
                enabled = prefs[Keys.ENABLED] ?: false,
                mode = parseEnum(prefs[Keys.MODE], ReminderMode.FIXED_TIMES),
                fixedTimes = parseFixedTimes(prefs[Keys.FIXED_TIMES], prefs[Keys.RHYTHM_SAVED] == true),
                weekdays = parseWeekdays(prefs[Keys.WEEKDAYS]),
                categoryFilter = parseEnum(prefs[Keys.CATEGORY_FILTER], CategoryFilter.BOTH),
                rotationMode = parseEnum(prefs[Keys.ROTATION_MODE], RotationMode.SEQUENTIAL),
                intervalMinutes = ReminderSchedule.interval(prefs[Keys.INTERVAL_MINUTES]),
                quietHoursStart = prefs[Keys.QUIET_START],
                quietHoursEnd = prefs[Keys.QUIET_END],
                activeHoursStart = prefs[Keys.ACTIVE_START],
                activeHoursEnd = prefs[Keys.ACTIVE_END],
                dailyMax = DailyCapMigration.resolve(prefs[Keys.DAILY_CAP], prefs[Keys.DAILY_MAX]),
                pausedUntilEpochMs = prefs[Keys.PAUSED_UNTIL],
                lastReminderEpochMs = prefs[Keys.LAST_REMINDER],
                todayShownCount = prefs[Keys.TODAY_SHOWN_COUNT] ?: 0,
                todayCountEpochDay = prefs[Keys.TODAY_COUNT_DAY],
            )
            val next = transform(current)
            prefs[Keys.ENABLED] = next.enabled
            prefs[Keys.MODE] = next.mode.name
            prefs[Keys.RHYTHM_SAVED] = true
            prefs[Keys.FIXED_TIMES] = next.fixedTimes.joinToString(",") { it.toString() }
            prefs[Keys.WEEKDAYS] = next.weekdays.joinToString(",") { it.name }
            prefs[Keys.CATEGORY_FILTER] = next.categoryFilter.name
            prefs[Keys.ROTATION_MODE] = next.rotationMode.name
            prefs[Keys.INTERVAL_MINUTES] = ReminderSchedule.interval(next.intervalMinutes)
            next.quietHoursStart?.let { prefs[Keys.QUIET_START] = it } ?: prefs.remove(Keys.QUIET_START)
            next.quietHoursEnd?.let { prefs[Keys.QUIET_END] = it } ?: prefs.remove(Keys.QUIET_END)
            next.activeHoursStart?.let { prefs[Keys.ACTIVE_START] = it } ?: prefs.remove(Keys.ACTIVE_START)
            next.activeHoursEnd?.let { prefs[Keys.ACTIVE_END] = it } ?: prefs.remove(Keys.ACTIVE_END)
            prefs[Keys.DAILY_CAP] = next.dailyMax.coerceAtLeast(0)
            next.pausedUntilEpochMs?.let { prefs[Keys.PAUSED_UNTIL] = it } ?: prefs.remove(Keys.PAUSED_UNTIL)
            next.lastReminderEpochMs?.let { prefs[Keys.LAST_REMINDER] = it } ?: prefs.remove(Keys.LAST_REMINDER)
            prefs[Keys.TODAY_SHOWN_COUNT] = next.todayShownCount
            next.todayCountEpochDay?.let { prefs[Keys.TODAY_COUNT_DAY] = it } ?: prefs.remove(Keys.TODAY_COUNT_DAY)
        }
    }

    suspend fun saveRotationState(state: com.wadhakkir.feature.reminder.domain.RotationState) {
        store.edit { prefs ->
            prefs[Keys.ROTATION_INDEX] = state.index
            prefs[Keys.ROTATION_ORDER] = state.order.joinToString(",")
            state.lastRef?.let { prefs[Keys.ROTATION_LAST_REF] = it } ?: prefs.remove(Keys.ROTATION_LAST_REF)
        }
    }

    /** Whether the general reminder may also surface opted-in content items. Default true; the
     *  sentence catalog always remains available regardless. */
    suspend fun includeContentInReminders(): Boolean =
        store.data.first()[Keys.INCLUDE_CONTENT] ?: true

    suspend fun setIncludeContentInReminders(enabled: Boolean) {
        store.edit { it[Keys.INCLUDE_CONTENT] = enabled }
    }

    /** Observable content-notification controls for the settings UI. */
    val contentNotificationSettings: Flow<ContentNotificationSettings> = store.data.map { p ->
        ContentNotificationSettings(
            includeContent = p[Keys.INCLUDE_CONTENT] ?: true,
            postsEnabled = p[Keys.CONTENT_POSTS] ?: true,
            intentionEnabled = p[Keys.CONTENT_INTENTION] ?: true,
            characterEnabled = p[Keys.CONTENT_CHARACTER] ?: true,
            everyN = (p[Keys.CONTENT_EVERY_N] ?: 3).coerceAtLeast(1),
        )
    }

    /** One-shot read for the alarm receiver. */
    suspend fun contentNotificationSettingsOnce(): ContentNotificationSettings =
        contentNotificationSettings.first()

    suspend fun setContentSectionEnabled(section: ContentSection, enabled: Boolean) {
        store.edit { p ->
            when (section) {
                ContentSection.POSTS -> p[Keys.CONTENT_POSTS] = enabled
                ContentSection.INTENTION -> p[Keys.CONTENT_INTENTION] = enabled
                ContentSection.CHARACTER -> p[Keys.CONTENT_CHARACTER] = enabled
                else -> {}
            }
        }
    }

    suspend fun setContentEveryN(n: Int) {
        store.edit { it[Keys.CONTENT_EVERY_N] = n.coerceIn(1, 20) }
    }

    /** Monotonic tick used only to interleave content among sentences; advanced once per shown
     *  reminder. Returns the new value. */
    suspend fun nextTickIndex(): Int {
        var result = 0
        store.edit { p ->
            val next = (p[Keys.TICK_INDEX] ?: 0) + 1
            p[Keys.TICK_INDEX] = next
            result = next
        }
        return result
    }

    suspend fun contentReminderHistory(): ContentReminderHistory {
        val p = store.data.first()
        return ContentReminderHistory(
            recentRefs = p[Keys.CONTENT_RECENT_REFS]?.split("|")?.filter { it.isNotBlank() } ?: emptyList(),
            lastType = p[Keys.CONTENT_LAST_TYPE],
            lastTopicId = p[Keys.CONTENT_LAST_TOPIC],
        )
    }

    suspend fun recordContentShown(ref: String, type: String, topicId: String?) {
        store.edit { p ->
            val current = p[Keys.CONTENT_RECENT_REFS]?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
            p[Keys.CONTENT_RECENT_REFS] = NotificationContentSelector.recordShown(current, ref).joinToString("|")
            p[Keys.CONTENT_LAST_TYPE] = type
            topicId?.let { p[Keys.CONTENT_LAST_TOPIC] = it } ?: p.remove(Keys.CONTENT_LAST_TOPIC)
        }
    }

    suspend fun resetDailyCountIfDayChanged(epochDay: Long) {
        store.edit { prefs ->
            if (prefs[Keys.TODAY_COUNT_DAY] != epochDay) {
                prefs[Keys.TODAY_SHOWN_COUNT] = 0
                prefs[Keys.TODAY_COUNT_DAY] = epochDay
            }
        }
    }

    private fun parseFixedTimes(value: String?, saved: Boolean): List<LocalTime> {
        if (value.isNullOrBlank()) return ReminderSettings().fixedTimes
        return value.split(",").mapNotNull {
            runCatching { LocalTime.parse(it) }.getOrNull()
        }.let { times ->
            if (!saved && times == listOf(LocalTime.of(9, 0), LocalTime.of(21, 0))) ReminderSettings().fixedTimes else times
        }
    }

    private fun parseWeekdays(value: String?): Set<DayOfWeek> {
        if (value.isNullOrBlank()) return DayOfWeek.entries.toSet()
        return value.split(",").mapNotNull {
            runCatching { DayOfWeek.valueOf(it) }.getOrNull()
        }.toSet()
    }

    private inline fun <reified T : Enum<T>> parseEnum(value: String?, default: T): T {
        return runCatching { java.lang.Enum.valueOf(T::class.java, value!!) }.getOrDefault(default)
    }
}
