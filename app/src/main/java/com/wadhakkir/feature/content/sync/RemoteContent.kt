package com.wadhakkir.feature.content.sync

/** Wire model of the versioned content API (schemaVersion 1). Independent of any database. */
sealed interface RemotePayload

data class RemotePost(
    val postId: String,
    val topicId: String?,
    val section: String,
    val type: String,
    val title: String,
    val body: String,
    val category: String?,
    val language: String,
    val source: String?,
    val author: String?,
    val reference: String?,
    val grade: String?,
    val thumbnailUrl: String?,
    val videoUrl: String?,
    val videoSha256: String?,
    val videoSizeBytes: Long?,
    val notificationEligible: Boolean,
    val publishedAtMs: Long,
    val expiresAtMs: Long?,
    val sortOrder: Int,
    val postRevision: Int,
    /** Set for content that already ships in the APK: the app adopts its local row instead of duplicating. */
    val legacyLocalId: Long? = null,
    /** Optional ordered image/audio attachments (the full list; an empty list removes them). */
    val attachments: List<RemoteAttachment> = emptyList(),
) : RemotePayload

/** One optional image/audio attachment of a post. Bytes come separately as a media download. */
data class RemoteAttachment(
    val mediaId: String,
    val kind: String,
    val sortOrder: Int,
    val primary: Boolean,
    val altText: String?,
    val caption: String?,
    val transcript: String?,
    val width: Int?,
    val height: Int?,
    val durationSec: Int?,
    val mime: String?,
)

data class RemoteTopic(
    val topicId: String,
    val section: String,
    val title: String,
    val currentVersion: String?,
    val description: String?,
    val status: String,
    val sortOrder: Int,
    val updatedAtMs: Long,
) : RemotePayload

data class RemoteRepost(
    val eventId: String,
    val postId: String,
    val reason: String,
    val createdAtMs: Long,
) : RemotePayload

data class RemoteMedia(
    val mediaId: String,
    val postId: String,
    val kind: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
) : RemotePayload

/**
 * Payload of a tombstone. [reason] is "deleted" for a permanent deletion (the content never returns
 * under this id), "unpublished" for a post sent back to draft, and null for an archive.
 */
data class RemoteTombstone(
    val reason: String?,
    /** Set when the hidden post was adopted from the app's bundled content (see RemotePost.legacyLocalId). */
    val legacyLocalId: Long? = null,
) : RemotePayload {
    val isPermanent: Boolean get() = reason == REASON_DELETED

    companion object {
        const val REASON_DELETED = "deleted"
    }
}

object EntityType {
    const val POST = "post"
    const val TOPIC = "topic"
    const val REPOST = "repost"
    const val MEDIA = "media"
}

object Operation {
    const val UPSERT = "upsert"
    const val TOMBSTONE = "tombstone"
}

data class RemoteChange(
    /** Position in the global, monotonically increasing change log. */
    val revision: Long,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val entityRevision: Int,
    val checksum: String?,
    val payload: RemotePayload?,
)

data class ChangeSet(
    val schemaVersion: Int,
    val since: Long,
    /** Highest revision this response covers; the local manifest advances to it only after apply. */
    val revision: Long,
    val hasMore: Boolean,
    val changes: List<RemoteChange>,
)

data class Manifest(val schemaVersion: Int, val revision: Long, val updatedAt: String)
