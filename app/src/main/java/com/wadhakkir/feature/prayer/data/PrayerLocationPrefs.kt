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
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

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
    /** Minutes the user adds to (or takes from) one prayer's calculated time, e.g. to match their mosque. */
    val corrections: Map<PrayerName, Int> = emptyMap(),
    /** Prayers whose reminder before the time is off; everything not listed is on. */
    val beforeOff: Set<PrayerName> = emptySet(),
    /** Prayers whose reminder after the prayer is off. */
    val afterOff: Set<PrayerName> = emptySet(),
    /** How long after the prayer time the after-prayer reminder comes. */
    val afterMinutes: Int = 20,
) {
    /** The calculated [minute] of [prayer] with the user's correction, kept inside the same day. */
    fun corrected(prayer: PrayerName, minute: Int?): Int? =
        minute?.let { (it + (corrections[prayer] ?: 0)).coerceIn(0, 24 * 60 - 1) }

    /**
     * The five times of [date] here, by the chosen method and with the user's corrections; empty without a
     * place. Every screen and every alert reads the times from this one function, so none can miss a correction.
     */
    fun timesOn(date: LocalDate, offsetHours: Double): Map<PrayerName, Int> {
        if (lat == null || lon == null) return emptyMap()
        return PrayerTimes.compute(date, lat, lon, offsetHours, calcMethod, asrMethod)
            .mapValues { (prayer, minute) -> corrected(prayer, minute) ?: minute }
    }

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
        val BEFORE_OFF = stringSetPreferencesKey("before_off")
        val AFTER_OFF = stringSetPreferencesKey("after_off")
        val AFTER_MINUTES = intPreferencesKey("after_minutes")
        fun correction(prayer: PrayerName) = intPreferencesKey("correction_${prayer.name}")
    }

    private fun names(saved: Set<String>?): Set<PrayerName> = PrayerName.entries.filter { it.name in saved.orEmpty() }.toSet()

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
            corrections = PrayerName.entries.mapNotNull { n -> p[Keys.correction(n)]?.takeIf { it != 0 }?.let { n to it } }.toMap(),
            beforeOff = names(p[Keys.BEFORE_OFF]),
            afterOff = names(p[Keys.AFTER_OFF]),
            afterMinutes = p[Keys.AFTER_MINUTES] ?: 20,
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

    /** Back to "no place chosen", as after an install. Used by the device tests. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clear() { store.edit { it.clear() } }

    suspend fun setMethod(method: CalculationMethod) { store.edit { it[Keys.METHOD] = method.name } }
    suspend fun setAsrHanafi(hanafi: Boolean) { store.edit { it[Keys.ASR_HANAFI] = hanafi } }
    suspend fun setRemindersEnabled(enabled: Boolean) { store.edit { it[Keys.REMINDERS] = enabled } }
    suspend fun setAdvanceMinutes(minutes: Int) { store.edit { it[Keys.ADVANCE] = minutes.coerceIn(0, 60) } }
    suspend fun setAfterMinutes(minutes: Int) { store.edit { it[Keys.AFTER_MINUTES] = minutes.coerceIn(5, 60) } }
    suspend fun setCorrection(prayer: PrayerName, minutes: Int) {
        store.edit { it[Keys.correction(prayer)] = minutes.coerceIn(-MAX_CORRECTION, MAX_CORRECTION) }
    }
    suspend fun setBefore(prayer: PrayerName, on: Boolean) = toggle(Keys.BEFORE_OFF, prayer, on)
    suspend fun setAfter(prayer: PrayerName, on: Boolean) = toggle(Keys.AFTER_OFF, prayer, on)

    private suspend fun toggle(key: Preferences.Key<Set<String>>, prayer: PrayerName, on: Boolean) {
        store.edit { p -> p[key] = if (on) p[key].orEmpty() - prayer.name else p[key].orEmpty() + prayer.name }
    }

    companion object {
        const val MAX_CORRECTION = 30
        val AFTER_OPTIONS = listOf(10, 15, 20, 30)
    }
}
