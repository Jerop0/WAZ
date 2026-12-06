package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.ContentCategoryMapper
import com.wadhakkir.feature.reminder.domain.RotationCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ContentCategoryMapperTest {
    @Test
    fun explicitCategoryFromTheContentPlatformWins() {
        assertEquals(
            RotationCategory.PRAYER,
            ContentCategoryMapper.categoryOf("POSTS", "death_hereafter", "prayer"),
        )
    }

    @Test
    fun bundledTopicsMapToTheirNaturalCategory() {
        assertEquals(RotationCategory.HEREAFTER, ContentCategoryMapper.categoryOf("POSTS", "death_hereafter", null))
        assertEquals(RotationCategory.ADHKAR, ContentCategoryMapper.categoryOf("POSTS", "repentance_istighfar", null))
        assertEquals(RotationCategory.WORK_RIZQ, ContentCategoryMapper.categoryOf("POSTS", "provision_trust", null))
        assertEquals(RotationCategory.INTENTION, ContentCategoryMapper.categoryOf("INTENTION", "intention", null))
        assertEquals(RotationCategory.WORK_RIZQ, ContentCategoryMapper.categoryOf("CHARACTER", "character", null))
        assertEquals(RotationCategory.PRAYER, ContentCategoryMapper.categoryOf("PRAYER_LEARNING", null, null))
    }

    @Test
    fun unknownDataDrivenTopicDefaultsToUsefulLifeContentNotIntention() {
        assertEquals(RotationCategory.WORK_RIZQ, ContentCategoryMapper.categoryOf("POSTS", "brand_new_topic", "garbage"))
    }
}
