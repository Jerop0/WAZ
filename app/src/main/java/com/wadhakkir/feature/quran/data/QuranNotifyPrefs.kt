package com.wadhakkir.feature.quran.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.quranNotifyStore: DataStore<Preferences> by preferencesDataStore(name = "quran_notify_prefs", corruptionHandler = startAgain("quran_notify_prefs"))

/**
 * Ayat the user marked with "أولوية التذكير" — a notification-selection PREFERENCE, never a
 * religious ranking. Local, offline, order-preserving (insertion order drives the notification
 * bias). Stored as "surah:ayah" refs. The Quran text itself is never altered here.
 */
class QuranNotifyPrefs(context: Context) {
    private val store = context.applicationContext.quranNotifyStore
    private val refsKey = stringPreferencesKey("refs") // "s:a|s:a|..."

    val refs: Flow<List<String>> = store.data.map { parse(it[refsKey]) }

    suspend fun refsOnce(): List<String> = parse(store.data.first()[refsKey])

    /** Toggle the preference for an ayah. Returns true if preferred afterwards. */
    suspend fun toggle(surah: Int, ayah: Int): Boolean {
        val ref = "$surah:$ayah"
        var nowPreferred = false
        store.edit { p ->
            val list = parse(p[refsKey]).toMutableList()
            if (list.remove(ref)) {
                nowPreferred = false
            } else {
                list.add(ref)
                nowPreferred = true
            }
            p[refsKey] = list.joinToString("|")
        }
        return nowPreferred
    }

    suspend fun remove(surah: Int, ayah: Int) = store.edit { p ->
        val list = parse(p[refsKey]).toMutableList()
        list.remove("$surah:$ayah")
        p[refsKey] = list.joinToString("|")
    }

    private fun parse(s: String?): List<String> =
        s?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
}
