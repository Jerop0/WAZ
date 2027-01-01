package com.wadhakkir.feature.prayer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.MuezzinVoice
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.adhanStore: DataStore<Preferences> by preferencesDataStore(name = "adhan_prefs", corruptionHandler = startAgain("adhan_prefs"))

/** Which prayer times are announced, and the sounds of the prayer alerts. */
class AdhanPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val store = appContext.adhanStore

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val PRAYERS = stringSetPreferencesKey("prayers")
        val RECORDING = stringPreferencesKey("recording")
        val RISE = booleanPreferencesKey("adhan_rise")
        val VOLUME = floatPreferencesKey("adhan_volume")
        val CUSTOM = booleanPreferencesKey("custom")

        /**
         * New keys of 1.1.0. The sound that an older version saved is not read, so whoever updates starts without a sound,
         * as the owner decided on 2026-12-28.
         */
        fun sound(moment: SoundMoment, prayer: PrayerName? = null) =
            stringPreferencesKey("sound_${moment.key}" + (prayer?.let { "_${it.name}" } ?: ""))
    }

    private fun own(p: Preferences, moment: SoundMoment): Map<PrayerName, SoundChoice> =
        PrayerName.entries.mapNotNull { prayer -> p[Keys.sound(moment, prayer)]?.let { prayer to SoundChoice.parse(it) } }.toMap()

    val settings: Flow<AdhanSettings> = store.data.map { p ->
        val defaults = AdhanSettings()
        // Until 1.2.0 one recording was chosen for every whole Adhan.
        val earlier = MuezzinVoice.ofRecording(p[Keys.RECORDING])
        fun voiced(c: SoundChoice) = if (c.sound == AlertSound.ADHAN && c.voice == null) c.copy(voice = earlier) else c
        AdhanSettings(
            enabled = p[Keys.ENABLED] ?: defaults.enabled,
            prayers = p[Keys.PRAYERS]?.mapNotNull { name -> PrayerName.entries.firstOrNull { it.name == name } }?.toSet()
                ?: defaults.prayers,
            at = voiced(SoundChoice.parse(p[Keys.sound(SoundMoment.AT)])),
            before = voiced(SoundChoice.parse(p[Keys.sound(SoundMoment.BEFORE)])),
            atSounds = own(p, SoundMoment.AT).mapValues { voiced(it.value) },
            beforeSounds = own(p, SoundMoment.BEFORE).mapValues { voiced(it.value) },
            rise = p[Keys.RISE] ?: defaults.rise,
            adhanVolume = (p[Keys.VOLUME] ?: defaults.adhanVolume).coerceIn(AdhanSettings.MIN_VOLUME, 1f),
            custom = p[Keys.CUSTOM] ?: defaults.custom,
        )
    }

    /** False only when an older version saved that the Adhan is off; null when nothing was ever saved. */
    suspend fun savedEnabled(): Boolean? = store.data.first()[Keys.ENABLED]

    suspend fun setEnabled(enabled: Boolean) { store.edit { it[Keys.ENABLED] = enabled } }
    suspend fun setCustom(custom: Boolean) { store.edit { it[Keys.CUSTOM] = custom } }
    suspend fun setRise(on: Boolean) { store.edit { it[Keys.RISE] = on } }
    suspend fun setVolume(volume: Float) { store.edit { it[Keys.VOLUME] = volume.coerceIn(AdhanSettings.MIN_VOLUME, 1f) } }

    /** [prayer] null: the sound of every prayer, and the prayers that had their own go back to it. */
    suspend fun setSound(moment: SoundMoment, choice: SoundChoice, prayer: PrayerName? = null) {
        store.edit { p ->
            p[Keys.sound(moment, prayer)] = choice.stored
            if (prayer == null) PrayerName.entries.forEach { p.remove(Keys.sound(moment, it)) }
        }
    }

    suspend fun setPrayers(on: Set<PrayerName>) {
        store.edit { p ->
            p[Keys.PRAYERS] = on.map { it.name }.toSet()
            p[Keys.ENABLED] = on.isNotEmpty()
        }
    }

    suspend fun setPrayer(prayer: PrayerName, on: Boolean) {
        val now = settings.first().on
        setPrayers(if (on) now + prayer else now - prayer)
    }

    /** Back to a new install. Used by the device tests. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clear() { store.edit { it.clear() } }

    /** Bundled recordings. A damaged file counts as empty. */
    val catalog: AdhanCatalog by lazy {
        runCatching {
            AdhanCatalog.parse(appContext.assets.open(AdhanCatalog.ASSET_PATH).bufferedReader().use { it.readText() })
        }.getOrDefault(AdhanCatalog(emptyList()))
    }
}
