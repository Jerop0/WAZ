package com.wadhakkir.feature.content.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.contentSyncStore: DataStore<Preferences> by preferencesDataStore(name = "content_sync_prefs")

/** Device-local sync preferences. Nothing here is ever uploaded. */
class ContentSyncPrefs(context: Context) : ContentSyncEngine.EtagStore {
    private val store = context.applicationContext.contentSyncStore

    private object K {
        val ETAG = stringPreferencesKey("manifest_etag")
        val WIFI_ONLY_MEDIA = booleanPreferencesKey("wifi_only_media")
        val LAST_ENQUEUED = longPreferencesKey("last_open_check_ms")
    }

    override suspend fun etag(): String? = store.data.first()[K.ETAG]
    override suspend fun saveEtag(etag: String?) {
        store.edit { if (etag.isNullOrBlank()) it.remove(K.ETAG) else it[K.ETAG] = etag }
    }

    /** Videos are never downloaded automatically; when the user asks, default to Wi-Fi only. */
    val wifiOnlyMedia: Flow<Boolean> = store.data.map { it[K.WIFI_ONLY_MEDIA] ?: true }
    suspend fun wifiOnlyMediaOnce(): Boolean = wifiOnlyMedia.first()
    suspend fun setWifiOnlyMedia(v: Boolean) { store.edit { it[K.WIFI_ONLY_MEDIA] = v } }

    /** Throttle for the app-open check so resuming the app repeatedly never hammers the server. */
    suspend fun shouldCheckOnOpen(nowMs: Long, minGapMs: Long): Boolean {
        val last = store.data.first()[K.LAST_ENQUEUED] ?: 0L
        if (nowMs - last < minGapMs) return false
        store.edit { it[K.LAST_ENQUEUED] = nowMs }
        return true
    }
}
