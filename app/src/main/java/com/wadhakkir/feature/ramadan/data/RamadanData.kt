package com.wadhakkir.feature.ramadan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import com.wadhakkir.feature.content.sync.ContentApiConfig
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.domain.RamadanDates
import com.wadhakkir.feature.ramadan.domain.RamadanDeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * One private step of «ماذا أعددت لرمضان؟». Local only: it is never sent to the server, never shown
 * in any admin view, and kept across seasons ([hijriYear]) so last year's preparation stays readable.
 */
@Entity(tableName = "ramadan_prep_item", indices = [Index(value = ["hijriYear"])])
data class RamadanPrepItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hijriYear: Int,
    val title: String,
    val details: String? = null,
    /** Optional personal target date (local epoch day). */
    val targetEpochDay: Long? = null,
    val done: Boolean = false,
    val sortOrder: Int,
    val createdAtMs: Long,
    val doneAtMs: Long? = null,
)

/** The user's private intention and notes for one Ramadan. */
@Entity(tableName = "ramadan_plan")
data class RamadanPlanEntity(
    @PrimaryKey val hijriYear: Int,
    val intention: String,
    val notes: String,
    val updatedAtMs: Long,
)

@Dao
abstract class RamadanDao {
    @Query("SELECT * FROM ramadan_prep_item WHERE hijriYear = :year ORDER BY sortOrder, id")
    abstract fun observeItems(year: Int): Flow<List<RamadanPrepItemEntity>>

    @Query("SELECT * FROM ramadan_prep_item WHERE hijriYear = :year ORDER BY sortOrder, id")
    abstract suspend fun items(year: Int): List<RamadanPrepItemEntity>

    @Query("SELECT * FROM ramadan_plan WHERE hijriYear = :year")
    abstract fun observePlan(year: Int): Flow<RamadanPlanEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertItem(item: RamadanPrepItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertItems(items: List<RamadanPrepItemEntity>)

    @Query("DELETE FROM ramadan_prep_item WHERE id = :id")
    abstract suspend fun deleteItem(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertPlan(plan: RamadanPlanEntity)

    /** Moves [id] one place up (-1) or down (+1) and renumbers the season's order 0..n-1. */
    @Transaction
    open suspend fun move(year: Int, id: Long, dir: Int) {
        val list = items(year).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + if (dir < 0) -1 else 1
        if (i < 0 || j !in list.indices) return
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        upsertItems(list.mapIndexed { n, it -> it.copy(sortOrder = n) })
    }
}

/**
 * Ramadan dates and the private preparation plan. Dates: the last copy fetched from the server
 * (`/api/v1/ramadan`, cached in app storage), else the copy bundled in the APK. Reading never needs
 * the network; [refresh] runs from the background content sync.
 */
class RamadanRepository(context: Context, private val dao: RamadanDao) {
    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "ramadan_dates.json")
    private val prefs = appContext.getSharedPreferences("ramadan", Context.MODE_PRIVATE)
    private val _dates = MutableStateFlow(load())
    val dates: StateFlow<RamadanDates> = _dates
    private val _regionId = MutableStateFlow(prefs.getString(KEY_REGION, null))
    /** The user's chosen local authority/region; null = the first configured one. */
    val regionId: StateFlow<String?> = _regionId

    fun setRegion(id: String) {
        prefs.edit().putString(KEY_REGION, id).apply()
        _regionId.value = id
    }

    private fun load(): RamadanDates {
        val cached = runCatching { if (cacheFile.isFile) RamadanCalendar.parse(cacheFile.readText()) else null }.getOrNull()
        val bundled = runCatching {
            RamadanCalendar.parse(appContext.assets.open(ASSET).bufferedReader().use { it.readText() })
        }.getOrNull()
        return RamadanCalendar.newest(cached, bundled) ?: RamadanDates(null, emptyList())
    }

    /** Fetches the current dates; keeps the cached copy when offline or on any error. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("${ContentApiConfig.BASE_URL}/ramadan").openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            try {
                if (conn.responseCode != 200) return@runCatching false
                val body = conn.inputStream.use { input -> input.readBytes().also { require(it.size < 256 * 1024) } }.toString(Charsets.UTF_8)
                val parsed = RamadanCalendar.parse(body)
                if (parsed.regions.isEmpty()) return@runCatching false
                val tmp = File(cacheFile.path + ".tmp")
                tmp.writeText(body)
                tmp.renameTo(cacheFile)
                _dates.value = parsed
                true
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    /** What was ticked in «يومي», by local day. Kept on this phone after the month, for its closing page. */
    private val _deeds = MutableStateFlow(readDeeds())
    val deeds: StateFlow<Map<Long, Set<RamadanDeed>>> = _deeds

    private fun readDeeds(): Map<Long, Set<RamadanDeed>> = prefs.getStringSet(KEY_DEEDS, null).orEmpty().mapNotNull { row ->
        val day = row.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
        day to row.substringAfter(':').split(',').mapNotNull { n -> RamadanDeed.entries.firstOrNull { it.name == n } }.toSet()
    }.toMap()

    fun setDeed(epochDay: Long, deed: RamadanDeed, done: Boolean) {
        val marks = _deeds.value[epochDay].orEmpty()
        // One Ramadan is kept: days of an older one leave when a new day is marked.
        val next = (_deeds.value + (epochDay to if (done) marks + deed else marks - deed)).filterKeys { it > epochDay - KEPT_DAYS }
        prefs.edit().putStringSet(KEY_DEEDS, next.map { (d, set) -> "$d:" + set.joinToString(",") { it.name } }.toSet()).apply()
        _deeds.value = next
    }

    fun items(year: Int): Flow<List<RamadanPrepItemEntity>> = dao.observeItems(year)
    fun plan(year: Int): Flow<RamadanPlanEntity?> = dao.observePlan(year)

    suspend fun addItem(year: Int, title: String, details: String? = null, targetEpochDay: Long? = null, nowMs: Long = System.currentTimeMillis()) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val next = dao.items(year).maxOfOrNull { it.sortOrder }?.plus(1) ?: 0
        dao.upsertItem(RamadanPrepItemEntity(hijriYear = year, title = clean, details = details?.trim()?.ifBlank { null }, targetEpochDay = targetEpochDay, sortOrder = next, createdAtMs = nowMs))
    }

    suspend fun updateItem(item: RamadanPrepItemEntity) = dao.upsertItem(item.copy(title = item.title.trim().ifBlank { item.title }))

    suspend fun setDone(item: RamadanPrepItemEntity, done: Boolean, nowMs: Long = System.currentTimeMillis()) =
        dao.upsertItem(item.copy(done = done, doneAtMs = if (done) nowMs else null))

    suspend fun delete(id: Long) = dao.deleteItem(id)
    suspend fun move(year: Int, id: Long, dir: Int) = dao.move(year, id, dir)

    suspend fun savePlan(year: Int, intention: String, notes: String, nowMs: Long = System.currentTimeMillis()) =
        dao.upsertPlan(RamadanPlanEntity(year, intention, notes, nowMs))

    private companion object {
        const val ASSET = "ramadan/ramadan_dates.json"
        const val KEY_REGION = "region"
        const val KEY_DEEDS = "daily_marks"
        const val KEPT_DAYS = 100L
    }
}
