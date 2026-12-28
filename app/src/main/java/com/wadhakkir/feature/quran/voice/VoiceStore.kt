package com.wadhakkir.feature.quran.voice

import android.content.Context
import com.wadhakkir.feature.content.sync.ContentApiConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The recitations, their times, and the surahs the person saved. The sound itself is live and never comes with the app. */
class VoiceStore(context: Context, private val base: String = ContentApiConfig.BASE_URL) {
    private val app = context.applicationContext
    private val kept = File(app.filesDir, "quran_voices")
    private val saved = File(app.filesDir, "quran_saved")
    private val times = ConcurrentHashMap<String, WordTimes>()
    private val surahTimes = ConcurrentHashMap<String, Map<Int, LongRange>>()
    private val lock = Mutex()

    private fun asset(path: String): String = app.assets.open(path).bufferedReader().use { it.readText() }

    /** The eleven of the app; without internet they are the same as with it. */
    suspend fun reciters(): List<Reciter> = withContext(Dispatchers.IO) { Reciters.parse(asset("quran/voices/voices.json")) }

    /** What the dashboard offers now: the list, and whether «كل القراء» is on. Null when the server does not answer. */
    suspend fun offered(): Pair<List<Reciter>, Boolean>? = withContext(Dispatchers.IO) {
        attempt { text("$base/quran-voices") }?.let { json -> attempt { Reciters.parse(json) to org.json.JSONObject(json).optBoolean("more", true) } }
    }

    suspend fun allReciters(): List<Reciter>? = withContext(Dispatchers.IO) { attempt { Reciters.parseAll(text(ALL)).sortedBy { it.name } } }

    /** Null when the times could not be brought: the ayah is then lit as a whole. */
    suspend fun wordTimes(reciter: Reciter): WordTimes? {
        if (!reciter.wordByWord) return null
        times[reciter.id]?.let { return it }
        return lock.withLock {
            times[reciter.id] ?: withContext(Dispatchers.IO) {
                attempt {
                    val file = File(kept, reciter.id + ".json.gz")
                    val json = when {
                        reciter.id == Reciters.FIRST -> asset("quran/voices/${reciter.id}.json")
                        file.isFile -> attempt { unzipped(file.readBytes()) } ?: fresh(reciter, file)
                        else -> fresh(reciter, file)
                    }
                    WordTimes.parse(json)
                }
            }?.also { times[reciter.id] = it }
        }
    }

    private fun fresh(reciter: Reciter, file: File): String {
        val data = bytes("$base/quran-voices/${reciter.id}")
        val json = unzipped(data)
        write(file, data)
        return json
    }

    /** Where each ayah is in the one file of a surah. Null when the source does not answer. */
    suspend fun surahTimes(reciter: Reciter, surah: Int): Map<Int, LongRange>? {
        val key = "${reciter.id}-$surah"
        surahTimes[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(kept, "$key.json")
            attempt {
                if (file.isFile) WordTimes.parseSurah(file.readText())
                else text("$TIMES?surah=$surah&read=${Reciters.readId(reciter)}").let { json -> WordTimes.parseSurah(json).also { write(file, json.toByteArray()) } }
            }?.takeIf { it.isNotEmpty() }?.also { surahTimes[key] = it }
        }
    }

    // ---- «احفظ السورة» -------------------------------------------------------------------------------------------

    private fun folder(reciter: Reciter, surah: Int) = File(File(saved, reciter.id), surah.toString())
    private fun fileOf(reciter: Reciter, surah: Int, ayah: Int) = File(folder(reciter, surah), if (reciter.wordByWord) "$ayah.mp3" else "all.mp3")

    /** The saved file of this ayah, or its address. */
    fun source(reciter: Reciter, surah: Int, ayah: Int): String {
        val file = fileOf(reciter, surah, ayah)
        return if (file.isFile) android.net.Uri.fromFile(file).toString() else reciter.address(surah, ayah)
    }

    fun isSaved(reciter: Reciter, surah: Int): Boolean = File(folder(reciter, surah), DONE).isFile

    /** Every saved surah with its size: reciter id, surah, bytes. */
    suspend fun savedSurahs(): List<Triple<String, Int, Long>> = withContext(Dispatchers.IO) {
        saved.listFiles().orEmpty().flatMap { r ->
            r.listFiles().orEmpty().filter { File(it, DONE).isFile }.mapNotNull { s -> s.name.toIntOrNull()?.let { Triple(r.name, it, s.walk().filter { f -> f.isFile }.sumOf { f -> f.length() }) } }
        }.sortedWith(compareBy({ it.first }, { it.second }))
    }

    /** The size before anything is saved: measured for one file, about for an ayah-by-ayah recitation. Null when it is not known. */
    suspend fun sizeOf(reciter: Reciter, surah: Int, ayat: Int): Long? = withContext(Dispatchers.IO) {
        if (reciter.wordByWord) {
            val kbps = Regex("_(\\d+)kbps").find(reciter.id)?.groupValues?.get(1)?.toLong() ?: return@withContext null
            wordTimes(reciter)?.lengthMs(surah, ayat)?.takeIf { it > 0 }?.let { it * kbps / 8 }
        } else {
            attempt { open(reciter.address(surah, 1), "HEAD").let { c -> try { c.contentLengthLong.takeIf { n -> n > 0 } } finally { c.disconnect() } } }
        }
    }

    /** Saves a surah file by file. What was brought stays when it stops, and the next try goes on from there. */
    suspend fun save(reciter: Reciter, surah: Int, ayat: Int, onPart: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val parts = if (reciter.wordByWord) (1..ayat).toList() else listOf(1)
        try {
            parts.forEachIndexed { i, ayah ->
                ensureActive()
                val file = fileOf(reciter, surah, ayah)
                if (!file.isFile) download(reciter.address(surah, ayah), file)
                onPart((i + 1f) / parts.size)
            }
            if (!reciter.wordByWord && surahTimes(reciter, surah) == null) return@withContext false
            write(File(folder(reciter, surah), DONE), ByteArray(0))
            true
        } catch (_: IOException) {
            false
        }
    }

    suspend fun remove(reciterId: String, surah: Int) = withContext(Dispatchers.IO) { File(File(saved, reciterId), surah.toString()).deleteRecursively() }

    // ---- the network ---------------------------------------------------------------------------------------------

    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    private fun open(address: String, method: String = "GET"): HttpURLConnection {
        val c = URL(address).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "wadhakkir")
        if (c.responseCode != 200) { c.disconnect(); throw IOException("status ${c.responseCode}") }
        return c
    }

    private fun bytes(address: String): ByteArray = open(address).let { c -> try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() } }
    private fun text(address: String): String = bytes(address).toString(Charsets.UTF_8)
    private fun unzipped(data: ByteArray): String = GZIPInputStream(data.inputStream()).bufferedReader().use { it.readText() }

    private fun download(address: String, to: File) {
        val part = File(to.path + ".part")
        part.parentFile?.mkdirs()
        val c = open(address)
        try { c.inputStream.use { from -> part.outputStream().use { from.copyTo(it) } } } finally { c.disconnect() }
        if (!part.renameTo(to)) throw IOException("not renamed")
    }

    private fun write(file: File, data: ByteArray) {
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeBytes(data)
        if (!part.renameTo(file)) throw IOException("not renamed")
    }

    private companion object {
        const val DONE = "done"
        const val ALL = "https://www.mp3quran.net/api/v3/ayat_timing/reads"
        const val TIMES = "https://www.mp3quran.net/api/v3/ayat_timing"
    }
}
