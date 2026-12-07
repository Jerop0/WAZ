package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.ContentCategoryMapper
import com.wadhakkir.feature.reminder.domain.RotationCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ContentCategoryMapperTest {
    @Test
    fun everyPublishedPostIsThePostSourceWhateverItsTopic() {
        assertEquals(RotationCategory.POST, ContentCategoryMapper.categoryOf("POSTS", "death_hereafter", null))
        assertEquals(RotationCategory.POST, ContentCategoryMapper.categoryOf("POSTS", "provision_trust", null))
        assertEquals(RotationCategory.POST, ContentCategoryMapper.categoryOf("POSTS", "brand_new_topic", null))
        // Even an explicit platform category does not reclassify an editorial post.
        assertEquals(RotationCategory.POST, ContentCategoryMapper.categoryOf("POSTS", "death_hereafter", "prayer"))
    }

    @Test
    fun explicitCategoryWinsForNonPostSections() {
        assertEquals(RotationCategory.HEREAFTER, ContentCategoryMapper.categoryOf("CHARACTER", "character", "hereafter"))
    }

    @Test
    fun nonPostSectionsMapToTheirNaturalCategory() {
        assertEquals(RotationCategory.INTENTION, ContentCategoryMapper.categoryOf("INTENTION", "intention", null))
        assertEquals(RotationCategory.WORK_RIZQ, ContentCategoryMapper.categoryOf("CHARACTER", "character", null))
        assertEquals(RotationCategory.PRAYER, ContentCategoryMapper.categoryOf("PRAYER_LEARNING", null, null))
        assertEquals(RotationCategory.HEREAFTER, ContentCategoryMapper.categoryOf("CHARACTER", "death_hereafter", null))
    }

    @Test
    fun unknownDataDrivenTopicDefaultsToUsefulLifeContentNotIntention() {
        assertEquals(RotationCategory.WORK_RIZQ, ContentCategoryMapper.categoryOf("CHARACTER", "brand_new_topic", "garbage"))
    }
}
