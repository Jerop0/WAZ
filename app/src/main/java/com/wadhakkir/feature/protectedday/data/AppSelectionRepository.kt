package com.wadhakkir.feature.protectedday.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * User settings for Protected Day app restriction and the unlock reminder.
 *
 * - Which apps are considered distracting ([restrictedPackages]).
 * - Whether WhatsApp is allowed even when restricted ([whatsAppException]).
 * - Whether the optional enhanced AccessibilityService detector is enabled
 *   ([enhancedAccessibility]). The default UsageStatsManager detector is always available.
 * - Unlock reminder pause/quiet hours.
 */
data class ProtectedDaySettings(
    val restrictedPackages: Set<String> = emptySet(),
    val whatsAppException: Boolean = false,
    val enhancedAccessibility: Boolean = false,
    val reminderPaused: Boolean = false,
    val reminderQuietStartMinute: Int = 22 * 60,
    val reminderQuietEndMinute: Int = 7 * 60,
)

private val Context.protectedDayDataStore: DataStore<Preferences> by preferencesDataStore(name = "protected_day_prefs", corruptionHandler = startAgain("protected_day_prefs"))

class AppSelectionRepository(context: Context) {

    private val store = context.applicationContext.protectedDayDataStore

    private object Keys {
        val RESTRICTED_PACKAGES = stringSetPreferencesKey("restricted_packages")
        val WHATSAPP_EXCEPTION = booleanPreferencesKey("whatsapp_exception")
        val ENHANCED_ACCESSIBILITY = booleanPreferencesKey("enhanced_accessibility")
        val REMINDER_PAUSED = booleanPreferencesKey("reminder_paused")
        val REMINDER_QUIET_START = intPreferencesKey("reminder_quiet_start_minute")
        val REMINDER_QUIET_END = intPreferencesKey("reminder_quiet_end_minute")
    }

    val settings: Flow<ProtectedDaySettings> = store.data.map { p ->
        ProtectedDaySettings(
            restrictedPackages = p[Keys.RESTRICTED_PACKAGES] ?: emptySet(),
            whatsAppException = p[Keys.WHATSAPP_EXCEPTION] ?: false,
            enhancedAccessibility = p[Keys.ENHANCED_ACCESSIBILITY] ?: false,
            reminderPaused = p[Keys.REMINDER_PAUSED] ?: false,
            reminderQuietStartMinute = p[Keys.REMINDER_QUIET_START] ?: (22 * 60),
            reminderQuietEndMinute = p[Keys.REMINDER_QUIET_END] ?: (7 * 60),
        )
    }

    suspend fun saveRestrictedPackages(packages: Set<String>) {
        store.edit { it[Keys.RESTRICTED_PACKAGES] = packages }
    }

    suspend fun setWhatsAppException(enabled: Boolean) {
        store.edit { it[Keys.WHATSAPP_EXCEPTION] = enabled }
    }

    suspend fun setEnhancedAccessibility(enabled: Boolean) {
        store.edit { it[Keys.ENHANCED_ACCESSIBILITY] = enabled }
    }

    suspend fun setReminderPaused(paused: Boolean) {
        store.edit { it[Keys.REMINDER_PAUSED] = paused }
    }

    suspend fun setReminderQuietHours(startMinute: Int, endMinute: Int) {
        store.edit {
            it[Keys.REMINDER_QUIET_START] = startMinute
            it[Keys.REMINDER_QUIET_END] = endMinute
        }
    }

    /** Toggle one package in the restricted set. */
    suspend fun toggleRestrictedPackage(packageName: String, restricted: Boolean) {
        store.edit { prefs ->
            val current = prefs[Keys.RESTRICTED_PACKAGES] ?: emptySet()
            prefs[Keys.RESTRICTED_PACKAGES] = if (restricted) {
                current + packageName
            } else {
                current - packageName
            }
        }
    }
}
