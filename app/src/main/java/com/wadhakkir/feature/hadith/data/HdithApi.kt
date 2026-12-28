package com.wadhakkir.feature.hadith.data

import com.wadhakkir.feature.hadith.domain.HadithDetail
import com.wadhakkir.feature.hadith.domain.HadithHit
import com.wadhakkir.feature.hadith.domain.HdithBooks
import com.wadhakkir.feature.hadith.domain.HdithJson
import com.wadhakkir.feature.hadith.domain.Verdict
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** The answer of the encyclopedia, or the reason there is none. */
sealed interface Answer<out T> {
    data class Ok<T>(val value: T) : Answer<T>
    /** No internet, or the site did not answer. */
    data object Offline : Answer<Nothing>
    /** Too many questions; nothing is sent again before [seconds] have passed. */
    data class Busy(val seconds: Int) : Answer<Nothing>
    /** The site answered with something this app does not understand. */
    data object Failed : Answer<Nothing>
}

/**
 * The hadith encyclopedia hdith.com, asked only when the user presses search. Nothing of an answer is written to the phone or
 * sent to the app's server, and no cache holds it: the verdicts of الدرر السنية must always be the present ones. The site
 * receives the words of the search and, like every site, the address of the phone on the internet; nothing else.
 */
class HdithApi(
    private val base: String = "https://hdith.com/api/v1",
    private val nowMs: () -> Long = System::currentTimeMillis,
    /** Replaced in tests. Returns the status, the Retry-After header and the body. */
    private val fetch: (String) -> Response = { overHttps(it) },
) {
    data class Response(val status: Int, val retryAfter: String?, val body: String)

    @Volatile private var closedUntilMs = 0L

    /** One page of results. Both Sahihs are asked and their rows alternate; [everywhere] asks all the books at once. */
    suspend fun search(words: String, everywhere: Boolean, page: Int): Answer<List<HadithHit>> = coroutineScope {
        val asked = if (everywhere) listOf(null) else listOf(HdithBooks.BUKHARI, HdithBooks.MUSLIM)
        val answers = asked.map { book ->
            async { ask("/hadiths/search?q=${encode(words)}" + (book?.let { "&book_id=$it" } ?: "") + "&per_page=$PER_BOOK&page=$page", HdithJson::search) }
        }.map { it.await() }
        val lists = answers.map { if (it is Answer.Ok) it.value else return@coroutineScope it }
        Answer.Ok(alternate(lists))
    }

    suspend fun detail(id: Long): Answer<HadithDetail> = ask("/hadiths/$id", HdithJson::detail)

    /** «هل يصح؟»: what the scholars said, by الدرر السنية. */
    suspend fun check(words: String): Answer<List<Verdict>> = ask("/hadiths/check?q=${encode(words)}", HdithJson::verdicts)

    private suspend fun <T> ask(path: String, read: (String) -> T): Answer<T> = withContext(Dispatchers.IO) {
        val wait = closedUntilMs - nowMs()
        if (wait > 0) return@withContext Answer.Busy(((wait + 999) / 1000).toInt())
        try {
            val r = fetch(base + path)
            when (r.status) {
                200 -> Answer.Ok(read(r.body))
                429, 503 -> {
                    val seconds = (r.retryAfter?.trim()?.toIntOrNull() ?: DEFAULT_WAIT).coerceIn(1, MAX_WAIT)
                    closedUntilMs = nowMs() + seconds * 1000L
                    Answer.Busy(seconds)
                }
                else -> Answer.Failed
            }
        } catch (_: IOException) {
            Answer.Offline
        } catch (_: org.json.JSONException) {
            Answer.Failed
        }
    }

    companion object {
        /** Limits of the site on what can be asked. */
        const val MAX_WORDS = 300
        const val MIN_SEARCH = 2
        const val MIN_CHECK = 5
        private const val PER_BOOK = 10
        private const val DEFAULT_WAIT = 30
        private const val MAX_WAIT = 600
        private const val MAX_ANSWER = 2 * 1024 * 1024

        private fun encode(words: String): String = URLEncoder.encode(words.trim().take(MAX_WORDS), "UTF-8")

        /** First of each, then second of each: neither book hides the other. */
        fun <T> alternate(lists: List<List<T>>): List<T> =
            (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }

        private fun overHttps(address: String): Response {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.useCaches = false
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
                // Without this Android would send the model of the phone.
                connection.setRequestProperty("User-Agent", "WaZaker")
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.use { input ->
                    val bytes = input.readBytes()
                    if (bytes.size > MAX_ANSWER) throw IOException("answer too large")
                    bytes.toString(Charsets.UTF_8)
                }.orEmpty()
                return Response(status, connection.getHeaderField("Retry-After"), body)
            } finally {
                connection.disconnect()
            }
        }
    }
}
