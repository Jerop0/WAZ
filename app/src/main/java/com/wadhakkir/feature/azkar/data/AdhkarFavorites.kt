package com.wadhakkir.feature.azkar.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Starred adhkar, keyed by their number in حصن المسلم (1–267): stable across asset rebuilds, chapter
 * order changes and the daily sections. Local only.
 */
class AdhkarFavorites(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adhkar_favorites", Context.MODE_PRIVATE)
    private val _refs = MutableStateFlow(read())
    val refs: StateFlow<Set<Int>> = _refs

    private fun read(): Set<Int> = prefs.getStringSet(KEY, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()

    fun toggle(ref: Int) {
        val next = if (ref in _refs.value) _refs.value - ref else _refs.value + ref
        prefs.edit().putStringSet(KEY, next.map { it.toString() }.toSet()).apply()
        _refs.value = next
    }

    private companion object { const val KEY = "refs" }
}
