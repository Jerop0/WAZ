package com.wadhakkir.feature.worship.data

import android.content.Context
import android.util.AtomicFile
import com.wadhakkir.feature.content.sync.HttpContentApi
import com.wadhakkir.feature.hadith.data.HadithEntity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class WorshipEntry(
    val label: String,
    val detail: String,
    val reference: String = "",
    val context: String = "daily",
    val posts: List<String> = emptyList(),
)

data class PublishedWorship(
    val names: List<WorshipEntry>,
    val intentions: List<WorshipEntry>,
    val slots: List<WorshipEntry>,
    val hadith: List<HadithEntity>,
) {
    fun postPool(time: String): List<String> =
        slots.filter { it.context == time }.flatMap { it.posts }.distinct()

    fun intention(contexts: Set<String>, index: Long): String? =
        intentions.filter { it.context in contexts }.rotate(index)?.detail

    fun name(postId: String?, index: Long): WorshipEntry? {
        val linked = names.filter { postId != null && postId in it.posts }
        return linked.ifEmpty { names.filter { it.posts.isEmpty() } }.rotate(index)
    }

    private fun <T> List<T>.rotate(index: Long): T? =
        if (isEmpty()) null else get(Math.floorMod(index, size.toLong()).toInt())
}

/** Null means the device has never received a valid snapshot. Empty lists are authoritative. */
object WorshipCatalog {
    private val current = MutableStateFlow<PublishedWorship?>(null)
    val state = current.asStateFlow()
    private val lock = Mutex()
    private var etag: String? = null

    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "published-worship.json"))

    suspend fun restore(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (current.value == null) {
                current.value = runCatching { parse(file(context).readFully().toString(Charsets.UTF_8)) }.getOrNull()
            }
        }
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val (json, tag) = HttpContentApi().worship(etag) ?: return@withLock
                val decoded = parse(json)
                val cache = file(context)
                val out = cache.startWrite()
                try {
                    out.write(json.toByteArray())
                    cache.finishWrite(out)
                } catch (error: Exception) {
                    cache.failWrite(out)
                    throw error
                }
                current.value = decoded
                etag = tag
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                // A server still on migration 005 or an invalid snapshot cannot erase offline data.
                android.util.Log.w("WorshipCatalog", error.javaClass.simpleName)
            }
        }
    }

    private fun JSONObject.required(key: String): String =
        (get(key) as String).trim().also { require(it.isNotBlank()) }

    private fun JSONObject.optional(key: String): String? =
        if (isNull(key)) null else (get(key) as String).trim().ifBlank { null }

    private fun JSONArray.rows() = List(length()) { getJSONObject(it) }

    /** Shuffle once per stable pool, then step through every item without adjacent repeats. */
    fun dailyPick(ids: List<String>, day: Long): String? {
        if (ids.isEmpty()) return null
        val pool = ids.distinct().sorted()
        val shuffled = pool.shuffled(kotlin.random.Random(pool.hashCode()))
        return shuffled[Math.floorMod(day, shuffled.size.toLong()).toInt()]
    }

    fun parse(raw: String): PublishedWorship {
        val json = JSONObject(raw)
        require(json.getInt("schema") == 1)
        fun entries(key: String) = json.getJSONArray(key).rows().map { row ->
            val posts = row.getJSONArray("posts")
            WorshipEntry(
                label = row.required("label"),
                detail = if (key == "slots") "" else row.required("detail"),
                reference = if (key == "names") row.required("reference") else "",
                context = row.required("context"),
                posts = List(posts.length()) { UUID.fromString(posts.getString(it)).toString() },
            )
        }
        val rows = json.getJSONArray("hadith").rows().sortedWith(
            compareBy<JSONObject> { it.required("collection") }.thenBy { it.optInt("sortOrder") },
        ).map { h ->
            val key = UUID.fromString(h.required("hadithId"))
            HadithEntity(
                id = (key.mostSignificantBits xor key.leastSignificantBits) or Long.MIN_VALUE,
                hadithKey = key.toString(),
                collectionAr = h.required("collection"), numberAr = h.optional("number"),
                textAr = h.required("text"), gradeAr = h.optional("grade"),
                narratorAr = h.optional("narrator"), sourceAr = h.optional("source"),
                topicId = h.optional("topicId"), explanationAr = h.optional("explanation"),
            )
        }
        require(rows.distinctBy { it.id }.size == rows.size)
        return PublishedWorship(entries("names"), entries("intentions"), entries("slots"), rows)
    }
}
