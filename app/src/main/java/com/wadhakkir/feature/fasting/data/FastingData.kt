package com.wadhakkir.feature.fasting.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.feature.fasting.domain.FastingAnswers
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.FastingDay
import com.wadhakkir.feature.fasting.domain.FastingSettings
import com.wadhakkir.feature.fasting.domain.HijriDay
import com.wadhakkir.feature.fasting.domain.OccasionGroup
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.time.LocalDate

private val Context.fastingStore: DataStore<Preferences> by preferencesDataStore(name = "fasting_prefs", corruptionHandler = startAgain("fasting_prefs"))

/** The three fasting settings and the user's own answers ("I intend to fast" / "not now"). */
class FastingPrefs(context: Context) {
    private val store = context.applicationContext.fastingStore

    private object K {
        val ENABLED = booleanPreferencesKey("enabled")
        val GROUPS = stringSetPreferencesKey("groups")
        val BEFORE_FAJR = booleanPreferencesKey("before_fajr")
        val INTENDED = stringSetPreferencesKey("intended")
        val DECLINED = stringSetPreferencesKey("declined")
        val REMINDED = stringSetPreferencesKey("reminded")
        val ASK_DAY = longPreferencesKey("ask_day")
        val ASK_AT = longPreferencesKey("ask_at")
    }

    val settings: Flow<FastingSettings> = store.data.map { p ->
        FastingSettings(
            enabled = p[K.ENABLED] ?: false, // only for who turns it on
            groups = p[K.GROUPS]?.mapNotNull { n -> OccasionGroup.entries.firstOrNull { it.name == n } }?.toSet() ?: OccasionGroup.entries.toSet(),
            beforeFajr = p[K.BEFORE_FAJR] ?: false,
        )
    }

    val answers: Flow<FastingAnswers> = store.data.map { p ->
        FastingAnswers(days(p[K.INTENDED]), days(p[K.DECLINED]), p[K.ASK_DAY], p[K.ASK_AT], days(p[K.REMINDED]))
    }

    suspend fun setEnabled(on: Boolean) {
        store.edit { p ->
            p[K.ENABLED] = on
            if (!on) { p.remove(K.ASK_DAY); p.remove(K.ASK_AT) }
        }
    }

    /** «ذكّرني مساء قبلها» for one day. Days that have passed are dropped. */
    suspend fun remindEve(day: Long, on: Boolean, today: Long) {
        store.edit { p ->
            val kept = days(p[K.REMINDED]).filter { it >= today }.toSet()
            p[K.REMINDED] = (if (on) kept + day else kept - day).map { it.toString() }.toSet()
        }
    }

    /** Takes back an answer: the day is open again. */
    suspend fun forget(day: Long) {
        store.edit { p -> listOf(K.INTENDED, K.DECLINED).forEach { k -> p[k]?.let { p[k] = it - day.toString() } } }
    }

    suspend fun remind(day: Long, atMs: Long) {
        store.edit { p ->
            p[K.ASK_DAY] = day
            p[K.ASK_AT] = atMs
        }
    }
    suspend fun setBeforeFajr(on: Boolean) { store.edit { it[K.BEFORE_FAJR] = on } }
    suspend fun setGroup(group: OccasionGroup, on: Boolean) {
        store.edit { p ->
            val current = p[K.GROUPS] ?: OccasionGroup.entries.map { it.name }.toSet()
            p[K.GROUPS] = if (on) current + group.name else current - group.name
        }
    }

    /** Records the answer for [epochDay]; one answer replaces the other. Old answers are pruned. */
    suspend fun answer(epochDay: Long, intend: Boolean, today: Long) {
        store.edit { p ->
            fun keep(set: Set<String>?) = set.orEmpty().filter { (it.toLongOrNull() ?: 0L) >= today - 7 }.toSet()
            val day = epochDay.toString()
            if (p[K.ASK_DAY] == epochDay) { p.remove(K.ASK_DAY); p.remove(K.ASK_AT) }
            p[K.REMINDED]?.let { p[K.REMINDED] = it - day }
            val intended = keep(p[K.INTENDED]) - day
            val declined = keep(p[K.DECLINED]) - day
            p[K.INTENDED] = if (intend) intended + day else intended
            p[K.DECLINED] = if (intend) declined else declined + day
        }
    }

    private fun days(set: Set<String>?): Set<Long> = set.orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
}

/** Sourced narrations of assets/fasting/sources.json. */
data class FastingSource(
    val id: String,
    val topic: String,
    val quoteAr: String,
    val collectionAr: String,
    val number: String,
    val narratorAr: String,
    val gradeAr: String,
    val graderAr: String,
) {
    val citationAr: String get() = "$collectionAr ($number)، عن $narratorAr — $gradeAr، $graderAr"
}

object FastingSources {
    const val ASSET = "fasting/sources.json"

    fun parse(json: String): List<FastingSource> {
        val rows = JSONObject(json).getJSONArray("records")
        return (0 until rows.length()).map { i ->
            val o = rows.getJSONObject(i)
            FastingSource(
                o.getString("id"), o.getString("topic"), o.getString("quoteAr"), o.getString("collectionAr"), o.getString("number"),
                o.getString("narratorAr"), o.getString("gradeAr"), o.getString("graderAr"),
            )
        }
    }
}

/** One meaning or one rule of fasting: a short explanation written for the app, and its evidence. */
data class FastingLesson(val titleAr: String, val textAr: String, val evidenceAr: String, val citationAr: String, val quran: Boolean)

/** assets/fasting/guide.json, built by tools/build_fasting_guide.py from the bundled Quran text, Bukhari and Muslim. */
data class FastingGuide(val secrets: List<FastingLesson>, val rules: List<FastingLesson>, val noteAr: String) {
    companion object {
        const val ASSET = "fasting/guide.json"
        val EMPTY = FastingGuide(emptyList(), emptyList(), "")

        fun parse(json: String): FastingGuide {
            val root = JSONObject(json)
            require(root.getInt("schemaVersion") == 1)
            fun lessons(key: String): List<FastingLesson> {
                val rows = root.getJSONArray(key)
                return List(rows.length()) { i ->
                    val row = rows.getJSONObject(i)
                    val evidence = row.getJSONObject("evidence")
                    FastingLesson(
                        row.getString("titleAr"), row.getString("textAr"), evidence.getString("textAr"),
                        evidence.getString("citationAr"), quran = evidence.getString("type") == "quran",
                    )
                }
            }
            return FastingGuide(lessons("secrets"), lessons("rules"), root.getString("noteAr"))
        }
    }
}

/** Joins the user's Hijri adjustment and the region's Ramadan dates to the pure calendar. */
class FastingRepository(
    context: Context,
    val prefs: FastingPrefs,
    private val ramadan: RamadanRepository,
    private val hijriAdjustment: suspend () -> Int,
) {
    private val appContext = context.applicationContext

    val sources: List<FastingSource> by lazy {
        runCatching { FastingSources.parse(appContext.assets.open(FastingSources.ASSET).bufferedReader().use { it.readText() }) }
            .getOrDefault(emptyList())
    }

    val guide: FastingGuide by lazy {
        runCatching { FastingGuide.parse(appContext.assets.open(FastingGuide.ASSET).bufferedReader().use { it.readText() }) }
            .getOrDefault(FastingGuide.EMPTY)
    }

    fun source(id: String): FastingSource? = sources.firstOrNull { it.id == id }

    suspend fun dayOf(date: LocalDate): FastingDay = calendar()(date)

    suspend fun calendar(): (LocalDate) -> FastingDay {
        val adjustment = hijriAdjustment()
        val seasons = ramadan.dates.value.region(ramadan.regionId.value)?.seasons.orEmpty()
        return { date ->
            val h = HijriDates.from(date, adjustment)
            FastingCalendar.day(date, HijriDay(h.year, h.month, h.day), seasons)
        }
    }

    /** A Hijri month after the user's correction, each day with what the calendar says of it. */
    suspend fun month(year: Int, month: Int): Pair<com.wadhakkir.core.time.HijriMonth, List<FastingDay>> {
        val of = calendar()
        return HijriDates.month(year, month, hijriAdjustment()).let { m -> m to m.days.map { of(it.gregorian) } }
    }

    suspend fun hijriToday(): com.wadhakkir.core.time.HijriDate = HijriDates.from(LocalDate.now(), hijriAdjustment())

    suspend fun settings(): FastingSettings = prefs.settings.first()
    suspend fun answers(): FastingAnswers = prefs.answers.first()
}
