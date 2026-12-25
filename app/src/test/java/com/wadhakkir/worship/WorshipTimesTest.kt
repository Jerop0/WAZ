package com.wadhakkir.worship

import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.worship.domain.WorshipTimes
import com.wadhakkir.notice.NoticeComposerTest
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorshipTimesTest {
    private val library by lazy { NoticeComposerTest.bundledLibrary() }

    @Test fun libraryPostsHaveUniqueStableIds() {
        val posts = LibraryPosts.items(library)
        assertEquals(posts.size, posts.map { it.id }.toSet().size)
        assertTrue(posts.size > 250)
        assertTrue(posts.all { it.notifyEligible && LibraryPosts.isLibraryPost(it.id) && !it.bodyAr.isNullOrBlank() })
    }

    @Test fun lastThirdComesFromMaghribToFajrNotAFixedMidnight() {
        val zone = ZoneId.of("Africa/Cairo")
        val winter = PrayerTimes.night(LocalDate.of(2026, 1, 10), zone, sunset = 17 * 60 + 10, isha = 18 * 60 + 35, dawn = 5 * 60 + 20)!!
        val summer = PrayerTimes.night(LocalDate.of(2026, 1, 10), zone, sunset = 19 * 60 + 50, isha = 21 * 60 + 15, dawn = 3 * 60 + 15)!!
        assertEquals(1 * 60 + 16, winter.lastThird) // 12 h 10 min night: a third is 4 h 03 min 20 s, so 01:16:40
        assertNotEquals(winter.lastThird, summer.lastThird)
    }

    @Test fun preparationOptionsMigrateTheOldSlider() {
        assertEquals(5, WorshipTimes.nearestPreparation(0))
        assertEquals(10, WorshipTimes.nearestPreparation(12))
        assertEquals(15, WorshipTimes.nearestPreparation(13))
        assertEquals(30, WorshipTimes.nearestPreparation(45))
        assertEquals("١٠ دقائق", WorshipTimes.minutesPhraseAr(10) { n -> n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("") })
        assertEquals("15 دقيقة", WorshipTimes.minutesPhraseAr(15))
    }
}
