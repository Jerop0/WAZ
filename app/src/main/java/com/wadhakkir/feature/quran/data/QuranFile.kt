package com.wadhakkir.feature.quran.data

import android.content.Context
import com.wadhakkir.feature.quran.domain.QuranQuotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The app's one Quran text: `assets/quran/quran_hafs20.json`, the King Fahd Complex's own text for the Hafs font. */
object QuranFile {
    const val ASSET = "quran/quran_hafs20.json"
    private val lock = Mutex()
    @Volatile private var ready: QuranQuotes? = null

    fun parse(json: String): List<List<String>> {
        val o = JSONObject(json)
        return (1..114).map { s -> o.getJSONArray(s.toString()).let { a -> List(a.length()) { a.getString(it) } } }
    }

    fun read(context: Context): List<List<String>> = parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })

    /** The index of quotations if it was needed before. */
    val quotes: QuranQuotes? get() = ready

    /** Made on the first page that quotes an ayah, and kept. */
    suspend fun quotes(context: Context): QuranQuotes = ready ?: lock.withLock {
        ready ?: withContext(Dispatchers.Default) { QuranQuotes(read(context.applicationContext)) }.also { ready = it }
    }
}
