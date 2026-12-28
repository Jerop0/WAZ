package com.wadhakkir.feature.hadith.data

import android.content.Context
import com.wadhakkir.feature.hadith.domain.HadithSet
import org.json.JSONArray

/**
 * Puts the 80 hadiths of `assets/hadith/hadith_80.json` into Room, letter by letter as the file has them, and takes out the two
 * collections that version 1.1.0 retired. Runs at every start and changes nothing once the 80 are there.
 */
class HadithSeeder(context: Context, private val repository: HadithRepository) {
    private val appContext = context.applicationContext

    suspend fun seedIfNeeded() {
        repository.removeRetired()
        if (repository.bundledCount() >= COUNT) return
        repository.seed(parse(appContext.assets.open(ASSET).bufferedReader().use { it.readText() }))
    }

    companion object {
        const val ASSET = "hadith/hadith_80.json"
        const val COUNT = 80
        const val KEY_PREFIX = "h80-"
        private const val FIRST_ID = 8001L

        /** The file also holds the page of each hadith on hdith.com, for checking; the app never shows it, so it is not read. */
        fun parse(json: String): List<HadithEntity> {
            val rows = JSONArray(json)
            return List(rows.length()) { i ->
                val o = rows.getJSONObject(i)
                val section = o.getString("section")
                HadithEntity(
                    id = FIRST_ID + i,
                    collectionAr = o.getString("book"),
                    numberAr = o.getInt("number").toString(),
                    textAr = o.getString("textAr"),
                    narratorAr = o.getString("narrator"),
                    gradeAr = "صحيح",
                    topicId = HadithSet.entries.first { it.section == section }.id,
                    sourceAr = section,
                    hadithKey = KEY_PREFIX + (i + 1),
                )
            }
        }
    }
}
