package com.wadhakkir.feature.reminder.data

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.reminder.domain.NotificationCandidate

/**
 * Bridges the offline content library (Posts, Intention, Good Character) into the general-reminder
 * candidate pool consumed by [com.wadhakkir.feature.reminder.domain.NotificationContentSelector].
 *
 * Each eligible content item becomes a typed [NotificationCandidate] carrying its own title, a
 * short one/two-line body and a deep-link to its exact detail page (`content/{id}`), so a reminder
 * can open the precise item and never a generic home screen. Only items the owner opted in
 * (`notifyEligible`) and that have a usable body are offered — never an empty/placeholder item.
 * The source type is preserved per the content-and-notification policy; the 100-sentence catalog
 * stays a separate source and is NOT produced here.
 */
class ContentNotificationProvider(private val repository: ContentLibraryRepository) {

    suspend fun candidates(): List<NotificationCandidate> =
        repository.notifyEligibleItems().mapNotNull { it.toCandidate() }

    private fun ContentItemEntity.toCandidate(): NotificationCandidate? {
        val title = titleAr.trim()
        val body = shortBody(this)
        if (title.isBlank() || body.isBlank()) return null // never send an empty/placeholder item
        return NotificationCandidate(
            ref = "CONTENT:$id",
            type = sectionType(section),
            topicId = topicId,
            title = title,
            body = body,
            route = "content/$id", // matches navigation Routes.contentDetail(id)
        )
    }

    private fun shortBody(item: ContentItemEntity): String {
        val raw = item.bodyAr?.takeIf { it.isNotBlank() }
            ?: item.sourceAr?.takeIf { it.isNotBlank() }
            ?: item.authorAr?.takeIf { it.isNotBlank() }
            ?: return ""
        val oneLine = raw.replace(WHITESPACE, " ").trim()
        return if (oneLine.length > MAX_BODY) oneLine.take(MAX_BODY - 1).trimEnd() + "…" else oneLine
    }

    /** A stable, policy-visible source type used for notification diversity (not a UI label). */
    private fun sectionType(section: String): String = when (section) {
        ContentSection.POSTS.name -> "POST"
        ContentSection.INTENTION.name -> "INTENTION"
        ContentSection.CHARACTER.name -> "CHARACTER"
        else -> section
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        const val MAX_BODY = 140
    }
}
