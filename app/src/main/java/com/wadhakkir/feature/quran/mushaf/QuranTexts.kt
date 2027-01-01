package com.wadhakkir.feature.quran.mushaf

import com.wadhakkir.feature.content.sync.ContentApiConfig
import com.wadhakkir.feature.quran.box.WordKeys
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One text of the boxes, exactly as its source sent it, with the name of its book. */
data class QuranNote(val text: String, val word: String, val book: String, val publisher: String, val version: String)

/** What the server answered: the text, nothing for this place, or no answer. */
sealed interface NoteAnswer {
    data class Found(val note: QuranNote) : NoteAnswer
    data object Nothing : NoteAnswer
    data object Silent : NoteAnswer
}

private const val TAFSIR = "مركز تفسير للدراسات القرآنية"

/** The works of the boxes, under the names of our server (backend/src/QuranTexts.php). */
enum class QuranWork(
    val id: String, val labelAr: String, val place: Place,
    /** The name of the book with its publisher. Null for the books of QuranEnc, which our server gives with their version. */
    val book: String? = null,
    /** The address of a long book at «سورة» (surahapp.com), which the phone asks itself. A book without one lies in the app ([BundledTexts]) or comes from our server. */
    val slug: String? = null,
    /** A book with something for few places only: its name is shown where it has a text, and nowhere else. */
    val isRare: Boolean = false,
) {
    MEANING("maani", "المعنى", Place.WORD, "معاني الكلمات، الإصدار الأول · $TAFSIR"),
    EERAB("eerab", "الإعراب", Place.WORD, "إعراب القرآن الكريم · $TAFSIR"), TASREEF("tasreef", "التصريف", Place.WORD, "تصريف كلمات القرآن · $TAFSIR"),
    QERAAT("qeraat", "القراءات", Place.WORD, "بيان القراءات · $TAFSIR"), RASM("rasm", "الرسم", Place.WORD, "الرسم · $TAFSIR", isRare = true),
    PICTURE("pic", "صورة", Place.WORD, "الصور في القرآن الكريم · $TAFSIR", isRare = true),
    PLACE("amaaken", "مكانها على الخريطة", Place.WORD, "الأماكن في القرآن الكريم · $TAFSIR", isRare = true),
    MOKHTASAR("mokhtasar", "المختصر", Place.AYAH, "المختصر في تفسير القرآن الكريم · $TAFSIR"), MAQASED("maqased", "مقاصد السورة", Place.SURAH, "المختصر في تفسير القرآن الكريم · $TAFSIR"),
    MOYASSAR("moyassar", "الميسر", Place.AYAH), SERAJ("seraj", "غريب القرآن", Place.AYAH, isRare = true),
    SAADI("saadi", "السعدي", Place.AYAH, "تفسير السعدي، دار ابن الجوزي · $TAFSIR", "tafsir-saadi"),
    KATHEER("katheer", "ابن كثير", Place.AYAH, "تفسير ابن كثير، دار ابن الجوزي · $TAFSIR", "tafsir-katheer"),
    TABARY("tabary", "الطبري", Place.AYAH, "تفسير الطبري، تحقيق عبد الله التركي · $TAFSIR", "tafsir-tabary"),
    BAGHAWY("baghawy", "البغوي", Place.AYAH, "تفسير البغوي، دار طيبة · $TAFSIR", "tafsir-baghawy"),
    NOZOOL("nozool", "سبب النزول", Place.AYAH, "صحيح أسباب النزول، إبراهيم محمد العلي · $TAFSIR", "ayat-nozool", isRare = true),
    TAJWEED("tajweed", "التجويد", Place.AYAH, "أحكام التجويد في كلمات العزيز الحميد، أحمد الطويل · $TAFSIR", "tajweed-aya"),
    EERAB_AYAH("eerab-aya", "إعراب الآية", Place.AYAH, "إعراب القرآن الكريم · $TAFSIR", "eerab-word-aya"),
    EERAB_FULL("eerab-full", "إعراب مفصل", Place.AYAH, "النهج القويم في إعراب القرآن الكريم، روعة محمد ناجي، دار الكتب العلمية · $TAFSIR", "eerab-aya"),
    FAWAED("fawaed", "فوائد الصفحة", Place.PAGE, "مختصر الفوائد · $TAFSIR", "fawaed-page"),
    NAMES("names", "أسماء السورة", Place.SURAH, "أسماء سور القرآن وفضائلها · $TAFSIR", "asmaa-sowar"),
    MAKKI("nozool-sowar", "مكية أو مدنية", Place.SURAH, "المكي والمدني في القرآن الكريم، عبد الرزاق حسين أحمد · $TAFSIR", "nozool-sowar"),
    MAKKI_LATER("makki", "مكية أو مدنية", Place.SURAH, "المكي والمدني من السور والآيات، محمد بن عبد العزيز الفالح · $TAFSIR", "makiyu_madaniu_Falih"),
    COUNT("adad", "عدد آياتها", Place.SURAH, "البيان في عد آي القرآن، أبو عمرو الداني · $TAFSIR", "adad_ayat-sowar"),
    COUNT_LATER("adad-fn", "عدّ الآيات عند القراء", Place.SURAH, "حسن المدد في معرفة فن العدد، برهان الدين الجعبري · $TAFSIR", "adad_ayat-sowar_fn"),
    VIRTUES("fadael", "ما ورد في فضلها", Place.SURAH, "الأحاديث الواردة في فضائل سور القرآن الكريم، إبراهيم علي السيد علي عيسى، دار السلام · $TAFSIR", "fadael-sowar");

    val isBundled: Boolean get() = book != null && slug == null

    /** The address of a place at the source itself. */
    fun direct(surah: Int, ayah: Int, page: Int): String? = slug?.let { s ->
        when (place) {
            Place.WORD -> null
            Place.AYAH -> "aya/$s/$surah/$ayah"
            Place.PAGE -> "page/$s/$page"
            Place.SURAH -> "sura/$s/$surah"
        }
    }

    enum class Place { WORD, AYAH, PAGE, SURAH }

    /** The part of the address behind the name of the work. */
    fun path(surah: Int, ayah: Int, word: Int, page: Int): String = when (place) {
        Place.WORD -> "$surah/$ayah/$word"
        Place.AYAH -> "$surah/$ayah"
        Place.PAGE -> "page/$page"
        Place.SURAH -> "$surah"
    }

    /** The place as the server writes it in a packed file. */
    fun key(surah: Int, ayah: Int, word: Int, page: Int): String = if (place == Place.PAGE) "p$page" else path(surah, ayah, word, page).replace('/', ':')

    /** The packed file that holds a place of [surah]: one for each surah, or one for the whole book. */
    fun part(surah: Int): String = if (place == Place.PAGE || place == Place.SURAH) "all" else "$surah"
}

/** A translation of QuranEnc. */
data class QuranTranslation(val key: String, val title: String, val language: String, val version: String)

/** What the server offers. */
data class QuranWorks(val on: Set<String>, val translations: List<QuranTranslation>) {
    companion object {
        fun parse(json: String): QuranWorks = JSONObject(json).let { o ->
            val works = o.getJSONArray("works")
            val list = o.getJSONArray("translations")
            QuranWorks(
                List(works.length()) { works.getJSONObject(it).getString("work") }.toSet(),
                List(list.length()) { list.getJSONObject(it).let { t -> QuranTranslation(t.getString("key"), t.getString("title"), t.optString("language"), t.optString("version")) } },
            )
        }
    }
}

/** Reads and matches the answers. Pure. */
object QuranNotes {
    fun parse(json: String): QuranNote = JSONObject(json).let { QuranNote(it.getString("text"), it.optString("word"), it.getString("book"), it.optString("publisher"), it.optString("version")) }

    /** What «سورة» itself answers: the text, or null when the book has nothing here. A page comes as a list. */
    fun ofSource(json: String, work: QuranWork): QuranNote? = JSONObject(json).let { o ->
        // Without this field it is not an answer about the book, and the caller hears of it.
        val content = o.get("content")
        val text = if (content is JSONArray) List(content.length()) { content.optString(it) }.joinToString("\n") else (content as? String).orEmpty()
        if (text.isBlank()) null else QuranNote(text, "", work.book.orEmpty(), "", "")
    }

    fun toJson(n: QuranNote): String = JSONObject().put("text", n.text).put("word", n.word).put("book", n.book).put("publisher", n.publisher).put("version", n.version).toString()

    /** An answer about one word must carry that word: with another one it is not shown, and the neighbour is never guessed. */
    fun isAbout(note: QuranNote, word: String): Boolean = note.word.isNotBlank() && WordKeys.same(note.word, word)
}

/** The answer to a question for a packed file. */
class PackAnswer(val status: Int, val body: ByteArray, val tag: String?)

/** One book for one surah: a head, then a line for each text with its place in front. Only the wanted lines are read into memory. */
class QuranPack private constructor(private val file: File, private val book: String, private val publisher: String, val complete: Boolean, val none: Set<String>) {
    /** The texts whose place is wanted, by their place. */
    fun find(wanted: (String) -> Boolean): Map<String, QuranNote> = buildMap {
        lines(file) { all ->
            for (line in all.drop(1)) {
                if (!line.startsWith(PLACE)) continue
                val place = line.substring(PLACE.length, line.indexOf('"', PLACE.length))
                if (wanted(place)) JSONObject(line).let { put(place, QuranNote(it.getString("t"), it.optString("w"), book, publisher, it.optString("v"))) }
            }
        }
    }

    /** Reads to the end: a file that was cut off throws. */
    fun readAll() = lines(file) { all -> all.forEach { _ -> } }

    companion object {
        private const val PLACE = "{\"p\":\""

        fun open(file: File): QuranPack = lines(file) { all ->
            val head = JSONObject(all.firstOrNull() ?: throw IOException("empty"))
            val none = head.getJSONArray("none")
            QuranPack(file, head.getString("book"), head.optString("publisher"), head.getBoolean("complete"), List(none.length()) { none.getString(it) }.toSet())
        }

        private fun <T> lines(file: File, use: (Sequence<String>) -> T): T = GZIPInputStream(file.inputStream().buffered()).bufferedReader().useLines(use)
    }
}

/**
 * Brings the long books from «سورة» (surahapp.com) itself, as the owner decided on 1 January 2027, and from our own server when it does not
 * answer; the books and translations of QuranEnc come from our server. What was opened is kept on the phone. A source that does not
 * answer is said, and never replaced by another text.
 */
class QuranTextsClient(private val folder: File, private val base: String = ContentApiConfig.BASE_URL,
    private val fetchPack: (String, String?) -> PackAnswer = ::packOverHttps, private val fetch: (String) -> Pair<Int, String> = ::overHttps,
) {
    suspend fun note(work: QuranWork, surah: Int, ayah: Int, word: Int, page: Int): NoteAnswer {
        packed(work, surah, work.key(surah, ayah, word, page))?.let { return it }
        return ask(work.id, work.path(surah, ayah, word, page), work.direct(surah, ayah, page)?.let { at -> { direct(work, at) } })
    }

    /** The source itself. Its 404 with an error of its own means that the book has nothing here. */
    private fun direct(work: QuranWork, at: String): NoteAnswer {
        val (status, body) = fetch("$SOURCE/$at")
        return when {
            status == 200 -> QuranNotes.ofSource(body, work)?.let { NoteAnswer.Found(it) } ?: NoteAnswer.Nothing
            status == 404 && JSONObject(body).has("error") -> NoteAnswer.Nothing
            else -> NoteAnswer.Silent
        }
    }

    private fun packFile(work: QuranWork, surah: Int) = File(File(folder, "packs"), "${work.id}-${work.part(surah)}.gz")

    private fun readPack(work: QuranWork, surah: Int): QuranPack? = packFile(work, surah).takeIf { it.isFile }?.let { file ->
        // A damaged file is of no use: the next visit brings it again.
        try { QuranPack.open(file) } catch (_: IOException) { file.delete(); null } catch (_: org.json.JSONException) { file.delete(); null }
    }

    private suspend fun packed(work: QuranWork, surah: Int, key: String): NoteAnswer? = withContext(Dispatchers.IO) {
        val pack = readPack(work, surah) ?: return@withContext null
        pack.find { it == key }[key]?.let { NoteAnswer.Found(it) } ?: NoteAnswer.Nothing.takeIf { pack.complete || key in pack.none }
    }

    /**
     * Brings all that the server keeps of a book for this surah, in one file. What is complete is asked again after a month, the rest
     * after a few hours. False when the server did not answer.
     */
    suspend fun bringPack(work: QuranWork, surah: Int): Boolean = withContext(Dispatchers.IO) {
        val file = packFile(work, surah)
        val old = readPack(work, surah)
        val age = System.currentTimeMillis() - file.lastModified()
        if (old != null && age in 0..(if (old.complete) PACK_KEPT_MS else PACK_GROWS_MS)) return@withContext true
        val tag = File(file.path + ".tag")
        try {
            val got = fetchPack("$base/quran-pack/${work.id}/${work.part(surah)}", if (old != null && tag.isFile) tag.readText() else null)
            when (got.status) {
                304 -> { file.setLastModified(System.currentTimeMillis()); true }
                // The dashboard has this book off.
                404 -> true
                200 -> {
                    file.parentFile?.mkdirs()
                    val next = File(file.path + ".next")
                    next.writeBytes(got.body)
                    QuranPack.open(next).readAll()
                    tag.delete()
                    val isThere = next.renameTo(file)
                    if (isThere && got.tag != null) tag.writeText(got.tag)
                    isThere
                }
                else -> false
            }
        } catch (_: IOException) {
            false
        } catch (_: org.json.JSONException) {
            false
        }
    }

    suspend fun translation(key: String, surah: Int, ayah: Int): NoteAnswer = ask("tr-$key", "$surah/$ayah")

    /** The books and translations that the dashboard has on. The last list is kept for the time without internet. */
    suspend fun works(): QuranWorks? = withContext(Dispatchers.IO) {
        val kept = File(folder, "works.json")
        val fresh = try {
            fetch("$base/quran-works").takeIf { it.first == 200 }?.let { (_, body) -> QuranWorks.parse(body).also { kept.parentFile?.mkdirs(); kept.writeText(body) } }
        } catch (_: IOException) { null } catch (_: org.json.JSONException) { null }
        fresh ?: runCatching { QuranWorks.parse(kept.readText()) }.getOrNull()
    }

    /** The picture of a word, through our own server. Null when it does not come. */
    suspend fun picture(path: String): File? = withContext(Dispatchers.IO) {
        if (!PICTURE.matches(path)) return@withContext null
        val kept = File(File(folder, "pictures"), path.substringAfter("quran-image/").replace('/', '-'))
        if (kept.isFile) return@withContext kept
        try {
            val c = URL(base.removeSuffix("/api/v1") + path).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.setRequestProperty("User-Agent", "wadhakkir")
                if (c.responseCode != 200) return@withContext null
                kept.parentFile?.mkdirs()
                c.inputStream.use { from -> kept.outputStream().use { from.copyTo(it) } }
                kept
            } finally {
                c.disconnect()
            }
        } catch (_: IOException) {
            kept.delete()
            null
        }
    }

    private fun fileOf(work: String, path: String) = File(File(folder, work), path.replace('/', '-') + ".json")

    /** What the phone has. */
    private suspend fun kept(work: String, path: String): QuranNote? = withContext(Dispatchers.IO) {
        runCatching { fileOf(work, path).takeIf { it.isFile }?.let { QuranNotes.parse(it.readText()) } }.getOrNull()
    }

    private suspend fun ask(work: String, path: String, source: (() -> NoteAnswer)? = null): NoteAnswer = withContext(Dispatchers.IO) {
        kept(work, path)?.let { return@withContext NoteAnswer.Found(it) }
        val kept = fileOf(work, path)
        // «Nothing here» is kept for a while too, so that a phone without internet does not take it for a failure.
        val none = File(kept.path + ".none")
        if (System.currentTimeMillis() - none.lastModified() in 0..NOTHING_KEPT_MS) return@withContext NoteAnswer.Nothing
        fun attempt(ask: () -> NoteAnswer): NoteAnswer = try { ask() } catch (_: IOException) { NoteAnswer.Silent } catch (_: org.json.JSONException) { NoteAnswer.Silent }
        val answer = source?.let { attempt(it) }?.takeIf { it != NoteAnswer.Silent } ?: attempt { ours(work, path) }
        when (answer) {
            is NoteAnswer.Found -> { kept.parentFile?.mkdirs(); kept.writeText(QuranNotes.toJson(answer.note)) }
            NoteAnswer.Nothing -> { none.parentFile?.mkdirs(); none.writeText("") }
            NoteAnswer.Silent -> Unit
        }
        answer
    }

    private fun ours(work: String, path: String): NoteAnswer {
        val (status, body) = fetch("$base/quran-text/$work/$path")
        return when {
            status == 200 -> NoteAnswer.Found(QuranNotes.parse(body))
            // Only our server's own answer means that the book has nothing here; any other «not found» is a failure to load.
            status == 404 && NOTHING in body -> NoteAnswer.Nothing
            else -> NoteAnswer.Silent
        }
    }

    companion object {
        /** The public address of «سورة». It allows 60 questions a minute, so the box asks only for what is open. */
        private const val SOURCE = "https://dev.surahapp.com/api/v1"
        private const val NOTHING = "nothing_here"
        private const val NOTHING_KEPT_MS = 30L * 86_400_000L
        private const val PACK_KEPT_MS = 30L * 86_400_000L
        private const val PACK_GROWS_MS = 6L * 3_600_000L
        private val PICTURE = Regex("/api/v1/quran-image/\\d+/\\d+/\\d+")

        private fun packOverHttps(address: String, tag: String?): PackAnswer {
            val c = URL(address).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 60_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "wadhakkir")
                tag?.let { c.setRequestProperty("If-None-Match", it) }
                val status = c.responseCode
                return PackAnswer(status, if (status == 200) c.inputStream.use { it.readBytes() } else ByteArray(0), c.getHeaderField("ETag"))
            } finally {
                c.disconnect()
            }
        }

        private fun overHttps(address: String): Pair<Int, String> {
            val c = URL(address).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "wadhakkir")
                val status = c.responseCode
                return status to (if (status == 200) c.inputStream else c.errorStream)?.use { it.readBytes() }?.toString(Charsets.UTF_8).orEmpty()
            } finally {
                c.disconnect()
            }
        }
    }
}
