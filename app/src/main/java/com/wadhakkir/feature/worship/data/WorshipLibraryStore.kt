package com.wadhakkir.feature.worship.data

import android.content.Context
import android.util.AtomicFile
import com.wadhakkir.feature.content.sync.HttpContentApi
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
 * The Phase 1 worship library on the device.
 *
 * [approved] is the reviewed catalog from /api/v1/catalog/worship, cached atomically for offline use.
 * [preview] exists only in debug builds (assets/worship_preview/import_package.json, copied at build time)
 * and is used only while the tester switches preview on: it holds pending, unreviewed content and is never
 * part of a release APK. With neither, every caller keeps its previous behaviour.
 */
object WorshipLibraryStore {
    private const val PREVIEW_ASSET = "worship_preview/import_package.json"
    private val approvedState = MutableStateFlow<WorshipLibrary?>(null)
    private val previewState = MutableStateFlow<WorshipLibrary?>(null)
    private val previewOn = MutableStateFlow(false)
    val approved = approvedState.asStateFlow()
    val previewEnabled = previewOn.asStateFlow()
    private val lock = Mutex()
    private var etag: String? = null

    private fun cache(context: Context) = AtomicFile(File(context.noBackupFilesDir, "worship-library.json"))
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("worship_library", Context.MODE_PRIVATE)

    fun hasPreview(context: Context): Boolean =
        runCatching { context.assets.open(PREVIEW_ASSET).close(); true }.getOrDefault(false)

    /** The library the app should use now: preview (debug, switched on) or the reviewed catalog. */
    fun current(context: Context): WorshipLibrary? {
        if (previewOn.value && hasPreview(context)) {
            val preview = previewState.value ?: runCatching {
                WorshipLibrary.parse(context.assets.open(PREVIEW_ASSET).use { it.readBytes().toString(Charsets.UTF_8) })
            }.getOrNull()?.also { previewState.value = it }
            if (preview != null) return preview
        }
        return approvedState.value?.takeIf { it.items.isNotEmpty() && it.combos.isNotEmpty() }
    }

    fun setPreview(context: Context, on: Boolean) {
        val allowed = on && hasPreview(context)
        prefs(context).edit().putBoolean("preview", allowed).apply()
        previewOn.value = allowed
    }

    suspend fun restore(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            previewOn.value = prefs(context).getBoolean("preview", false) && hasPreview(context)
            if (approvedState.value == null) {
                approvedState.value = runCatching { WorshipLibrary.parse(cache(context).readFully().toString(Charsets.UTF_8)) }
                    .getOrNull()?.takeIf { !it.preview }
            }
        }
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val (json, tag) = HttpContentApi().worshipLibrary(etag) ?: return@withLock
                val decoded = WorshipLibrary.parse(json)
                require(!decoded.preview) { "the public endpoint must serve the reviewed catalog" }
                val file = cache(context)
                val out = file.startWrite()
                try {
                    out.write(json.toByteArray())
                    file.finishWrite(out)
                } catch (error: Exception) {
                    file.failWrite(out)
                    throw error
                }
                approvedState.value = decoded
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

    /** Picks, records and returns a notification for [occasion], or null to keep the old behaviour. */
    fun pick(context: Context, occasion: String, prayer: String?, epochDay: Long, prayerLabel: String, minutesPhrase: String): RenderedWorship? {
        val library = current(context) ?: return null
        val shown = WorshipSelector.select(
            library, occasion, prayer, epochDay, history(context), prayerLabel, minutesPhrase,
            allowPreview = library.preview,
        ) ?: return null
        remember(context, shown, epochDay)
        return shown
    }
}
