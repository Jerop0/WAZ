package com.wadhakkir.feature.reminder.domain

/**
 * Maps a stored content item to its notification category.
 *
 * Every item of the POSTS section is an editorial post and counts as [RotationCategory.POST],
 * whatever its subject topic (the topic stays separate metadata used for cooldowns). For the other
 * sections an explicit `notifyCategory` from the content platform wins; otherwise the category is
 * derived from section and topic so bundled content needs no migration of its own.
 */
object ContentCategoryMapper {
    const val TOPIC_DEATH = "death_hereafter"
    const val TOPIC_REPENTANCE = "repentance_istighfar"
    const val TOPIC_PROVISION = "provision_trust"

    fun categoryOf(section: String, topicId: String?, explicit: String?): RotationCategory {
        if (section == "POSTS") return RotationCategory.POST
        RotationCategory.parse(explicit)?.let { return it }
        return when {
            section == "INTENTION" -> RotationCategory.INTENTION
            section == "PRAYER_LEARNING" -> RotationCategory.PRAYER
            topicId == TOPIC_DEATH -> RotationCategory.HEREAFTER
            topicId == TOPIC_REPENTANCE -> RotationCategory.ADHKAR
            topicId == TOPIC_PROVISION -> RotationCategory.WORK_RIZQ
            // Good character and any new data-driven topic: useful everyday-life content.
            else -> RotationCategory.WORK_RIZQ
        }
    }
}
