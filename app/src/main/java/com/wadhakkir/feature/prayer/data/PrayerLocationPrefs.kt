package com.wadhakkir.feature.prayer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.prayer.domain.QuietAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * The place prayer times are calculated for, and the reminder choices. The place is saved with its
 * coordinates so every new day inherits it. Default is unset: the UI prompts the user for it; the app never
 * silently substitutes one. The calculation authority follows the country ([Cities.methodFor]) and is not a
 * setting: the owner decided on 2026-12-24 that times are automatic and nothing about them is shown.
 */
data class PrayerLocation(
    val cityAr: String? = null,
    val countryAr: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val method: String = CalculationMethod.EGYPT.name,
    val asrHanafi: Boolean = false,
    /** Off only when an older version saved it so; since 1.1.0 [beforeOff] and [afterOff] say everything. */
    val remindersEnabled: Boolean = true,
    val advanceMinutes: Int = DEFAULT_ADVANCE,
    /** The prayers with minutes of their own before them; the others have [advanceMinutes]. */
    val advanceOwn: Map<PrayerName, Int> = emptyMap(),
    val fromDevice: Boolean = false,
    /** Prayers whose reminder before the time is off; everything not listed is on. */
    val beforeOff: Set<PrayerName> = emptySet(),
    /** Prayers whose reminder after the prayer is off. All of them from the start: it is an addition the user chooses. */
    val afterOff: Set<PrayerName> = PrayerName.entries.toSet(),
    /** How long after the prayer time the after-prayer reminder comes. */
    val afterMinutes: Int = 20,
    /** What the two prayer alerts do while the phone is silent. */
    val quietAlert: QuietAlert = QuietAlert.NONE,
) {
    /**
     * The five times of [date] here; empty without a place. Every screen and every alert reads the times from
     * this one function, so they always agree.
     */
    fun timesOn(date: LocalDate, offsetHours: Double): Map<PrayerName, Int> {
        if (lat == null || lon == null) return emptyMap()
        return PrayerTimes.compute(date, lat, lon, offsetHours, calcMethod, asrMethod)
    }

    /** The prayers with a reminder before them, and with one after them. */
    val before: Set<PrayerName> get() = if (remindersEnabled) PrayerName.entries.toSet() - beforeOff else emptySet()
    val after: Set<PrayerName> get() = if (remindersEnabled) PrayerName.entries.toSet() - afterOff else emptySet()

    /** «إشعار الشروق» and «إشعار الليل» for whoever never switched them: with the reminders before the prayers, so on in «معتاد» and off in «هادئ». */
    val dailyByMode: Boolean get() = before.isNotEmpty()

    fun minutesBefore(prayer: PrayerName): Int = advanceOwn[prayer] ?: advanceMinutes

    val isConfigured: Boolean get() = lat != null && lon != null
    val asrMethod: PrayerTimes.AsrMethod
        get() = if (asrHanafi) PrayerTimes.AsrMethod.HANAFI else PrayerTimes.AsrMethod.STANDARD
    val calcMethod: CalculationMethod
        get() = runCatching { CalculationMethod.valueOf(method) }.getOrDefault(CalculationMethod.EGYPT)
}

/** Five minutes since 1.2.1, for whoever never chose. */
private const val DEFAULT_ADVANCE = 5

private val Context.prayerLocationStore: DataStore<Preferences> by preferencesDataStore(name = "prayer_location_prefs", corruptionHandler = startAgain("prayer_location_prefs"))

class PrayerLocationPrefs(context: Context) {
    private val store = context.applicationContext.prayerLocationStore

    private object Keys {
        val CITY = stringPreferencesKey("city_ar")
        val COUNTRY = stringPreferencesKey("country_ar")
        val LAT = doublePreferencesKey("lat")
        val LON = doublePreferencesKey("lon")
        val METHOD = stringPreferencesKey("method")
        val REMINDERS = booleanPreferencesKey("reminders_enabled")
        val ADVANCE = intPreferencesKey("advance_minutes")
        fun own(prayer: PrayerName) = intPreferencesKey("advance_minutes_${prayer.name}")
        val FROM_DEVICE = booleanPreferencesKey("device_fix")
        val BEFORE_OFF = stringSetPreferencesKey("before_off")
        val AFTER_OFF = stringSetPreferencesKey("after_off")
        val AFTER_MINUTES = intPreferencesKey("after_minutes")
        val QUIET_ALERT = stringPreferencesKey("quiet_alert")
        val FIX_AT = longPreferencesKey("device_fix_at")
    }

    private fun names(saved: Set<String>?): Set<PrayerName> = PrayerName.entries.filter { it.name in saved.orEmpty() }.toSet()

    val location: Flow<PrayerLocation> = store.data.map { p ->
        PrayerLocation(
            cityAr = p[Keys.CITY],
            countryAr = p[Keys.COUNTRY],
            lat = p[Keys.LAT],
            lon = p[Keys.LON],
            // A known country decides; only a place far from every listed city needs the one saved with it.
            method = p[Keys.COUNTRY]?.takeIf { it != Cities.DEVICE_COUNTRY }?.let { Cities.suggestedMethod(it).name }
                ?: p[Keys.METHOD] ?: CalculationMethod.EGYPT.name,
            asrHanafi = Cities.usesHanafiAsr(p[Keys.COUNTRY]),
            remindersEnabled = p[Keys.REMINDERS] ?: true,
            // The 0..45 slider became 5/10/15/20/30 options: a saved value maps to the nearest one.
            advanceMinutes = com.wadhakkir.feature.worship.domain.WorshipTimes.nearestPreparation(p[Keys.ADVANCE] ?: DEFAULT_ADVANCE),
            advanceOwn = PrayerName.entries.mapNotNull { n -> p[Keys.own(n)]?.let { n to com.wadhakkir.feature.worship.domain.WorshipTimes.nearestPreparation(it) } }.toMap(),
            fromDevice = p[Keys.FROM_DEVICE] ?: false,
            beforeOff = names(p[Keys.BEFORE_OFF]),
            afterOff = p[Keys.AFTER_OFF]?.let { names(it) } ?: PrayerName.entries.toSet(),
            afterMinutes = p[Keys.AFTER_MINUTES] ?: 20,
            quietAlert = QuietAlert.entries.firstOrNull { it.name == p[Keys.QUIET_ALERT] } ?: QuietAlert.NONE,
        )
    }

    /** When the phone's position was last read for an automatic place; 0 when it is not known. */
    suspend fun deviceFixAtMs(): Long = store.data.first()[Keys.FIX_AT] ?: 0L

    /** Saves the place with its calculation [method]; [atMs] is when an automatic place was read. */
    suspend fun setCity(city: City, fromDevice: Boolean = false, method: CalculationMethod = Cities.suggestedMethod(city.countryAr), atMs: Long = System.currentTimeMillis()) {
        store.edit {
            it[Keys.METHOD] = method.name
            if (fromDevice) it[Keys.FIX_AT] = atMs else it.remove(Keys.FIX_AT)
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

    suspend fun setQuietAlert(choice: QuietAlert) { store.edit { it[Keys.QUIET_ALERT] = choice.name } }
    /** One number for every prayer; those that had their own go back to it. */
    suspend fun setAdvanceMinutes(minutes: Int) {
        store.edit { p ->
            p[Keys.ADVANCE] = minutes.coerceIn(0, 60)
            PrayerName.entries.forEach { p.remove(Keys.own(it)) }
        }
    }
    suspend fun setAdvanceMinutes(prayer: PrayerName, minutes: Int) { store.edit { it[Keys.own(prayer)] = minutes.coerceIn(0, 60) } }
    /** Back to one number for all, as in «هادئ» and «معتاد». */
    suspend fun clearOwnMinutes() { store.edit { p -> PrayerName.entries.forEach { p.remove(Keys.own(it)) } } }
    suspend fun setAfterMinutes(minutes: Int) { store.edit { it[Keys.AFTER_MINUTES] = minutes.coerceIn(5, 60) } }
    /** The prayers with a reminder before them, and with one after them. */
    suspend fun setBefore(on: Set<PrayerName>) { store.edit { it[Keys.BEFORE_OFF] = off(on); it[Keys.REMINDERS] = true } }
    suspend fun setAfter(on: Set<PrayerName>) { store.edit { it[Keys.AFTER_OFF] = off(on); it[Keys.REMINDERS] = true } }
    private fun off(on: Set<PrayerName>): Set<String> = PrayerName.entries.filter { it !in on }.map { it.name }.toSet()

    /** Null when the reminders were never switched on or off. */
    suspend fun savedReminders(): Boolean? = store.data.first()[Keys.REMINDERS]

    companion object {
        val AFTER_OPTIONS = listOf(10, 15, 20, 30)
    }
}
