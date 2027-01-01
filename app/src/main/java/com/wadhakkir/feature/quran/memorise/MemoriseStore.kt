package com.wadhakkir.feature.quran.memorise

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.memoriseStore: DataStore<Preferences> by preferencesDataStore(name = "memorise_prefs", corruptionHandler = startAgain("memorise_prefs"))

/** The pages the user says they know by heart, and the ayat the test marked to be repeated («2:255»). Only on the phone. */
class MemorisePrefs(context: Context) {
    private val store = context.applicationContext.memoriseStore
    private val pagesKey = stringPreferencesKey("memorised_pages")
    private val repeatKey = stringPreferencesKey("repeat_ayat")

    val pages: Flow<Set<Int>> = store.data.map { p -> list(p[pagesKey]).mapNotNull { it.toIntOrNull() }.toSet() }.distinctUntilChanged()
    val repeat: Flow<List<String>> = store.data.map { list(it[repeatKey]) }.distinctUntilChanged()

    suspend fun setMemorised(page: Int, on: Boolean) {
        store.edit { p ->
            val now = list(p[pagesKey]).mapNotNull { it.toIntOrNull() }.toSet()
            p[pagesKey] = (if (on) now + page else now - page).sorted().joinToString(",")
        }
    }

    /** After a test: the wrong ones join the list, and the right ones leave it. */
    suspend fun tested(right: List<String>, wrong: List<String>) {
        store.edit { p -> p[repeatKey] = (list(p[repeatKey]) - right.toSet() + wrong).distinct().joinToString(",") }
    }

    private fun list(s: String?) = s.orEmpty().split(',').filter { it.isNotBlank() }
}
