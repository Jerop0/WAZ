package com.wadhakkir.feature.worship.data

import android.content.Context
import android.util.AtomicFile
import com.wadhakkir.feature.content.sync.HttpContentApi
import com.wadhakkir.feature.worship.domain.PostSubject
import com.wadhakkir.feature.worship.domain.RenderedWorship
import com.wadhakkir.feature.worship.domain.UseRecord
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import com.wadhakkir.feature.worship.domain.WorshipSelector
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The worship library on the device: the one bundled in the app (assets/worship/library.json, approved by
 * the app owner), with the catalog published from the dashboard on top. The published catalog comes from
 * /api/v1/catalog/worship and is cached atomically, so everything works offline.
 */
object WorshipLibraryStore {
    private const val BUNDLED_ASSET = "worship/library.json"
    private val state = MutableStateFlow<WorshipLibrary?>(null)
    /** Null only until [restore] has read the bundled library. */
    val library = state.asStateFlow()
    private val lock = Mutex()
    private val historyLock = Any()
    @Volatile private var bundled: WorshipLibrary? = null
    private var etag: String? = null

    private fun cache(context: Context) = AtomicFile(File(context.noBackupFilesDir, "worship-library.json"))
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("worship_library", Context.MODE_PRIVATE)

    private fun bundled(context: Context): WorshipLibrary = bundled ?: synchronized(this) {
        bundled ?: WorshipLibrary.parse(
            context.assets.open(BUNDLED_ASSET).use { it.readBytes().toString(Charsets.UTF_8) },
        ).also { bundled = it }
    }

    /** The library to use now. Reads the bundled one if a receiver runs before [restore]; call off the main thread. */
    fun current(context: Context): WorshipLibrary = state.value ?: bundled(context).mergedWith(
        runCatching { WorshipLibrary.parse(cache(context).readFully().toString(Charsets.UTF_8)) }.getOrNull(),
    ).also { state.value = it }

    suspend fun restore(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            current(context)
            Unit
        }
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val (json, tag) = HttpContentApi().worshipLibrary(etag) ?: return@withLock
                val decoded = WorshipLibrary.parse(json)
                val file = cache(context)
                val out = file.startWrite()
                try {
                    out.write(json.toByteArray())
                    file.finishWrite(out)
                } catch (error: Exception) {
                    file.failWrite(out)
                    throw error
                }
                state.value = bundled(context).mergedWith(decoded)
                etag = tag
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                // A server without the worship endpoint or a bad payload keeps the offline copy.
                android.util.Log.w("WorshipLibraryStore", error.javaClass.simpleName)
            }
        }
    }

    // ---- bounded local history -------------------------------------------------------------------

    fun history(context: Context): List<UseRecord> = runCatching {
        val arr = JSONArray(prefs(context).getString("history", "[]"))
        List(arr.length()) { arr.getJSONObject(it).let { o -> UseRecord(o.getString("id"), o.getLong("day")) } }
    }.getOrDefault(emptyList())

    fun remember(context: Context, shown: RenderedWorship, epochDay: Long) {
        val next = WorshipSelector.record(history(context), shown, epochDay)
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("day", it.epochDay)) }
        prefs(context).edit().putString("history", arr.toString()).apply()
    }

    /**
     * Picks, records and returns the text for [occasion]. The name of Allah shown before a prayer is kept
     * when its time begins, so one name goes with the user into that prayer.
     */
    fun pick(context: Context, occasion: String, prayer: String?, epochDay: Long, prayerLabel: String, minutesPhrase: String): RenderedWorship? =
        synchronized(historyLock) {
            val library = current(context)
            val session = "$epochDay:$prayer:"
            val prefer = prefs(context).getString("prayer_name", null)
                ?.takeIf { occasion == "prayer_at" && it.startsWith(session) }?.removePrefix(session)
            val shown = WorshipSelector.select(library, occasion, prayer, epochDay, history(context), prayerLabel, minutesPhrase, prefer)
            if (shown != null) {
                remember(context, shown, epochDay)
                if (occasion == "prayer_before") {
                    val name = shown.opens.firstOrNull { library.items[it]?.isName == true }
                    prefs(context).edit().putString("prayer_name", name?.let { session + it }).apply()
                }
            }
            shown
        }

    /** The intention, name of Allah and ayah shown under a post, recorded like any other use. */
    fun companion(context: Context, epochDay: Long, subject: PostSubject): String? = synchronized(historyLock) {
        val shown = WorshipSelector.companion(current(context), epochDay, history(context), subject) ?: return@synchronized null
        remember(context, shown, epochDay)
        shown.expanded
    }
}
