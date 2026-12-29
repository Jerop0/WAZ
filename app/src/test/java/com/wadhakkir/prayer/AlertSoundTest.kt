package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertMode
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.MuezzinVoice
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoftStart
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundGroup
import com.wadhakkir.feature.prayer.domain.SoundMoment
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sounds of the two alerts of a prayer: silent first, and a channel of its own for each choice. */
class AlertSoundTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val own = SoundChoice(AlertSound.DEVICE, "0123456789abcdef.ogg", "نغمتي")

    @Test
    fun withoutASoundIsTheFirstChoiceAndTheDefault() {
        assertEquals(SoundGroup.NONE, SoundGroup.entries.first())
        assertEquals("بدون صوت", SoundGroup.entries.first().labelAr)
        assertEquals(SoundChoice.SILENT, SoundChoice())
        for (moment in SoundMoment.entries) for (prayer in PrayerName.entries) assertEquals(SoundChoice.SILENT, AdhanSettings().soundOf(moment, prayer))
    }

    @Test
    fun aSavedChoiceThatCannotBeReadIsSilent() {
        listOf(null, "", "TONE", "wa_chime", "DEVICE|../../x.ogg|a", "FULL").forEach { assertEquals("$it", SoundChoice.SILENT, SoundChoice.parse(it)) }
        for (choice in AlertSound.entries.filter { it != AlertSound.DEVICE }.map { SoundChoice(it) } + own + MuezzinVoice.entries.map { SoundChoice(AlertSound.SHORT, voice = it) }) assertEquals(choice, SoundChoice.parse(choice.stored))
        assertEquals("a voice that is gone", SoundChoice(AlertSound.ADHAN), SoundChoice.parse("ADHAN|gone"))
        assertEquals("a tone has no voice", SoundChoice(AlertSound.NOOR), SoundChoice.parse("NOOR|adam"))
    }

    /** Android never changes the sound of a channel that exists, so two sounds may not share one. */
    @Test
    fun eachChoiceHasItsOwnChannelAPhoneSoundIncluded() {
        val choices = AlertSound.entries.filter { it != AlertSound.DEVICE && !it.played }.map { SoundChoice(it) } + SoundChoice(AlertSound.TAKBIR, voice = MuezzinVoice.ADAM) + SoundChoice(AlertSound.ADHAN) + own + own.copy(file = "fedcba9876543210.mp3")
        val ids = SoundMoment.entries.flatMap { m -> choices.flatMap { c -> listOf(PrayerChannels.id(m, c), PrayerChannels.id(m, c, asAlarm = true)) } }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(PrayerChannels.needed(AdhanSettings(at = own), QuietAlert.NONE).any { it.id == PrayerChannels.id(SoundMoment.AT, own) && it.sound == own })
    }

    @Test
    fun onlyTheTwoAlertsOfAPrayerNeedAChannelAtTheStart() {
        val start = PrayerChannels.needed(AdhanSettings(), QuietAlert.NONE)
        assertEquals(SoundMoment.entries.toList(), start.map { it.moment })
        assertTrue(start.all { it.sound == SoundChoice.SILENT && !it.asAlarm })
    }

    @Test
    fun aSoundOfItsOwnCountsOnlyInTheCustomMode() {
        val s = AdhanSettings(at = SoundChoice(AlertSound.NOOR), atSounds = mapOf(PrayerName.FAJR to SoundChoice(AlertSound.TAKBIR)))
        assertEquals(AlertSound.NOOR, s.soundOf(SoundMoment.AT, PrayerName.FAJR).sound)
        assertEquals(AlertSound.TAKBIR, s.copy(custom = true).soundOf(SoundMoment.AT, PrayerName.FAJR).sound)
        assertEquals(AlertSound.NOOR, s.copy(custom = true).soundOf(SoundMoment.AT, PrayerName.ASR).sound)
    }

    @Test
    fun theModeSaysWhatIsReallySwitchedOn() {
        val all = PrayerName.entries.toSet()
        assertEquals(AlertMode.USUAL, AlertMode.of(all, all, custom = false))
        assertEquals(AlertMode.CALM, AlertMode.of(all, emptySet(), custom = false))
        assertEquals(AlertMode.CUSTOM, AlertMode.of(all - PrayerName.FAJR, all, custom = false))
    }

    @Test
    fun everyNamedSoundIsInTheAppAndTheOldOneIsGone() {
        val raw = File(main, "res/raw").listFiles().orEmpty().map { it.nameWithoutExtension }.toSet()
        val named = AlertSound.entries.mapNotNull { it.raw } + MuezzinVoice.entries.map { it.takbir }
        named.forEach { assertTrue(it, it in raw) }
        val kept = File(main, "res/raw/keep.xml").readText()
        named.forEach { assertTrue("$it is found by its name only, so it must be kept", "@raw/$it" in kept) }
        assertFalse("wa_chime" in raw)
    }

    @Test
    fun sunriseAndTheNightHaveOnlyQuietSounds() {
        assertTrue(AlertSound.QUIET.none { it.voiced || it.played || it == AlertSound.DEVICE })
        assertEquals(AlertSound.NONE, AlertSound.QUIET.first())
        assertTrue(AlertSound.NAQRA in AlertSound.QUIET)
    }

    @Test
    fun theThreeLengthsOfOneRecordingGrow() {
        for (voice in MuezzinVoice.entries) {
            val four = SoundChoice(AlertSound.TAKBIR_FOUR, voice = voice).untilMs!!
            val short = SoundChoice(AlertSound.SHORT, voice = voice).untilMs!!
            assertTrue(four in 15_000 until short)
            assertEquals("the whole one plays to its end", null, SoundChoice(AlertSound.ADHAN, voice = voice).untilMs)
        }
    }

    @Test
    fun eachPrayerMayHaveItsOwnMinutes() {
        val place = com.wadhakkir.feature.prayer.data.PrayerLocation(advanceMinutes = 10, advanceOwn = mapOf(PrayerName.FAJR to 30))
        assertEquals(listOf(30, 10), listOf(PrayerName.FAJR, PrayerName.ASR).map(place::minutesBefore))
    }

    @Test
    fun theAdhanBeginsSoftAndOnlyRises() {
        val levels = (0..SoftStart.STEPS).map(SoftStart::level)
        assertTrue(levels.first() < 0.1f)
        assertEquals(1f, levels.last(), 0.001f)
        assertEquals(levels.sorted(), levels)
    }
}
