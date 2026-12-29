package com.wadhakkir.update

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** An update is installed only when everything about it is right, and only at a quiet time. */
class UpdateRulesTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private fun ms(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val data = ByteArray(300_000) { (it * 31).toByte() }
    private val info = UpdateInfo(7, "1.2.0", 26, data.size.toLong(), sha(data), "https://wazaker.amporia.net/api/v1/app/file/7", listOf("سطر"))
    private val installed = ApkIdentity("com.wadhakkir", 6, setOf("ours"))
    private val good = ApkIdentity("com.wadhakkir", 7, setOf("ours"))
    private val folder = File.createTempFile("updates", "").let { it.delete(); it.mkdirs(); it }
    private val target = File(folder, "7.apk")

    @After
    fun clean() { folder.deleteRecursively() }

    @Test
    fun onlyAFileThatIsRightInEveryWayIsInstalled() {
        assertNull(UpdateRules.refusal(info, info.sha256, good, installed, null))
        assertEquals(Refusal.WRONG_HASH, UpdateRules.refusal(info, "0".repeat(64), good, installed, null))
        assertEquals(Refusal.UNREADABLE, UpdateRules.refusal(info, info.sha256, null, installed, null))
        assertEquals(Refusal.OTHER_PACKAGE, UpdateRules.refusal(info, info.sha256, good.copy(packageName = "com.other"), installed, null))
        assertEquals(Refusal.NOT_NEWER, UpdateRules.refusal(info, info.sha256, good.copy(versionCode = 6), installed, null))
        assertEquals(Refusal.NOT_NEWER, UpdateRules.refusal(info, info.sha256, good.copy(versionCode = 5), installed, null))
        assertEquals("not the version that was promised", Refusal.NOT_NEWER, UpdateRules.refusal(info, info.sha256, good.copy(versionCode = 8), installed, null))
        assertEquals(Refusal.OTHER_CERTIFICATE, UpdateRules.refusal(info, info.sha256, good.copy(certificates = setOf("theirs")), installed, null))
        assertEquals(Refusal.OTHER_CERTIFICATE, UpdateRules.refusal(info, info.sha256, good.copy(certificates = setOf("ours", "theirs")), installed, null))
        assertEquals(Refusal.OTHER_CERTIFICATE, UpdateRules.refusal(info, info.sha256, good.copy(certificates = emptySet()), installed.copy(certificates = emptySet()), null))
        assertEquals(Refusal.NOT_HTTPS, UpdateRules.refusal(info.copy(url = "http://wazaker.amporia.net/x"), info.sha256, good, installed, null))
    }

    @Test
    fun anAnswerThatIsNotCompleteOffersNothing() {
        val json = """{"versionCode":7,"versionName":"1.2.0","minSdk":26,"size":10,"sha256":"${"a".repeat(64)}","url":"https://x/y","notesAr":["١","٢","٣","٤"]}"""
        assertEquals(3, UpdateInfo.parse(json)!!.notesAr.size)
        assertNull(UpdateInfo.parse("{}"))
        assertNull(UpdateInfo.parse("<html>"))
        assertNull(UpdateInfo.parse(json.replace("a".repeat(64), "a")))
        assertNull(UpdateInfo.parse(json.replace("\"size\":10", "\"size\":0")))
    }

    @Test
    fun onlyANewerVersionThatFitsThePhoneIsWanted() {
        assertTrue(UpdateRules.wanted(info, 6, 34))
        assertFalse(UpdateRules.wanted(info, 7, 34))
        assertFalse(UpdateRules.wanted(info, 6, 25))
    }

    private val prayers = listOf("2026-12-30T05:15", "2026-12-30T12:00", "2026-12-30T14:50", "2026-12-30T17:05", "2026-12-30T18:25").map(::ms)

    @Test
    fun nothingIsInstalledNearAPrayerOrWhileThePhoneIsUsed() {
        fun may(at: String, open: Boolean = false, sound: Boolean = false, soon: Boolean = false) = UpdateRules.mayInstall(ms(at), zone, prayers, open, sound, soon)
        assertTrue(may("2026-12-30T02:00"))
        assertFalse(may("2026-12-30T02:00", open = true))
        assertFalse(may("2026-12-30T02:00", sound = true))
        assertFalse("the day is not for updates", may("2026-12-30T10:00"))
        assertTrue("unless the person asked", may("2026-12-30T10:00", soon = true))
        assertFalse(may("2026-12-30T11:31", soon = true))
        assertFalse(may("2026-12-30T12:29", soon = true))
        assertTrue(may("2026-12-30T12:30", soon = true))
        assertTrue(may("2026-12-30T11:30", soon = true))
        assertFalse(may("2026-12-30T12:00", open = true, soon = true))
    }

    @Test
    fun theNextTryIsTheNightOrTheEndOfThePrayersHalfHour() {
        assertEquals(ms("2026-12-31T01:00"), UpdateRules.nextTry(ms("2026-12-30T10:00"), zone, prayers, soon = false))
        assertEquals(ms("2026-12-30T01:00"), UpdateRules.nextTry(ms("2026-12-30T00:20"), zone, prayers, soon = false))
        assertEquals(ms("2026-12-30T12:30"), UpdateRules.nextTry(ms("2026-12-30T11:45"), zone, prayers, soon = true))
        assertTrue(UpdateRules.nextTry(ms("2026-12-30T02:00"), zone, prayers, soon = false) > ms("2026-12-30T02:00"))
    }

    // ---- the download ----------------------------------------------------------------------------------------------

    @Test
    fun aBrokenDownloadIsContinuedWhereItStopped() {
        val asked = mutableListOf<Long>()
        fun half(from: Long): Piece {
            asked += from
            return Piece(from, ByteArrayInputStream(data, from.toInt(), if (from == 0L) 100_000 else data.size))
        }
        assertThrows(IOException::class.java) { UpdateDownload.fetch(info, target, { _, from -> half(from) }) }
        assertFalse(target.exists())
        assertEquals(info.sha256, UpdateDownload.fetch(info, target, { _, from -> half(from) }))
        assertEquals(listOf(0L, 100_000L), asked)
        assertTrue(target.readBytes().contentEquals(data))
    }

    @Test
    fun aServerThatCannotContinueStartsAgain() {
        File(target.path + ".part").writeBytes(ByteArray(50_000))
        assertEquals(info.sha256, UpdateDownload.fetch(info, target, { _, _ -> Piece(0, ByteArrayInputStream(data)) }))
    }

    @Test
    fun withoutInternetNothingIsKeptAsReady() {
        assertThrows(IOException::class.java) { UpdateDownload.fetch(info, target, { _, _ -> throw IOException("no route") }) }
        assertFalse(target.exists())
    }

    @Test
    fun aFileLongerThanPromisedIsRefused() {
        val endless = object : InputStream() { override fun read() = 1; override fun read(b: ByteArray, off: Int, len: Int) = len }
        assertThrows(IOException::class.java) { UpdateDownload.fetch(info, target, { _, _ -> Piece(0, endless) }) }
        assertFalse(target.exists())
        assertTrue(File(target.path + ".part").length() <= info.size)
    }

    @Test
    fun onlyTheTestBuildAcceptsAnAddressWithoutACertificate() {
        assertFalse(UpdateRules.addressAllowed("http://10.0.2.2:8099/x", null))
        assertTrue(UpdateRules.addressAllowed("http://10.0.2.2:8099/x", "http://10.0.2.2:8099"))
        assertFalse(UpdateRules.addressAllowed("http://other/x", "http://10.0.2.2:8099"))
    }

    @Test
    fun theServerIsAskedOnceAnHour() {
        val now = ms("2026-12-29T10:00")
        assertTrue(UpdateRules.mayLook(now, 0))
        assertFalse(UpdateRules.mayLook(now, now - 59 * 60_000L))
        assertTrue(UpdateRules.mayLook(now, now - 60 * 60_000L))
        assertTrue("a clock that went back", UpdateRules.mayLook(now, now + 60_000L))
    }

    @Test
    fun theSheetComesOnlyWhenNothingIsInTheWay() {
        val now = ms("2026-12-29T10:00")
        fun may(later: Pair<Long, Long>? = null, today: Long = 100, prayers: List<Long> = emptyList(), adhan: Boolean = false, mushaf: Boolean = false, notice: Boolean = false) =
            UpdateRules.mayOffer(info, later, today, now, prayers, adhan, mushaf, notice)
        assertTrue(may())
        assertFalse(may(adhan = true))
        assertFalse(may(mushaf = true))
        assertFalse(may(notice = true))
        assertFalse("ten minutes before a prayer", may(prayers = listOf(now + 10 * 60_000L)))
        assertTrue(may(prayers = listOf(now + 11 * 60_000L, now - 60_000L)))
        assertFalse("put off today", may(later = 7L to 100L))
        assertTrue("the next day", may(later = 7L to 99L))
        assertTrue("another version", may(later = 6L to 100L))
    }

    @Test
    fun whoeverPressedNowDoesNotWaitForTheNight() {
        val now = ms("2026-12-29T12:00")
        val prayer = listOf(now)
        assertTrue(UpdateRules.mayInstall(now, zone, prayer, appOpen = true, soundPlaying = true, soon = false, now = true, adhan = false))
        assertFalse("an Adhan is never cut", UpdateRules.mayInstall(now, zone, prayer, appOpen = true, soundPlaying = true, soon = false, now = true, adhan = true))
        assertFalse(UpdateRules.mayInstall(now, zone, prayer, appOpen = true, soundPlaying = false, soon = true))
    }
}
