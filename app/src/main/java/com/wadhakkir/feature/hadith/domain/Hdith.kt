package com.wadhakkir.feature.hadith.domain

import com.wadhakkir.core.time.WaDates
import org.json.JSONArray
import org.json.JSONObject

/** One row of a search in the hadith encyclopedia. [siteNumber] is null for the heading of a chapter. */
data class HadithHit(val id: Long, val bookId: Int, val book: String, val siteNumber: String?, val knownNumber: String?, val text: String) {
    /** «صحيح» is written only for a numbered hadith of al-Bukhari or Muslim, never for a chapter heading or another book. */
    val isSahih: Boolean get() = siteNumber != null && HdithBooks.isSahih(bookId)
    val reference: String get() = HdithBooks.reference(bookId, book, knownNumber, siteNumber)
}

/** A scholar's own words about one hadith. */
data class Grading(val scholar: String, val statement: String)

data class HadithDetail(
    val id: Long, val bookId: Int, val book: String, val siteNumber: String?, val knownNumber: String?,
    val text: String, val narrators: List<String>, val gradings: List<Grading>,
) {
    val isSahih: Boolean get() = siteNumber != null && HdithBooks.isSahih(bookId)
    val reference: String get() = HdithBooks.reference(bookId, book, knownNumber, siteNumber)

    /** What is copied and shared about the grade: never an opinion of the app. */
    val gradeAr: String get() = when {
        isSahih -> HadithLibrary.SAHIH
        gradings.isEmpty() -> NO_GRADING
        else -> gradings.joinToString("\n") { "${it.scholar}: ${it.statement}" }
    }

    companion object {
        const val NO_GRADING = "لم نجد حكمًا لعالم على هذا الحديث"
    }
}

/** One verdict of الدرر السنية, exactly as it came. */
data class Verdict(val text: String, val narrator: String?, val scholar: String, val book: String, val page: String?, val verdict: String)

object HdithBooks {
    const val BUKHARI = 1
    const val MUSLIM = 2

    /** Abu Dawud, al-Tirmidhi, al-Nasa'i and Ibn Majah: like the two Sahihs, their text starts with both numbers. */
    private val SUNAN = 3..6

    fun isSahih(bookId: Int): Boolean = bookId == BUKHARI || bookId == MUSLIM

    /**
     * The trap of this source: `number` is the site's own count. The well-known number stands beside it at the start of the
     * text, after it in al-Bukhari («5798 6021 -») and before it in Muslim («2588 6689 -»). Null when the text does not show
     * both: a wrong number is worse than none.
     */
    fun knownNumber(bookId: Int, siteNumber: String?, text: String): String? {
        val site = siteNumber?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: return null
        val after = Regex("(?<!\\d)$site\\s+(\\d+)\\s*[-–/]")
        val before = Regex("(?<!\\d)(\\d+)\\s+$site\\s*[-–/]")
        return when (bookId) {
            BUKHARI -> after.find(text)
            MUSLIM -> before.find(text)
            in SUNAN -> after.find(text) ?: before.find(text)
            else -> null
        }?.groupValues?.get(1)
    }

    /** «صحيح البخاري، رقم ٦٠٢١». For a book whose usual number is not known, the number is named as the site's own. */
    fun reference(bookId: Int, book: String, known: String?, site: String?): String = when {
        known != null -> "$book، رقم ${WaDates.digits(known)}"
        site == null || isSahih(bookId) || bookId in SUNAN -> book
        else -> "$book، رقمه في hdith.com: ${WaDates.digits(site)}"
    }

    private val SPACE_BEFORE_MARK = Regex("\\s+([،؛:.؟!])")
    private val SPACES = Regex("\\s+")

    /**
     * The text without its numbers and without the heading of the chapter before them. Not one word of the hadith changes: only
     * the site's space before a comma goes.
     */
    fun clean(text: String, siteNumber: String?): String {
        val site = siteNumber?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val head = site?.let { Regex("(?:(?<!\\d)\\d+\\s+)?(?<!\\d)$it(?:\\s+\\d+)?\\s*(?:/\\s*\\d+\\s*)?[-–]?\\s+(?=\\D)").find(text) }
        val body = if (head != null && head.range.first < 600) text.substring(head.range.last + 1) else text
        return SPACE_BEFORE_MARK.replace(SPACES.replace(body, " "), "$1").trim()
    }
}

/** Reads the answers of hdith.com. Pure, so it is tested with real answers. */
object HdithJson {
    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).trim().ifEmpty { null }
    private fun JSONArray?.rows(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }

    fun search(raw: String): List<HadithHit> = JSONObject(raw).getJSONArray("data").rows().map { o ->
        val book = o.getJSONObject("book")
        val id = book.getInt("id")
        val number = o.text("number")
        val excerpt = o.getString("excerpt")
        HadithHit(o.getLong("id"), id, book.getString("title"), number, HdithBooks.knownNumber(id, number, excerpt), HdithBooks.clean(excerpt, number))
    }

    fun detail(raw: String): HadithDetail {
        val o = JSONObject(raw).let { it.optJSONObject("data") ?: it }
        val book = o.getJSONObject("book")
        val bookId = book.getInt("id")
        val number = o.text("number")
        val text = o.getString("text")
        // The site lists each chain from the Companion on; the first one is enough to say who narrated it.
        val chain = o.optJSONArray("chains").rows().firstOrNull()
        return HadithDetail(
            id = o.getLong("id"), bookId = bookId, book = book.getString("title"), siteNumber = number,
            knownNumber = HdithBooks.knownNumber(bookId, number, text), text = HdithBooks.clean(text, number),
            narrators = chain?.optJSONArray("narrators").rows().mapNotNull { it.text("name") },
            gradings = o.optJSONArray("gradings").rows().mapNotNull { g ->
                val scholar = g.optJSONObject("scholar")?.text("name") ?: return@mapNotNull null
                g.text("statement")?.let { Grading(scholar, it) }
            },
        )
    }

    fun verdicts(raw: String): List<Verdict> = JSONObject(raw).getJSONArray("data").rows().mapNotNull { o ->
        Verdict(
            text = o.text("text").orEmpty(), narrator = o.text("narrator"), scholar = o.text("scholar") ?: return@mapNotNull null,
            book = o.text("book").orEmpty(), page = o.text("page_or_number"), verdict = o.text("verdict") ?: return@mapNotNull null,
        )
    }
}
