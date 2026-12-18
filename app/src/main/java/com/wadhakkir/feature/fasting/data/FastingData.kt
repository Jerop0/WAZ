package com.wadhakkir.feature.fasting.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

private val Context.fastingStore: DataStore<Preferences> by preferencesDataStore(name = "fasting_prefs")

/** The three fasting settings and the user's own answers ("I intend to fast" / "not now"). */
class FastingPrefs(context: Context) {
    private val store = context.applicationContext.fastingStore

    private object K {
        val ENABLED = booleanPreferencesKey("enabled")
        val GROUPS = stringSetPreferencesKey("groups")
        val BEFORE_FAJR = booleanPreferencesKey("before_fajr")
        val INTENDED = stringSetPreferencesKey("intended")
        val DECLINED = stringSetPreferencesKey("declined")
        val ASK_DAY = longPreferencesKey("ask_day")
        val ASK_AT = longPreferencesKey("ask_at")
    }

    val settings: Flow<FastingSettings> = store.data.map { p ->
        FastingSettings(
            enabled = p[K.ENABLED] ?: true,
            groups = p[K.GROUPS]?.mapNotNull { n -> OccasionGroup.entries.firstOrNull { it.name == n } }?.toSet() ?: OccasionGroup.entries.toSet(),
            beforeFajr = p[K.BEFORE_FAJR] ?: false,
        )
    }

    val answers: Flow<FastingAnswers> = store.data.map { p ->
        FastingAnswers(days(p[K.INTENDED]), days(p[K.DECLINED]), p[K.ASK_DAY], p[K.ASK_AT])
    }

    suspend fun setEnabled(on: Boolean) {
        store.edit { p ->
            p[K.ENABLED] = on
            if (!on) { p.remove(K.ASK_DAY); p.remove(K.ASK_AT) }
        }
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

    suspend fun settings(): FastingSettings = prefs.settings.first()
    suspend fun answers(): FastingAnswers = prefs.answers.first()
}
