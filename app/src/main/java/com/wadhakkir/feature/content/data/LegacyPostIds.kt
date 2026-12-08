package com.wadhakkir.feature.content.data

import java.security.MessageDigest

/**
 * Server identity of the posts the app has always bundled.
 *
 * The content backend imported each bundled post with a deterministic id,
 * `Uuid::fromName('post-' . legacyLocalId)` (backend/src/Uuid.php). The app computes the same id
 * offline, so a bundled row and its server copy are recognised as ONE post by identity, never by
 * comparing titles or text.
 */
object LegacyPostIds {
    /** Same algorithm as the PHP: sha1("wadhakkir-legacy:post-<id>") formatted as a v5-style UUID. */
    fun serverIdOf(legacyLocalId: Long): String {
        val h = MessageDigest.getInstance("SHA-1")
            .digest("wadhakkir-legacy:post-$legacyLocalId".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val variant = (h.substring(16, 18).toInt(16) and 0x3f) or 0x80
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-5${h.substring(13, 16)}-" +
            "%02x".format(variant) + "${h.substring(18, 20)}-${h.substring(20, 32)}"
    }

    /** Server id -> bundled row id, for every row the app has ever bundled. */
    val BY_SERVER_ID: Map<String, Long> by lazy {
        ContentItemEntity.LEGACY_SEED_IDS.associateBy { serverIdOf(it) }
    }
}
