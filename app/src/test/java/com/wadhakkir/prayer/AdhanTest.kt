package com.wadhakkir.prayer

import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanDue
import com.wadhakkir.feature.prayer.domain.AdhanPolicy
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.MuezzinVoice
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AdhanTest {
    private val day = listOf(PrayerName.FAJR to 5L, PrayerName.DHUHR to 12L, PrayerName.ASR to 15L, PrayerName.MAGHRIB to 17L, PrayerName.ISHA to 19L)
        .map { (prayer, hour) -> AdhanDue(prayer, hour * 3_600_000L) }
    private val on = AdhanSettings(enabled = true)
    private fun hour(h: Long) = h * 3_600_000L

    @Test
    fun everyPrayerIsAnnouncedWithoutASoundFromTheStart() {
        val defaults = AdhanSettings()
        assertTrue(defaults.enabled)
        assertEquals(SoundChoice.SILENT, defaults.at)
        assertEquals(SoundChoice.SILENT, defaults.before)
        assertEquals("بدون صوت", defaults.at.labelAr)
        PrayerName.entries.forEach { assertTrue(defaults.isOn(it)) }
    }

    @Test
    fun onlyEnabledPrayersAreScheduledAndOnlyInTheFuture() {
        assertEquals(PrayerName.FAJR, AdhanPolicy.next(day, on, 0L)?.prayer)
        assertEquals(PrayerName.DHUHR, AdhanPolicy.next(day, on, hour(5))?.prayer) // the one firing now is not re-armed
        val someOff = on.copy(prayers = setOf(PrayerName.MAGHRIB))
        assertEquals(PrayerName.MAGHRIB, AdhanPolicy.next(day, someOff, hour(6))?.prayer)
        assertNull(AdhanPolicy.next(day, someOff, hour(18)))
        assertNull(AdhanPolicy.next(day, on.copy(prayers = emptySet()), 0L))
    }

    @Test
    fun changedPrayerTimesMoveTheNextAdhan() {
        val later = day.map { if (it.prayer == PrayerName.DHUHR) it.copy(atMs = it.atMs + 5 * 60_000L) else it }
        assertEquals(hour(12) + 5 * 60_000L, AdhanPolicy.next(later, on, hour(11))?.atMs)
    }

    @Test
    fun aMissedAdhanIsNeverPlayedLater() {
        assertFalse(DeliveryPolicy.isTooLate(hour(5), hour(5) + 9 * 60_000L, AdhanPolicy.MAX_LATE_MS))
        assertTrue(DeliveryPolicy.isTooLate(hour(5), hour(5) + 11 * 60_000L, AdhanPolicy.MAX_LATE_MS))
    }

    @Test
    fun aRecordingBecomesTheFirstWordsOfTheSameVoiceWheneverItCannotOrShouldNotPlay() {
        for (sound in AlertSound.entries.filter { it.played }) for (voice in listOf(null) + MuezzinVoice.entries) {
            val adhan = SoundChoice(sound, voice = voice)
            fun choose(recording: Boolean = true, audible: Boolean = true, start: Boolean = true) = AdhanPolicy.presentation(adhan, recording, audible, start, true)
            val first = SoundChoice(AlertSound.TAKBIR, voice = voice)
            assertEquals(adhan, choose())
            assertEquals(first, choose(recording = false))
            assertEquals(first, choose(audible = false))
            assertEquals(first, choose(start = false))
        }
        assertEquals(SoundChoice.SILENT, AdhanPolicy.presentation(SoundChoice.SILENT, true, true, true, true))
    }

    @Test
    fun aSoundFileOfThePhoneThatIsGoneIsSilenceAndNeverAnotherSound() {
        val own = SoundChoice(AlertSound.DEVICE, "0123456789abcdef.ogg", "نغمتي")
        assertEquals(own, AdhanPolicy.presentation(own, true, true, true, fileReady = true))
        assertEquals(SoundChoice.SILENT, AdhanPolicy.presentation(own, true, true, true, fileReady = false))
    }

    private fun row(id: String, fajr: Boolean = false, license: String = "CC0") =
        """{"id":"$id","titleAr":"t","assetPath":"adhan/$id.ogg","fajrOnly":$fajr,"creator":"c","source":"s","license":"$license"}"""

    @Test
    fun aRecordingWithoutALicenceIsNotPlayable() {
        val catalog = AdhanCatalog.parse("""{"recordings":[${row("a", license = " ")},${row("b")},{"id":"c"}]}""")
        assertEquals(listOf("b"), catalog.recordings.map { it.id })
        assertTrue(AdhanCatalog.parse("{}").recordings.isEmpty())
    }

    @Test
    fun theFajrRecordingIsOnlyTheWholeAdhanOfFajr() {
        val catalog = AdhanCatalog.parse("""{"recordings":[${row("fajr", fajr = true)},${row("general_malmo_2012")},${row("general_adam_cc0")}]}""")
        val adam = SoundChoice(AlertSound.ADHAN, voice = MuezzinVoice.ADAM)
        assertEquals("fajr", catalog.recordingFor(PrayerName.FAJR, adam)?.id)
        assertEquals("the shorter ones keep the chosen voice", "general_adam_cc0", catalog.recordingFor(PrayerName.FAJR, SoundChoice(AlertSound.SHORT, voice = MuezzinVoice.ADAM))?.id)
        assertEquals("general_adam_cc0", catalog.recordingFor(PrayerName.ASR, adam)?.id)
        assertEquals("general_malmo_2012", catalog.recordingFor(PrayerName.ASR, SoundChoice(AlertSound.ADHAN))?.id)
        assertNull(AdhanCatalog(catalog.recordings.filter { it.fajrOnly }).recordingFor(PrayerName.ISHA, adam))
    }

    /** Guards the bundle: every audio file needs a complete catalog row, and every row needs its file. */
    @Test
    fun everyBundledRecordingIsDocumentedAndPresent() {
        val dir = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }
        val text = File(dir, AdhanCatalog.ASSET_PATH).readText()
        val catalog = AdhanCatalog.parse(text)
        val rows = org.json.JSONObject(text).getJSONArray("recordings").length()
        assertEquals("a row is missing its provenance", rows, catalog.recordings.size)
        val audio = File(dir, "adhan").listFiles().orEmpty().filter { it.extension != "json" }.map { "adhan/${it.name}" }.toSet()
        assertEquals(audio, catalog.recordings.map { it.assetPath }.toSet())
        // Every file is the one that was checked and licensed: its checksum and attribution are recorded.
        catalog.recordings.forEach { r ->
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(File(dir, r.assetPath).readBytes())
            assertEquals(r.id, r.sha256, digest.joinToString("") { "%02x".format(it) })
            assertTrue(r.id, r.attributionAr.isNotBlank())
        }
    }

    @Test
    fun everyVoiceHasItsRecordingAndTheFajrOneIsNeverUsedForAnotherPrayer() {
        val dir = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }
        val catalog = AdhanCatalog.parse(File(dir, AdhanCatalog.ASSET_PATH).readText())
        assertEquals("fajr_malmo_2012", catalog.recordingFor(PrayerName.FAJR, SoundChoice(AlertSound.ADHAN))?.id)
        for (voice in MuezzinVoice.entries) for (prayer in PrayerName.entries - PrayerName.FAJR) {
            val chosen = catalog.recordingFor(prayer, SoundChoice(AlertSound.ADHAN, voice = voice))!!
            assertEquals(voice.recordingId, chosen.id)
            assertFalse(chosen.fajrOnly)
        }
    }

    @Test
    fun everyPrayerOfEveryDayHasItsOwnNotification() {
        val ids = (0L..400L).flatMap { day -> PrayerName.entries.map { AdhanPolicy.notificationId(it, 20_000 + day) } }
        assertEquals(ids.size, ids.toSet().size)
        assertFalse(2101 in ids) // reserved for the playing service
    }

    @Test
    fun aZeroMinuteReminderMergesIntoTheAdhanOnlyForPrayersWithAnAdhan() {
        val adhan = on.copy(prayers = setOf(PrayerName.FAJR))
        assertTrue(AdhanPolicy.mergesAdvanceReminder(true, 0, adhan, PrayerName.FAJR))
        assertFalse(AdhanPolicy.mergesAdvanceReminder(true, 0, adhan, PrayerName.DHUHR)) // no alert at its time: reminder stays
        assertFalse(AdhanPolicy.mergesAdvanceReminder(true, 10, adhan, PrayerName.FAJR)) // ten minutes before: both
        assertFalse(AdhanPolicy.mergesAdvanceReminder(false, 0, adhan, PrayerName.FAJR))
        assertFalse(AdhanPolicy.mergesAdvanceReminder(true, 0, AdhanSettings(enabled = false), PrayerName.FAJR))
    }
}
