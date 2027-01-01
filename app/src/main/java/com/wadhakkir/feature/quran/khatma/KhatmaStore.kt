package com.wadhakkir.feature.quran.khatma

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import androidx.room.Dao
import androidx.room.Query
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.khatmaStore: DataStore<Preferences> by preferencesDataStore(name = "khatma_prefs", corruptionHandler = startAgain("khatma_prefs"))

class KhatmaPrefs(context: Context) {
    private val store = context.applicationContext.khatmaStore

    private object K {
        val KIND = stringPreferencesKey("kind")
        val DAYS = intPreferencesKey("days")
        val SITTINGS = intPreferencesKey("sittings")
        val REACHED = intPreferencesKey("reached")
        val PART_DAY = longPreferencesKey("part_day")
        val PART_FROM = intPreferencesKey("part_from")
        val PART_TO = intPreferencesKey("part_to")
        val FINISHED = intPreferencesKey("finished")
        val READ_DAY = longPreferencesKey("read_day")
        val READ_PAGES = stringPreferencesKey("read_pages")
        val REMINDER = intPreferencesKey("reminder_minute")
    }

    val state: Flow<KhatmaState> = store.data.map(::read).distinctUntilChanged()

    suspend fun update(change: (KhatmaState) -> KhatmaState) {
        store.edit { p ->
            val s = change(read(p))
            p[K.KIND] = s.kind.name; p[K.DAYS] = s.days; p[K.SITTINGS] = s.sittings; p[K.REACHED] = s.reached
            p[K.PART_DAY] = s.partDay; p[K.PART_FROM] = s.partFrom; p[K.PART_TO] = s.partTo; p[K.FINISHED] = s.finished
            p[K.READ_DAY] = s.readDay; p[K.READ_PAGES] = s.readPages.joinToString(",")
            val minute = s.reminderMinute
            if (minute != null) { p[K.REMINDER] = minute } else { p.remove(K.REMINDER) }
        }
    }

    private fun read(p: Preferences) = KhatmaState(
        kind = KhatmaKind.entries.firstOrNull { it.name == p[K.KIND] } ?: KhatmaKind.FREE,
        days = p[K.DAYS] ?: 30, sittings = p[K.SITTINGS] ?: 1, reached = p[K.REACHED] ?: 0,
        partDay = p[K.PART_DAY] ?: 0, partFrom = p[K.PART_FROM] ?: 0, partTo = p[K.PART_TO] ?: 0, finished = p[K.FINISHED] ?: 0,
        readDay = p[K.READ_DAY] ?: 0, readPages = p[K.READ_PAGES].orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet(),
        reminderMinute = p[K.REMINDER],
    )
}

/** Sums over the table of the daily plan, which keeps its one row for each day. */
@Dao
interface QuranTotalsDao {
    @Query("SELECT COALESCE(SUM(pagesRead), 0) FROM daily_quran")
    fun observePagesRead(): Flow<Int>
}

data class QuranDeeds(val pages: Int = 0, val khatmas: Int = 0, val memorised: Int = 0)

/**
 * The plan and the daily wird are one thing: a plan writes the target of the day into [DailyQuranRepository], and every page
 * read counts there, so «ورد اليوم» and «زادي اليوم» see it. Free reading leaves the user's own target as it is.
 */
class KhatmaRepository(
    private val prefs: KhatmaPrefs,
    private val daily: DailyQuranRepository,
    totals: QuranTotalsDao,
    memorised: Flow<Set<Int>>,
    private val index: () -> MadinahPageIndex,
    private val onReminder: () -> Unit = {},
) {
    private val lock = Mutex()
    val state: Flow<KhatmaState> = prefs.state
    val deeds: Flow<QuranDeeds> = combine(totals.observePagesRead(), prefs.state, memorised) { pages, s, m -> QuranDeeds(pages, s.finished, m.size) }

    /** Call when the القرآن tab, اليوم or the Mushaf opens. */
    suspend fun startDay(day: Long) = lock.withLock {
        val s = prefs.state.first()
        val now = KhatmaPlan.onDay(s, day, index())
        if (now != s) { prefs.update { now }; target(now, day) }
    }

    suspend fun choose(kind: KhatmaKind, days: Int, sittings: Int, fromPage: Int, day: Long) = lock.withLock {
        val now = KhatmaPlan.choose(prefs.state.first(), kind, days, sittings, fromPage, day, index())
        prefs.update { now }
        target(now, day)
        onReminder()
    }

    suspend fun goOn(day: Long) = lock.withLock {
        val now = KhatmaPlan.goOn(prefs.state.first(), index())
        prefs.update { now }
        target(now, day)
    }

    /** The user stayed on [page] for [KhatmaRepository.SECONDS]. */
    suspend fun read(page: Int, day: Long, inKhatma: Boolean = false): KhatmaPlan.Read = lock.withLock {
        val r = KhatmaPlan.read(prefs.state.first(), page, day, index(), inKhatma)
        val fresh = prefs.state.first().partDay != r.state.partDay
        prefs.update { r.state }
        if (fresh) target(r.state, day)
        if (r.counted) daily.addPages(day, 1)
        if (r.partJustDone) onReminder()
        r
    }

    suspend fun setReminder(minute: Int?) = lock.withLock {
        prefs.update { it.copy(reminderMinute = minute) }
        onReminder()
    }

    /** Pages read before the part of today began (another part, or a visit elsewhere) stay counted, so the target grows with them. */
    private suspend fun target(s: KhatmaState, day: Long) {
        if (!s.planned) return
        val row = daily.observeToday(day).first()
        val left = (s.partTo - s.reached).coerceAtLeast(0)
        val wanted = (row?.pagesRead ?: 0) + left
        if (row?.targetPages != wanted) daily.setTargets(day, wanted, row?.targetAyahs ?: 0)
    }

    companion object {
        /** Shorter than this is turning pages, not reading. */
        const val SECONDS = 10
    }
}
