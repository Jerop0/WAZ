package com.wadhakkir.feature.quran.data

import android.content.Context
import org.json.JSONArray

/**
 * Seeds the complete Quran text (114 suras, 6236 ayat) from [QuranFile], letter by letter. Idempotent and repairable: it runs
 * until all ayat are there in the letters of the Hafs font, also on a phone that held the older text, and never duplicates rows.
 */
class QuranSeeder(context: Context, private val repository: QuranTextRepository) {
    private val appContext = context.applicationContext

    suspend fun seedIfNeeded() {
        if (repository.isSeeded()) return
        val surahs = readSurahs()
        val ayat = readAyat()
        check(surahs.size == 114 && ayat.size == 6236) { "bundled Quran text incomplete: ${surahs.size} suras, ${ayat.size} ayat" }
        repository.seed(surahs, ayat)
    }

    private fun asset(path: String): String =
        appContext.assets.open(path).bufferedReader().use { it.readText() }

    private fun readSurahs(): List<QuranSurahEntity> {
        val arr = JSONArray(asset("quran/surahs.json"))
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

    private fun readAyat(): List<QuranAyahEntity> = QuranFile.read(appContext).flatMapIndexed { s, ayat ->
        ayat.mapIndexed { a, text -> QuranAyahEntity(ref = "${s + 1}:${a + 1}", surah = s + 1, ayah = a + 1, textAr = text) }
    }
}
