package com.wadhakkir.core

import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderDiagnostics
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ReminderDeliveryLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val hour = 60 * 60_000L
    private val base = 1_800_000_000_000L

    private fun entry(
        slot: String = "FAJR",
        at: Long = base,
        late: Long = 0,
        family: ReminderFamily = ReminderFamily.PRAYER,
        outcome: DeliveryOutcome = DeliveryOutcome.POSTED,
    ) = DeliveryLogEntry(family, slot, at, at + late, at + late + 40, outcome, exactAllowed = true)

    @Test
    fun entriesSurviveARestartAndDamagedLinesAreIgnored() {
        val file = File(folder.root, "log.tsv")
        ReminderDeliveryLog(file).record(entry())
        file.appendText("\nnot a log line\nPRAYER\tFAJR\tx\t1\t1\tPOSTED\ttrue")
        val reopened = ReminderDeliveryLog(file)
        assertEquals(listOf(entry()), reopened.entries())
        reopened.record(entry("DHUHR"))
        assertEquals(listOf("FAJR", "DHUHR"), ReminderDeliveryLog(file).entries().map { it.slot })
        assertNull(DeliveryLogEntry.decode(""))
    }

    @Test
    fun theLogStaysSmall() {
        val log = ReminderDeliveryLog(File(folder.root, "log.tsv"))
        repeat(ReminderDeliveryLog.MAX_ENTRIES + 5) { log.record(entry(slot = "s$it")) }
        assertEquals(ReminderDeliveryLog.MAX_ENTRIES, log.entries().size)
        assertEquals("s5", log.entries().first().slot)
    }

    @Test
    fun anUnwritableLocationNeverBreaksAReminder() {
        val log = ReminderDeliveryLog(File(folder.root, "missing/dir/log.tsv"))
        log.record(entry())
        assertTrue(log.entries().isEmpty())
    }

    @Test
    fun aHeldBackAlarmIsSkippedOnlyAfterItsLimit() {
        assertFalse(DeliveryPolicy.isTooLate(base, base + 15 * 60_000L, DeliveryPolicy.MAX_LATE_GENERAL_MS))
        assertFalse(DeliveryPolicy.isTooLate(base, base + 2 * hour, DeliveryPolicy.MAX_LATE_GENERAL_MS))
        assertTrue(DeliveryPolicy.isTooLate(base, base + 2 * hour + 1, DeliveryPolicy.MAX_LATE_GENERAL_MS))
        assertTrue(DeliveryPolicy.isTooLate(base, base + 8 * hour, DeliveryPolicy.MAX_LATE_ADHKAR_MS))
    }

    @Test
    fun theSameSlotIsNotShownTwiceAfterTheClockOrTimesMove() {
        val log = listOf(entry("FAJR"))
        val p = ReminderFamily.PRAYER
        assertTrue(DeliveryPolicy.isDuplicate(log, p, "FAJR", base + 10 * 60_000L))
        assertTrue("clock set back", DeliveryPolicy.isDuplicate(log, p, "FAJR", base - hour))
        assertFalse("next day", DeliveryPolicy.isDuplicate(log, p, "FAJR", base + 24 * hour))
        assertFalse("another prayer", DeliveryPolicy.isDuplicate(log, p, "DHUHR", base + hour))
        assertFalse("the follow-up is its own slot", DeliveryPolicy.isDuplicate(log, p, "FAJR:after", base + hour))
        assertFalse("families are independent", DeliveryPolicy.isDuplicate(log, ReminderFamily.ADHAN, "FAJR", base + hour))
        val blocked = listOf(entry("FAJR", outcome = DeliveryOutcome.BLOCKED))
        assertFalse("never shown, so it may still be shown", DeliveryPolicy.isDuplicate(blocked, p, "FAJR", base + hour))
    }

    @Test
    fun quietHoursAreRecheckedWhenADelayedAlarmArrives() {
        val zone = ZoneOffset.UTC
        fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 17, h, m).toInstant(zone).toEpochMilli()
        val night = ReminderSettings(quietHoursStart = 22 * 60, quietHoursEnd = 7 * 60)
        assertFalse(ReminderSchedule.isQuiet(night, at(21, 59), zone))
        assertTrue(ReminderSchedule.isQuiet(night, at(22, 0), zone))
        assertTrue(ReminderSchedule.isQuiet(night, at(6, 59), zone))
        assertFalse(ReminderSchedule.isQuiet(night, at(7, 0), zone))
        assertFalse(ReminderSchedule.isQuiet(ReminderSettings(), at(3, 0), zone))
        assertFalse(ReminderSchedule.isQuiet(ReminderSettings(quietHoursStart = 60, quietHoursEnd = 60), at(1, 0), zone))
    }

    @Test
    fun theReportShowsTimingAndNeverReminderText() {
        val text = ReminderDiagnostics.report(
            linkedMapOf("device" to "Test Phone"),
            listOf(entry("FAJR", late = 95_000), entry("DHUHR", at = base + hour)),
            ZoneId.of("UTC"),
        )
        val rows = text.lines().filter { it.startsWith("PRAYER") }
        assertTrue(rows[0].contains("DHUHR")) // newest first
        assertTrue(rows[1].contains("| 95 |") && rows[1].contains("POSTED"))
        assertTrue(text.contains("device: Test Phone"))
        assertFalse("codes and times only", text.any { it in '\u0600'..'\u06FF' })
    }
}
