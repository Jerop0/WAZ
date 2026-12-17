package com.wadhakkir.feature.prayer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.adhanStore: DataStore<Preferences> by preferencesDataStore(name = "adhan_prefs")

/** The user's Adhan choices, in their own store so no existing reminder setting is touched. */
class AdhanPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val store = appContext.adhanStore

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val PRAYERS = stringSetPreferencesKey("prayers")
        val SOUND = stringPreferencesKey("sound")
        val RECORDING = stringPreferencesKey("recording")
    }

    val settings: Flow<AdhanSettings> = store.data.map { p ->
        val defaults = AdhanSettings()
        AdhanSettings(
            enabled = p[Keys.ENABLED] ?: defaults.enabled,
            prayers = p[Keys.PRAYERS]?.mapNotNull { name -> PrayerName.entries.firstOrNull { it.name == name } }?.toSet()
                ?: defaults.prayers,
            sound = AdhanSound.entries.firstOrNull { it.name == p[Keys.SOUND] } ?: defaults.sound,
            recordingId = p[Keys.RECORDING],
        )
    }

    suspend fun setEnabled(enabled: Boolean) { store.edit { it[Keys.ENABLED] = enabled } }
    suspend fun setSound(sound: AdhanSound) { store.edit { it[Keys.SOUND] = sound.name } }
    suspend fun setRecording(id: String) { store.edit { it[Keys.RECORDING] = id } }
    suspend fun setPrayer(prayer: PrayerName, on: Boolean) {
        store.edit { p ->
            val current = p[Keys.PRAYERS] ?: PrayerName.entries.map { it.name }.toSet()
            p[Keys.PRAYERS] = if (on) current + prayer.name else current - prayer.name
        }
    }

    /** Bundled recordings. Empty until the owner supplies a licensed file; a damaged file counts as empty. */
    val catalog: AdhanCatalog by lazy {
        runCatching {
            AdhanCatalog.parse(appContext.assets.open(AdhanCatalog.ASSET_PATH).bufferedReader().use { it.readText() })
        }.getOrDefault(AdhanCatalog(emptyList()))
    }
}
