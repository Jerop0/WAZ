package com.wadhakkir.feature.azkar.data

import android.content.Context
import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.BenefitVerification
import org.json.JSONArray
import org.json.JSONObject

/**
 * One supplication with its source-stated repeat count. Text is verbatim from حصن المسلم; [ref] is its
 * number in the book (1–267), [countNote] explains counts stated inside a composite dhikr.
 */
data class AzkarItem(val text: String, val count: Int, val ref: Int? = null, val countNote: String? = null)

/** Ayat inside a dhikr; [fromWord] until [toWord] for a part of them, counted over all their words in the Quran file. */
data class QuranPassage(val surah: Int, val from: Int, val to: Int, val fromWord: Int? = null, val toWord: Int? = null)

/** A named section of adhkar: one of the five daily sections, or a chapter of the full book ([hisnId]). */
data class AzkarSection(
    val id: String,
    val title: String,
    val note: String,
    val source: String,
    val items: List<AzkarItem>,
    val hisnId: Int? = null,
    /** When this chapter is said (owner's research guide); explanation, never text of the book. */
    val occasion: String? = null,
    /** «المعنى والفائدة» of the chapter (owner's research guide); never a promised reward. */
    val meaning: String? = null,
    val meaningSource: String? = null,
)

/**
 * Provenance shown under a dhikr that has no verified virtue/grading record. Text the book marks as
 * prophetic speech is wrapped in (( )); a dhikr made only of Quran (﴿ ﴾) has no hadith grade to verify.
 */
object AzkarProvenance {
    const val GRADE_UNVERIFIED = "لم يتم التحقق من الدرجة"
    const val QURAN_ONLY = "نص قرآني — لم تُطابق أرقام الآيات بعد"
    const val MEANING_LABEL = "المعنى"
    const val MEANING_NOTE = "«المعنى» شرح مبسّط للألفاظ كتبه فريق التطبيق، لم يُراجَع علميًا بعد، وليس من نص الكتاب."

    private fun isQuranOnly(text: String): Boolean = !text.contains("((") && text.contains('﴿')

    /** Status of a dhikr without a verified record. Quran has no hadith grade: it shows its ayat. */
    fun pendingLabel(text: String, ayat: List<String> = emptyList()): String = when {
        !isQuranOnly(text) -> GRADE_UNVERIFIED
        ayat.isEmpty() -> QURAN_ONLY
        else -> "نص قرآني (${ayat.joinToString("، ")})"
    }

    /** Provenance of the bundled text (docs/HISN_AL_MUSLIM_AUDIT.md): honest, shown under every section. */
    const val EDITION_NOTE = "لم تكتمل بعد مقابلة النص كلمةً كلمةً بالطبعة المرجعية."

    /** Route id of the virtual «المفضلة» section (starred adhkar, by their Hisn number). */
    const val FAVORITES_ID = "favorites"

    /** The book chapter whose explanation a daily section shares (its items come from that chapter). */
    val DAILY_CHAPTER: Map<String, Int> = mapOf(
        "morning" to 27, "evening" to 27, "sleep" to 28, "mosque_enter" to 13, "mosque_exit" to 14,
    )
}

/**
 * An editorial explanation of one dhikr. [textHash] ties it to the exact text it explains: when the text
 * changes, the explanation is no longer shown. It never states a reward (see [AdhkarBenefit]).
 */
data class AdhkarMeaning(val ref: Int, val textHash: String, val meaningAr: String)

/** Pure parsing of the bundled adhkar JSON (shared by the app and its JVM tests). */
object AzkarJson {
    const val SOURCE = "حصن المسلم"

    fun parseMeanings(json: String): List<AdhkarMeaning> {
        val items = JSONObject(json).getJSONArray("items")
        return (0 until items.length()).map { i ->
            items.getJSONObject(i).let { AdhkarMeaning(it.getInt("ref"), it.getString("textHash"), it.getString("meaningAr")) }
        }
    }

    /** Hisn number -> the ayat quoted in it, in their order. */
    fun parsePassages(json: String): Map<Int, List<QuranPassage>> {
        val items = JSONObject(json).getJSONArray("items")
        return (0 until items.length()).associate { i ->
            val o = items.getJSONObject(i)
            val ayat = o.getJSONArray("ayat")
            o.getInt("ref") to (0 until ayat.length()).map { k ->
                val a = ayat.getJSONObject(k)
                fun word(key: String) = if (a.has(key)) a.getInt(key) else null
                QuranPassage(a.getInt("surah"), a.getInt("from"), a.getInt("to"), word("fromWord"), word("toWord"))
            }
        }
    }

    /** Hisn number -> the ayat quoted in it, e.g. «البقرة: 255». */
    fun parseQuranRefs(json: String): Map<Int, List<String>> {
        val items = JSONObject(json).getJSONArray("items")
        return (0 until items.length()).associate { i ->
            val o = items.getJSONObject(i)
            val ayat = o.getJSONArray("ayat")
            o.getInt("ref") to (0 until ayat.length()).map { ayat.getJSONObject(it).getString("labelAr") }
        }
    }

    fun textHash(text: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }

    fun parseSections(json: String): List<AzkarSection> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val itemsArr = o.getJSONArray("items")
            val items = (0 until itemsArr.length()).map { j ->
                val it = itemsArr.getJSONObject(j)
                AzkarItem(
                    text = it.getString("text"),
                    count = it.optInt("count", 1).coerceAtLeast(1),
                    ref = it.optInt("ref", 0).takeIf { r -> r > 0 },
                    countNote = it.optString("countNote").takeIf { n -> n.isNotBlank() && n != "null" },
                )
            }
            AzkarSection(
                id = o.getString("id"),
                title = o.getString("title"),
                note = o.optString("note"),
                source = o.optString("source").ifBlank { SOURCE },
                items = items,
                hisnId = o.optInt("hisnId", 0).takeIf { it > 0 },
                occasion = o.optString("occasionAr").takeIf { it.isNotBlank() && it != "null" },
                meaning = o.optString("meaningAr").takeIf { it.isNotBlank() && it != "null" },
                meaningSource = o.optString("meaningSource").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }
}

/**
 * Loads the bundled adhkar (`assets/adhkar/adhkar.json`, generated by
 * tools/build_adhkar_assets.py from حصن المسلم). Read-only, offline, verbatim — the app
 * never generates supplications or invents repeat counts.
 */
class AzkarRepository(context: Context) {
    private val appContext = context.applicationContext
    @Volatile private var cache: List<AzkarSection>? = null

    fun sections(): List<AzkarSection> {
        cache?.let { return it }
        val loaded = load("adhkar/adhkar.json")
        cache = loaded
        return loaded
    }

    @Volatile private var fullCache: List<AzkarSection>? = null

    /** Every chapter of حصن المسلم (132 chapters, 267 adhkar), in the book's order. */
    fun fullChapters(): List<AzkarSection> {
        fullCache?.let { return it }
        val loaded = load("adhkar/hisn_full.json").sortedBy { it.hisnId ?: Int.MAX_VALUE }
        fullCache = loaded
        return loaded
    }

    /** A daily section first (its counters and reminders are keyed by these ids), else a book chapter. */
    fun section(id: String): AzkarSection? =
        sections().firstOrNull { it.id == id } ?: fullChapters().firstOrNull { it.id == id }

    /** «المفضلة»: the starred adhkar in the book's order (null when there are none). */
    fun favoritesSection(refs: Set<Int>): AzkarSection? {
        val items = fullChapters().flatMap { it.items }.filter { it.ref != null && it.ref in refs }
        if (items.isEmpty()) return null
        return AzkarSection(id = AzkarProvenance.FAVORITES_ID, title = "المفضلة", note = "", source = AzkarJson.SOURCE, items = items)
    }

    /** The book chapters before and after [section] (null at either end, and for daily sections). */
    fun neighbours(section: AzkarSection): Pair<AzkarSection?, AzkarSection?> {
        val n = section.hisnId ?: return null to null
        val all = fullChapters()
        return all.firstOrNull { it.hisnId == n - 1 } to all.firstOrNull { it.hisnId == n + 1 }
    }

    /** The chapter explanation for [section]: its own, or for a daily section its book chapter's. */
    fun guideFor(section: AzkarSection): AzkarSection? =
        if (section.meaning != null) section
        else AzkarProvenance.DAILY_CHAPTER[section.id]?.let { n -> fullChapters().firstOrNull { it.hisnId == n } }

    private fun load(path: String): List<AzkarSection> = runCatching {
        AzkarJson.parseSections(appContext.assets.open(path).bufferedReader().use { it.readText() })
    }.onFailure { android.util.Log.e("AzkarRepository", "could not read $path: ${it.javaClass.simpleName}") }
        .getOrDefault(emptyList())

    /** Explanations by Hisn number, only where the bundled text is still the one that was explained. */
    val meaningsByRef: Map<Int, String> by lazy {
        val texts = fullChapters().flatMap { it.items }.associate { it.ref to it.text }
        read("adhkar/meanings.json", emptyList(), AzkarJson::parseMeanings)
            .filter { m -> texts[m.ref]?.let(AzkarJson::textHash) == m.textHash }
            .associate { it.ref to it.meaningAr }
    }

    val passages: Map<Int, List<QuranPassage>> by lazy { read("adhkar/quran_refs.json", emptyMap(), AzkarJson::parsePassages) }

    val quranRefs: Map<Int, List<String>> by lazy { read("adhkar/quran_refs.json", emptyMap(), AzkarJson::parseQuranRefs) }

    private fun <T> read(path: String, fallback: T, parse: (String) -> T): T = runCatching {
        parse(appContext.assets.open(path).bufferedReader().use { it.readText() })
    }.onFailure { android.util.Log.e("AzkarRepository", "could not read $path: ${it.javaClass.simpleName}") }
        .getOrDefault(fallback)

    /** Verified virtues by Hisn number, for the benefit block under each dhikr. */
    fun benefitsByRef(): Map<Int, AdhkarBenefit> = benefits()
        .filter { it.isPresentable }
        .mapNotNull { b -> b.adhkarId.removePrefix("hisn-").toIntOrNull()?.let { it to b } }
        .toMap()

    @Volatile private var benefitCache: List<AdhkarBenefit>? = null

    /**
     * Sourced adhkar virtues from `assets/adhkar/benefits.json`. Ships empty until each record is
     * reviewed against its source; malformed or unverified rows are never presented as virtues.
     */
    fun benefits(): List<AdhkarBenefit> {
        benefitCache?.let { return it }
        val loaded = runCatching {
            val json = appContext.assets.open("adhkar/benefits.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                fun opt(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }
                AdhkarBenefit(
                    id = opt("id") ?: return@mapNotNull null,
                    adhkarId = opt("adhkarId") ?: return@mapNotNull null,
                    sectionId = opt("sectionId") ?: return@mapNotNull null,
                    benefitAr = opt("benefitAr") ?: return@mapNotNull null,
                    sourceAr = opt("sourceAr") ?: return@mapNotNull null,
                    hadithId = opt("hadithId"),
                    narratorAr = opt("narratorAr"),
                    collectionAr = opt("collectionAr"),
                    hadithNumber = opt("hadithNumber"),
                    gradingAr = opt("gradingAr"),
                    graderAr = opt("graderAr"),
                    verification = if (opt("verification") == "VERIFIED") BenefitVerification.VERIFIED else BenefitVerification.UNVERIFIED,
                )
            }
        }.getOrDefault(emptyList())
        benefitCache = loaded
        return loaded
    }
}
