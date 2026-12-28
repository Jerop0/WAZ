package com.wadhakkir.feature.quran.mushaf

import android.content.Context
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The whole Mushaf as it lies in the app: the text, the rows of its pages, the titles and the index. Works without internet. */
class MushafBook(val quran: List<List<String>>, val layout: MushafLayout, val titles: List<String>, val index: MadinahPageIndex) {
    /** «سُورَةُ النُّورِ», with all its vowel marks. */
    fun title(surah: Int): String = titles[surah - 1]

    /** The name alone, for the thin line above the page. */
    fun name(surah: Int): String = plain(titles[surah - 1]).removePrefix("سورة ")

    fun pageOf(surah: Int, ayah: Int): Int = index.pageForAyah(surah, ayah) ?: 1

    companion object {
        private const val TITLES = "quran/surah_titles.json"
        private val MARKS = Regex("[\u064B-\u0652\u0670]")
        private val lock = Mutex()
        @Volatile private var ready: MushafBook? = null

        fun plain(text: String): String = MARKS.replace(text, "").replace('\u0671', '\u0627')

        fun titlesOf(json: String): List<String> = JSONObject(json).getJSONArray("titles").let { a -> List(a.length()) { a.getString(it) } }

        /** Read once, on the first opening of the Mushaf, and kept while the app runs. */
        suspend fun open(context: Context): MushafBook = ready ?: lock.withLock {
            ready ?: withContext(Dispatchers.Default) {
                val assets = context.applicationContext.assets
                fun text(path: String) = assets.open(path).bufferedReader().use { it.readText() }
                val quran = QuranFile.read(context.applicationContext)
                MushafBook(quran, MushafLayout(quran, text(MushafLayout.ASSET)), titlesOf(text(TITLES)), MadinahPageIndex.parse(text(MadinahPageIndex.ASSET_PATH)))
            }.also { ready = it }
        }
    }
}
