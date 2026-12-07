package com.wadhakkir.feature.quran.data

import android.content.Context
import org.json.JSONArray

/**
 * Seeds the 114 sura names (bundled `quran/surahs.json`) used by Mushaf navigation. Idempotent: upserts
 * by sura number and does nothing once all 114 are present. No Quran text is seeded: the Quran is read
 * from the official Madinah Mushaf pages only.
 */
class QuranSeeder(context: Context, private val repository: QuranTextRepository) {
    private val appContext = context.applicationContext

    suspend fun seedIfNeeded() {
        if (repository.isSeeded()) return
        repository.seedSurahsIfEmpty(readSurahs())
    }

    private fun readSurahs(): List<QuranSurahEntity> {
        val arr = JSONArray(appContext.assets.open("quran/surahs.json").bufferedReader().use { it.readText() })
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            QuranSurahEntity(
                number = o.getInt("n"),
                nameAr = o.getString("name"),
                ayahCount = o.getInt("ayahs"),
                revelationPlaceAr = o.optString("type").ifEmpty { null },
            )
        }
    }
}
