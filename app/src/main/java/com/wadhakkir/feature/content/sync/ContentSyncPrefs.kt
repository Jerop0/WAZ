package com.wadhakkir.feature.content.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.contentSyncStore: DataStore<Preferences> by preferencesDataStore(name = "content_sync_prefs", corruptionHandler = startAgain("content_sync_prefs"))

/** Device-local sync preferences. Nothing here is ever uploaded. */
class ContentSyncPrefs(context: Context) : ContentSyncEngine.EtagStore {
    private val store = context.applicationContext.contentSyncStore

    private object K {
        val ETAG = stringPreferencesKey("manifest_etag")
        val WIFI_ONLY_MEDIA = booleanPreferencesKey("wifi_only_media")
        val LAST_ENQUEUED = longPreferencesKey("last_open_check_ms")
        val AUTO_VIDEO = booleanPreferencesKey("auto_video_downloads")
        val DOWNLOAD_CONTROL = stringPreferencesKey("video_download_control")
        val LAST_STALE_CHECK = longPreferencesKey("last_stale_check_ms")
    }

    override suspend fun etag(): String? = store.data.first()[K.ETAG]
    override suspend fun saveEtag(etag: String?) {
        store.edit { if (etag.isNullOrBlank()) it.remove(K.ETAG) else it[K.ETAG] = etag }
    }

    /** Automatic video downloads use Wi-Fi only unless the user allows mobile data. */
    val wifiOnlyMedia: Flow<Boolean> = store.data.map { it[K.WIFI_ONLY_MEDIA] ?: true }
    suspend fun wifiOnlyMediaOnce(): Boolean = wifiOnlyMedia.first()
    suspend fun setWifiOnlyMedia(v: Boolean) { store.edit { it[K.WIFI_ONLY_MEDIA] = v } }

    /** Download each post's uploaded video automatically after sync (while online). Default on. */
    val autoVideoDownloads: Flow<Boolean> = store.data.map { it[K.AUTO_VIDEO] ?: true }
    suspend fun autoVideoDownloadsOnce(): Boolean = autoVideoDownloads.first()
    suspend fun setAutoVideoDownloads(v: Boolean) { store.edit { it[K.AUTO_VIDEO] = v } }

    /** User control of video transfers: active, paused, or stopped. Text sync is never affected. */
    val downloadControl: Flow<DownloadControl> = store.data.map { DownloadControl.parse(it[K.DOWNLOAD_CONTROL]) }
    suspend fun downloadControlOnce(): DownloadControl = downloadControl.first()
    suspend fun setDownloadControl(v: DownloadControl) { store.edit { it[K.DOWNLOAD_CONTROL] = v.name } }

    /**
     * Throttle for background "is my content stale?" checks (reminder alarm): true at most once per
     * [minGapMs], so a one-minute cadence never turns into a sync every minute.
     */
    suspend fun shouldRefreshStale(nowMs: Long, minGapMs: Long): Boolean {
        val last = store.data.first()[K.LAST_STALE_CHECK] ?: 0L
        if (nowMs - last < minGapMs) return false
        store.edit { it[K.LAST_STALE_CHECK] = nowMs }
        return true
    }

    /** Throttle for the app-open check so resuming the app repeatedly never hammers the server. */
    suspend fun shouldCheckOnOpen(nowMs: Long, minGapMs: Long): Boolean {
        val last = store.data.first()[K.LAST_ENQUEUED] ?: 0L
        if (nowMs - last < minGapMs) return false
        store.edit { it[K.LAST_ENQUEUED] = nowMs }
        return true
    }
}

enum class DownloadControl {
    ACTIVE, PAUSED, STOPPED;

    companion object {
        fun parse(v: String?): DownloadControl = entries.firstOrNull { it.name == v } ?: ACTIVE
    }
}
