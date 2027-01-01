package com.wadhakkir.feature.azkar.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import com.wadhakkir.core.time.WaDates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.adhkarProgressStore: DataStore<Preferences> by preferencesDataStore(name = "adhkar_progress", corruptionHandler = startAgain("adhkar_progress"))

/**
 * Per-day adhkar counter progress, keyed by section + item index + local date. Progress resets
 * automatically when the local day changes (a stored day other than today reads as empty).
 * Local-only and DataStore-backed, so it needs no Room schema change. Source-stated repeat
 * counts live in the bundled asset; this only records how many the user has tapped today.
 */
class AdhkarProgressPrefs(context: Context) {
    private val store = context.applicationContext.adhkarProgressStore
    private val dayKey = longPreferencesKey("day")
    private val countsKey = stringPreferencesKey("counts") // JSON { "section:index": count }
    private val sizeKey = intPreferencesKey("text_size")

    /** The reader's own text size, a step of [TEXT_STEPS]. */
    val textStep: Flow<Int> = store.data.map { (it[sizeKey] ?: DEFAULT_STEP).coerceIn(TEXT_STEPS.indices) }
    suspend fun setTextStep(step: Int) = store.edit { it[sizeKey] = step.coerceIn(TEXT_STEPS.indices) }

    private fun key(section: String, index: Int) = "$section:$index"

    /** Today's counts for [section] as item-index -> count; empty when the stored day isn't today. */
    fun sectionProgress(section: String): Flow<Map<Int, Int>> = store.data.map { p ->
        if ((p[dayKey] ?: -1L) != WaDates.todayEpochDay()) emptyMap()
        else parse(p[countsKey])
            .filterKeys { it.startsWith("$section:") }
            .mapKeys { it.key.substringAfter(':').toIntOrNull() ?: -1 }
            .filterKeys { it >= 0 }
    }

    /** Count one repetition, never beyond the source-stated [max]. */
    suspend fun increment(section: String, index: Int, max: Int) = store.edit { p ->
        val map = todayMap(p)
        val k = key(section, index)
        val cur = map[k] ?: 0
        if (cur < max) map[k] = cur + 1
        write(p, map)
    }

    /** Takes one repetition back, for a tap by mistake. */
    suspend fun decrement(section: String, index: Int) = store.edit { p ->
        val map = todayMap(p)
        val k = key(section, index)
        val cur = map[k] ?: 0
        if (cur > 1) map[k] = cur - 1 else map.remove(k)
        write(p, map)
    }

    suspend fun resetItem(section: String, index: Int) = store.edit { p ->
        val map = todayMap(p)
        map.remove(key(section, index))
        write(p, map)
    }

    /** Clear today's progress for every item in [section] (used by the confirmed reset-all). */
    suspend fun resetSection(section: String) = store.edit { p ->
        val map = todayMap(p)
        map.keys.filter { it.startsWith("$section:") }.toList().forEach { map.remove(it) }
        write(p, map)
    }

    private fun todayMap(p: Preferences): MutableMap<String, Int> =
        if ((p[dayKey] ?: -1L) != WaDates.todayEpochDay()) mutableMapOf()
        else parse(p[countsKey]).toMutableMap()

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, map: Map<String, Int>) {
        p[dayKey] = WaDates.todayEpochDay()
        p[countsKey] = dump(map)
    }

    private fun parse(s: String?): Map<String, Int> {
        if (s.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(s)
            o.keys().asSequence().associateWith { o.getInt(it) }
        }.getOrDefault(emptyMap())
    }

    private fun dump(map: Map<String, Int>): String {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        return o.toString()
    }

    companion object {
        val TEXT_STEPS = listOf(0.8f, 1f, 1.2f, 1.45f)
        const val DEFAULT_STEP = 1
    }
}
