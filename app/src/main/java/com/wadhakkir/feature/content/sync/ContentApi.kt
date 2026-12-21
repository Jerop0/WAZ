package com.wadhakkir.feature.content.sync

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Public, non-secret location of the content API. Blank until the backend is deployed and has DNS + HTTPS. */
object ContentApiConfig {
    /** Example: "https://content.example.org/api/v1". Never put credentials or API secrets here. */
    const val BASE_URL: String = "https://wazaker.amporia.net/api/v1"
}

sealed interface ManifestResponse {
    data object NotModified : ManifestResponse
    data class Fresh(val manifest: Manifest, val etag: String?) : ManifestResponse
}

/** Transport-neutral view of the API so the engine can be tested without a network. */
interface ContentApi {
    val isConfigured: Boolean
    fun manifest(etag: String?): ManifestResponse
    fun changes(since: Long, limit: Int): ChangeSet
}

class ContentApiException(message: String) : IOException(message)

/** HTTPS-only JSON client using the platform stack (no extra dependency). Blocking: call on IO. */
class HttpContentApi(private val baseUrl: String = ContentApiConfig.BASE_URL) : ContentApi {

    override val isConfigured: Boolean get() = baseUrl.startsWith("https://")

    override fun manifest(etag: String?): ManifestResponse {
        val conn = open("$baseUrl/manifest", etag)
        try {
            return when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> ManifestResponse.NotModified
                HttpURLConnection.HTTP_OK ->
                    ManifestResponse.Fresh(ContentJson.parseManifest(readBody(conn)), conn.getHeaderField("ETag"))
                else -> throw ContentApiException("manifest HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    override fun changes(since: Long, limit: Int): ChangeSet {
        val conn = open("$baseUrl/changes?since=$since&limit=$limit", null)
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw ContentApiException("changes HTTP $code")
            return ContentJson.parseChangeSet(readBody(conn))
        } finally {
            conn.disconnect()
        }
    }

    fun worship(etag: String?): Pair<String, String?>? {
        val conn = open("$baseUrl/worship", etag)
        return try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                HttpURLConnection.HTTP_OK -> readBody(conn) to conn.getHeaderField("ETag")
                else -> throw ContentApiException("worship HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** GET /api/v1/catalog/worship: reviewed, published Phase 1 worship library (null = not modified). */
    fun worshipLibrary(etag: String?): Pair<String, String?>? {
        val conn = open("$baseUrl/catalog/worship", etag)
        return try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                HttpURLConnection.HTTP_OK -> readBody(conn) to conn.getHeaderField("ETag")
                else -> throw ContentApiException("worship library HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, etag: String?): HttpURLConnection {
        if (!isConfigured) throw ContentApiException("content API is not configured (HTTPS base URL required)")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Accept", "application/json")
        if (!etag.isNullOrBlank()) conn.setRequestProperty("If-None-Match", etag)
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_BODY_BYTES) throw ContentApiException("response too large")
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private companion object {
        const val MAX_BODY_BYTES = 4 * 1024 * 1024
    }
}
