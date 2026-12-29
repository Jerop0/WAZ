package com.wadhakkir.feature.notice.data

import android.content.Context
import com.wadhakkir.feature.notice.domain.DeathHadith
import org.json.JSONArray

/** The hadiths of the section «الموت» of the 80, for the night. Read once; their words are never changed. */
object DeathHadiths {
    const val ASSET = "hadith/hadith_80.json"
    @Volatile private var ready: List<DeathHadith>? = null

    fun parse(json: String): List<DeathHadith> = JSONArray(json).let { a -> List(a.length()) { a.getJSONObject(it) } }
        .filter { it.getString("section") == DeathHadith.SECTION }.map { DeathHadith(it.getString("book"), it.getInt("number"), it.getString("textAr")) }

    fun of(context: Context): List<DeathHadith> = ready ?: parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }).also { ready = it }
}
