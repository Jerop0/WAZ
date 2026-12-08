package com.wadhakkir.feature.content.sync

import kotlinx.coroutines.sync.withLock

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentWritePlan
import java.io.IOException

/** Persistence seam of the sync engine. The Room implementation applies a plan in one transaction. */
interface SyncStore {
    suspend fun state(): ContentSyncStateEntity
    suspend fun existingItems(remoteIds: List<String>): Map<String, ContentItemEntity>
    /** Bundled rows (remoteId == null) by local id, for adoption of imported content. */
    suspend fun legacyItems(localIds: List<Long>): Map<Long, ContentItemEntity> = emptyMap()
    suspend fun existingTopics(): Map<String, ContentTopicEntity>
    suspend fun existingMedia(): Map<String, ContentMediaEntity>
    /** All-or-nothing: either every row and the new manifest revision are stored, or none. */
    suspend fun apply(plan: ContentWritePlan)
    suspend fun recordAttempt(state: ContentSyncStateEntity)
    /** Remove cached media files that no row references any more. Runs only after a committed apply. */
    suspend fun deleteCachedFiles(paths: List<String>) {}
}

sealed interface SyncResult {
    data object Disabled : SyncResult
    data object UpToDate : SyncResult
    data class Updated(val changes: Int, val revision: Long) : SyncResult
    data class Failed(val reason: String, val retryable: Boolean) : SyncResult
}

/**
 * Incremental synchronisation:
 * manifest -> compare revisions -> request only the missing changes -> validate -> apply atomically
 * -> advance the local revision only after a successful apply. Any failure leaves local data as it was.
 */
class ContentSyncEngine(
    private val store: SyncStore,
    private val api: ContentApi,
    private val etags: EtagStore,
    private val onFreshContent: suspend (List<String>) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    /** Stable post ids that were archived, unpublished or deleted: drop them from pending queues. */
    private val onRemovedContent: suspend (List<String>) -> Unit = {},
    /**
     * After an incremental sync brought new posts or resend events: deliver explicit resends now.
     * Never called for a fresh install's first sync, so old resend history is not shown as a burst.
     */
    private val onIncrementalFresh: suspend () -> Unit = {},
) {
    interface EtagStore {
        suspend fun etag(): String?
        suspend fun saveEtag(etag: String?)
    }

    /**
     * The periodic and the one-time sync are different WorkManager jobs and may overlap. Two runs that
     * read "no row yet" for the same new post would each insert one: runs are serialised instead.
     */
    private val runLock = kotlinx.coroutines.sync.Mutex()

    suspend fun sync(): SyncResult = runLock.withLock { syncLocked() }

    private suspend fun syncLocked(): SyncResult {
        if (!api.isConfigured) return SyncResult.Disabled
        val now = clock()
        val state = store.state()
        return try {
            val knownEtag = if (state.revision > 0) etags.etag() else null
            when (val m = api.manifest(knownEtag)) {
                ManifestResponse.NotModified -> {
                    store.recordAttempt(state.copy(lastCheckedAtMs = now, lastError = null))
                    SyncResult.UpToDate
                }
                is ManifestResponse.Fresh -> {
                    if (m.manifest.schemaVersion != ContentChangePlanner.SUPPORTED_SCHEMA) {
                        throw InvalidChangeSetException("unsupported schemaVersion ${m.manifest.schemaVersion}")
                    }
                    if (m.manifest.revision <= state.revision) {
                        etags.saveEtag(m.etag)
                        store.recordAttempt(state.copy(lastCheckedAtMs = now, lastError = null))
                        SyncResult.UpToDate
                    } else {
                        val applied = pull(state.revision, now)
                        etags.saveEtag(m.etag)
                        applied
                    }
                }
            }
        } catch (e: InvalidChangeSetException) {
            // Re-read: earlier pages of this run may already have advanced the stored revision.
            store.recordAttempt(store.state().copy(lastCheckedAtMs = now, lastError = "invalid: ${e.message}"))
            SyncResult.Failed("invalid content payload", retryable = false)
        } catch (e: IOException) {
            store.recordAttempt(store.state().copy(lastCheckedAtMs = now, lastError = "network: ${e.javaClass.simpleName}"))
            SyncResult.Failed("network unavailable", retryable = true)
        }
    }

    private suspend fun pull(startRevision: Long, now: Long): SyncResult {
        var local = startRevision
        var total = 0
        val fresh = ArrayList<String>()
        val removed = LinkedHashSet<String>()
        var pages = 0
        while (true) {
            if (++pages > MAX_PAGES) throw InvalidChangeSetException("too many pages")
            val set = api.changes(local, PAGE_SIZE)
            val postIds = set.changes.filter { it.entityType == EntityType.POST }.map { it.entityId }
            val result = ContentChangePlanner.plan(
                set = set,
                localRevision = local,
                existingItems = store.existingItems(postIds),
                existingTopics = store.existingTopics(),
                existingMedia = store.existingMedia(),
                nowMs = now,
                legacyItems = store.legacyItems(
                    set.changes.mapNotNull { c ->
                        (c.payload as? RemotePost)?.legacyLocalId ?: (c.payload as? RemoteTombstone)?.legacyLocalId
                    },
                ),
            )
            store.apply(result.plan) // atomic; the stored revision advances inside the same transaction
            // Files go only after their rows are committed; a crash here leaves harmless unused files.
            if (result.obsoleteFiles.isNotEmpty()) store.deleteCachedFiles(result.obsoleteFiles)
            if (set.hasMore && set.revision <= local) throw InvalidChangeSetException("no progress")
            local = set.revision
            total += set.changes.size
            fresh.removeAll { key -> result.removedPostIds.any { key == it || key.startsWith("$it#") } }
            fresh += result.freshKeys
            removed += result.removedPostIds
            if (!set.hasMore) break
        }
        if (removed.isNotEmpty()) onRemovedContent(removed.toList())
        if (fresh.isNotEmpty()) onFreshContent(fresh)
        if (fresh.isNotEmpty() && startRevision > 0) onIncrementalFresh()
        return SyncResult.Updated(total, local)
    }

    private companion object {
        const val PAGE_SIZE = 200
        const val MAX_PAGES = 50
    }
}
