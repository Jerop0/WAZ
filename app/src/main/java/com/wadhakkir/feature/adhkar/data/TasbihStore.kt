package com.wadhakkir.feature.adhkar.data

import android.content.Context
import com.wadhakkir.feature.adhkar.domain.Tasbih
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the numbers of the counter on the phone: each press is written at once. */
class TasbihStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tasbih", Context.MODE_PRIVATE)
    private val kept = MutableStateFlow(Tasbih.parse(prefs.getString(KEY, null)))
    val state: StateFlow<Tasbih> = kept.asStateFlow()

    fun save(next: Tasbih) {
        kept.value = next
        prefs.edit().putString(KEY, next.toJson()).apply()
    }

    private companion object { const val KEY = "counter" }
}
