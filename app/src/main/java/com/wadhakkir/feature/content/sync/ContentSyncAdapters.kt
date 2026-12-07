package com.wadhakkir.feature.content.sync

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentWritePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Room-backed [SyncStore]: [apply] is one Room transaction, so the revision advances with its rows. */
class RoomSyncStore(private val repository: ContentLibraryRepository) : SyncStore {
    override suspend fun state(): ContentSyncStateEntity = repository.syncState()

    override suspend fun existingItems(remoteIds: List<String>): Map<String, ContentItemEntity> =
        repository.itemsByRemoteIds(remoteIds).mapNotNull { row -> row.remoteId?.let { it to row } }.toMap()

    override suspend fun legacyItems(localIds: List<Long>): Map<Long, ContentItemEntity> =
        repository.legacyItems(localIds).associateBy { it.id }

    override suspend fun existingTopics(): Map<String, ContentTopicEntity> =
        repository.allTopics().associateBy { it.id }

    override suspend fun existingMedia(): Map<String, ContentMediaEntity> =
        repository.allMedia().associateBy { it.mediaId }

    override suspend fun apply(plan: ContentWritePlan) = repository.applyWritePlan(plan)

    override suspend fun recordAttempt(state: ContentSyncStateEntity) = repository.recordSyncAttempt(state)

    override suspend fun deleteCachedFiles(paths: List<String>) = withContext(Dispatchers.IO) {
        paths.forEach { path -> runCatching { java.io.File(path).takeIf { it.isFile }?.delete() } }
    }
}

class RoomMediaIndex(private val repository: ContentLibraryRepository) : MediaIndex {
    override suspend fun media(mediaId: String): ContentMediaEntity? = repository.media(mediaId)
    override suspend fun allMedia(): List<ContentMediaEntity> = repository.allMedia()
    override suspend fun setState(mediaId: String, state: String, localPath: String?, nowMs: Long) =
        repository.setMediaState(mediaId, state, localPath, nowMs)
}

/** HTTPS download stream; the connection is released when the stream is closed. */
class HttpMediaFetcher : MediaFetcher {
    override fun open(url: String): InputStream {
        if (!url.startsWith("https://")) throw IOException("insecure media url")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = false
        val code = conn.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            conn.disconnect()
            throw IOException("media HTTP $code")
        }
        return object : FilterInputStream(conn.inputStream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    conn.disconnect()
                }
            }
        }
    }
}
