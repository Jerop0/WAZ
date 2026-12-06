package com.wadhakkir.feature.reminder.domain

/**
 * Maps a stored content item to its primary notification category. An explicit `notifyCategory`
 * from the content platform always wins; otherwise the category is derived from the item's section
 * and topic so bundled content needs no migration of its own.
 */
object ContentCategoryMapper {
    const val TOPIC_DEATH = "death_hereafter"
    const val TOPIC_REPENTANCE = "repentance_istighfar"
    const val TOPIC_PROVISION = "provision_trust"

    fun categoryOf(section: String, topicId: String?, explicit: String?): RotationCategory {
        RotationCategory.parse(explicit)?.let { return it }
        return when {
            section == "INTENTION" -> RotationCategory.INTENTION
            section == "PRAYER_LEARNING" -> RotationCategory.PRAYER
            topicId == TOPIC_DEATH -> RotationCategory.HEREAFTER
            // Repentance and istighfar are themselves remembrance.
            topicId == TOPIC_REPENTANCE -> RotationCategory.ADHKAR
            topicId == TOPIC_PROVISION -> RotationCategory.WORK_RIZQ
            // Good character and any new data-driven topic: useful everyday-life content.
            else -> RotationCategory.WORK_RIZQ
        }
    }
}
