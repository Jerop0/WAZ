package com.wadhakkir.feature.prayer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Persisted prayer location + calculation + reminder preferences. The selected city is saved
 * once (with its coordinates) so every new day inherits it — no GPS, no re-selection. Default
 * is unset: the UI prompts the user to choose a city; the app never silently substitutes one.
 */
data class PrayerLocation(
    val cityAr: String? = null,
    val countryAr: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val method: String = CalculationMethod.MWL.name,
    val asrHanafi: Boolean = false,
    val remindersEnabled: Boolean = false,
    val advanceMinutes: Int = 10,
    val fromDevice: Boolean = false,
) {
    val isConfigured: Boolean get() = lat != null && lon != null
    val asrMethod: PrayerTimes.AsrMethod
        get() = if (asrHanafi) PrayerTimes.AsrMethod.HANAFI else PrayerTimes.AsrMethod.STANDARD
    val calcMethod: CalculationMethod
        get() = runCatching { CalculationMethod.valueOf(method) }.getOrDefault(CalculationMethod.MWL)
}

private val Context.prayerLocationStore: DataStore<Preferences> by preferencesDataStore(name = "prayer_location_prefs")

class PrayerLocationPrefs(context: Context) {
    private val store = context.applicationContext.prayerLocationStore

    private object Keys {
        val CITY = stringPreferencesKey("city_ar")
        val COUNTRY = stringPreferencesKey("country_ar")
        val LAT = doublePreferencesKey("lat")
        val LON = doublePreferencesKey("lon")
        val METHOD = stringPreferencesKey("method")
        val ASR_HANAFI = booleanPreferencesKey("asr_hanafi")
        val REMINDERS = booleanPreferencesKey("reminders_enabled")
        val ADVANCE = intPreferencesKey("advance_minutes")
        val FROM_DEVICE = booleanPreferencesKey("device_fix")
    }

    val location: Flow<PrayerLocation> = store.data.map { p ->
        PrayerLocation(
            cityAr = p[Keys.CITY],
            countryAr = p[Keys.COUNTRY],
            lat = p[Keys.LAT],
            lon = p[Keys.LON],
            method = p[Keys.METHOD] ?: CalculationMethod.MWL.name,
            asrHanafi = p[Keys.ASR_HANAFI] ?: false,
            remindersEnabled = p[Keys.REMINDERS] ?: false,
            // The 0..45 slider became 5/10/15/30 options: a saved value maps to the nearest one.
            advanceMinutes = com.wadhakkir.feature.worship.domain.WorshipTimes.nearestPreparation(p[Keys.ADVANCE] ?: 10),
            fromDevice = p[Keys.FROM_DEVICE] ?: false,
        )
    }

    suspend fun setCity(city: City, fromDevice: Boolean = false) {
        store.edit {
            it[Keys.CITY] = city.nameAr
            it[Keys.FROM_DEVICE] = fromDevice
            it[Keys.COUNTRY] = city.countryAr
            it[Keys.LAT] = city.lat
            it[Keys.LON] = city.lon
        }
    }

    suspend fun setMethod(method: CalculationMethod) { store.edit { it[Keys.METHOD] = method.name } }
    suspend fun setAsrHanafi(hanafi: Boolean) { store.edit { it[Keys.ASR_HANAFI] = hanafi } }
    suspend fun setRemindersEnabled(enabled: Boolean) { store.edit { it[Keys.REMINDERS] = enabled } }
    suspend fun setAdvanceMinutes(minutes: Int) { store.edit { it[Keys.ADVANCE] = minutes.coerceIn(0, 60) } }
}
