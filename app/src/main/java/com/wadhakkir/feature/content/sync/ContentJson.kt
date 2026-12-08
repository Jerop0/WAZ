package com.wadhakkir.feature.content.sync

import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeParseException

/** Parses the versioned wire format. Any structural problem becomes [InvalidChangeSetException]. */
object ContentJson {

    fun parseManifest(text: String): Manifest = guard {
        val o = JSONObject(text)
        Manifest(
            schemaVersion = o.getInt("schemaVersion"),
            revision = o.getLong("revision"),
            updatedAt = o.str("updatedAt").orEmpty(),
        )
    }

    fun parseChangeSet(text: String): ChangeSet = guard {
        val o = JSONObject(text)
        val arr = o.getJSONArray("changes")
        val changes = (0 until arr.length()).map { i -> parseChange(arr.getJSONObject(i)) }
        ChangeSet(
            schemaVersion = o.getInt("schemaVersion"),
            since = o.getLong("since"),
            revision = o.getLong("revision"),
            hasMore = o.optBoolean("hasMore", false),
            changes = changes,
        )
    }

    private fun parseChange(o: JSONObject): RemoteChange {
        val type = o.getString("entityType")
        val operation = o.getString("operation")
        val payload = if (o.isNull("payload")) null else o.getJSONObject("payload")
        return RemoteChange(
            revision = o.getLong("revision"),
            entityType = type,
            entityId = o.getString("entityId"),
            operation = operation,
            entityRevision = o.optInt("entityRevision", 0),
            checksum = o.str("checksum"),
            payload = when {
                operation == Operation.TOMBSTONE -> RemoteTombstone(
                    reason = payload?.str("reason"),
                    legacyLocalId = payload?.takeIf { it.has("legacyLocalId") && !it.isNull("legacyLocalId") }?.optLong("legacyLocalId"),
                )
                payload == null -> null
                else -> parsePayload(type, payload)
            },
        )
    }

    private fun parsePayload(type: String, p: JSONObject): RemotePayload? = when (type) {
        EntityType.POST -> RemotePost(
            postId = p.getString("postId"),
            topicId = p.str("topicId"),
            section = p.str("section") ?: "POSTS",
            type = p.str("type") ?: "ARTICLE",
            title = p.getString("title"),
            body = p.str("body").orEmpty(),
            category = p.str("category"),
            language = p.str("language") ?: "ar",
            source = p.str("source"),
            author = p.str("author"),
            reference = p.str("reference"),
            grade = p.str("grade"),
            thumbnailUrl = p.str("thumbnailUrl"),
            videoUrl = p.str("videoUrl"),
            videoSha256 = p.str("videoSha256"),
            videoSizeBytes = p.lng("videoSizeBytes"),
            notificationEligible = p.optBoolean("notificationEligible", false),
            publishedAtMs = instant(p.str("publishedAt")),
            expiresAtMs = p.str("expiresAt")?.let { instant(it) },
            sortOrder = p.optInt("sortOrder", 0),
            postRevision = p.getInt("postRevision"),
            legacyLocalId = p.lng("legacyLocalId"),
            attachments = attachments(p),
        )
        EntityType.TOPIC -> RemoteTopic(
            topicId = p.getString("topicId"),
            section = p.str("section") ?: "POSTS",
            title = p.getString("title"),
            currentVersion = p.str("currentVersion"),
            description = p.str("description"),
            status = p.str("status") ?: "PUBLISHED",
            sortOrder = p.optInt("sortOrder", 0),
            updatedAtMs = instant(p.str("updatedAt")),
        )
        EntityType.REPOST -> RemoteRepost(
            eventId = p.getString("eventId"),
            postId = p.getString("postId"),
            reason = p.str("reason") ?: "repost",
            createdAtMs = instant(p.str("createdAt")),
        )
        EntityType.MEDIA -> RemoteMedia(
            mediaId = p.getString("mediaId"),
            postId = p.getString("postId"),
            kind = p.str("kind") ?: "VIDEO",
            url = p.getString("url"),
            sha256 = p.getString("sha256"),
            sizeBytes = p.lng("sizeBytes") ?: 0L,
        )
        else -> null // unknown entity type from a newer server: skipped by the planner
    }

    private fun attachments(p: JSONObject): List<RemoteAttachment> {
        val arr = p.optJSONArray("attachments") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONObject(i) ?: return@mapNotNull null
            val kind = a.str("kind")?.takeIf { it == "IMAGE" || it == "AUDIO" } ?: return@mapNotNull null
            RemoteAttachment(
                mediaId = a.getString("mediaId"), kind = kind, sortOrder = a.optInt("sortOrder", i),
                primary = a.optBoolean("primary", false), altText = a.str("altText"), caption = a.str("caption"),
                transcript = a.str("transcript"), width = a.lng("width")?.toInt(), height = a.lng("height")?.toInt(),
                durationSec = a.lng("durationSec")?.toInt(), mime = a.str("mime"),
            )
        }
    }

    private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.lng(key: String): Long? = if (isNull(key)) null else getLong(key)

    private fun instant(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        return try {
            Instant.parse(text).toEpochMilli()
        } catch (e: DateTimeParseException) {
            throw InvalidChangeSetException("bad timestamp: $text")
        }
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: JSONException) {
        throw InvalidChangeSetException("malformed JSON: ${e.message}")
    }
}
