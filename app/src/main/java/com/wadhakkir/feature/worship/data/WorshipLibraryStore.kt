package com.wadhakkir.feature.worship.data

import android.content.Context
import android.util.AtomicFile
import com.wadhakkir.feature.content.sync.HttpContentApi
import com.wadhakkir.feature.notice.domain.LineMarks
import com.wadhakkir.feature.worship.domain.LineUpdates
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The worship library on the device: the one bundled in the app (assets/worship/library.json, approved by
 * the app owner), with the dashboard's own lines on top: edited texts, lines switched off or on, and the order
 * of the sections. They come from /api/v1/lines and are cached atomically, so everything works offline.
 */
object WorshipLibraryStore {
    private const val BUNDLED_ASSET = "worship/library.json"
    private val state = MutableStateFlow<WorshipLibrary?>(null)
    /** Null only until [restore] has read the bundled library. */
    val library = state.asStateFlow()
    private val lock = Mutex()
    @Volatile private var bundled: WorshipLibrary? = null
    private var etag: String? = null

    private fun cache(context: Context) = AtomicFile(File(context.noBackupFilesDir, "lines.json"))

    private fun bundled(context: Context): WorshipLibrary = bundled ?: synchronized(this) {
        fun text(path: String) = context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }
        bundled ?: WorshipLibrary.parse(text(BUNDLED_ASSET), LineMarks.parse(text(LineMarks.ASSET))).also { bundled = it }
    }

    /** The library to use now. Reads the bundled one if a receiver runs before [restore]; call off the main thread. */
    fun current(context: Context): WorshipLibrary = state.value ?: bundled(context).mergedWith(
        runCatching { LineUpdates.parse(cache(context).readFully().toString(Charsets.UTF_8)) }.getOrNull(),
    ).also { state.value = it }

    suspend fun restore(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            current(context)
            Unit
        }
    }

    /** @return true when the lines on this phone changed. */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val (json, tag) = HttpContentApi().lines(etag) ?: return@withLock false
                val decoded = LineUpdates.parse(json)
                val file = cache(context)
                val out = file.startWrite()
                try {
                    out.write(json.toByteArray())
                    file.finishWrite(out)
                } catch (error: Exception) {
                    file.failWrite(out)
                    throw error
                }
                val before = current(context)
                val now = bundled(context).mergedWith(decoded)
                state.value = now
                etag = tag
                now != before
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                // A server without this address, or a bad answer, keeps the offline copy.
                android.util.Log.w("WorshipLibraryStore", error.javaClass.simpleName)
                false
            }
        }
    }
}
