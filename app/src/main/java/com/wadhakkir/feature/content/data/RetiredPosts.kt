package com.wadhakkir.feature.content.data

/** Posts that the app once bundled and that the owner removed. They are never seeded or taken from the server again. */
object RetiredPosts {
    /** «الموت والآخرة» and «الاستعداد للموت», each only a video. */
    val BUNDLED_VIDEOS: Set<Long> = setOf(1003L, 1004L)

    private val serverIds: Set<String> by lazy { BUNDLED_VIDEOS.map { LegacyPostIds.serverIdOf(it) }.toSet() }

    fun isRetired(serverId: String): Boolean = serverId in serverIds
}
