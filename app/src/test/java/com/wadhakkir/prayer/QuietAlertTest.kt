package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.domain.BeforeAdhanAlert
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.QuietAlertPolicy
import com.wadhakkir.feature.prayer.domain.RingMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** The reminder before the Adhan on a silent phone does what the user chose, and nothing on an audible one. */
class QuietAlertTest {
    @Test
    fun anAudiblePhoneAlwaysGetsTheOrdinaryNotification() {
        for (choice in QuietAlert.entries) assertEquals(BeforeAdhanAlert.ORDINARY, QuietAlertPolicy.choose(choice, RingMode.NORMAL, false))
    }

    @Test
    fun withoutAChoiceASilentPhoneStaysSilent() {
        for (ring in RingMode.entries) for (dnd in listOf(true, false)) {
            assertEquals(BeforeAdhanAlert.ORDINARY, QuietAlertPolicy.choose(QuietAlert.NONE, ring, dnd))
        }
    }

    @Test
    fun theToneSoundsInSilentVibrateAndDoNotDisturb() {
        assertEquals(BeforeAdhanAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.SILENT, false))
        assertEquals(BeforeAdhanAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.VIBRATE, false))
        assertEquals(BeforeAdhanAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.NORMAL, true))
    }

    @Test
    fun theVibrationIsSentOnceOnly() {
        assertEquals(BeforeAdhanAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.SILENT, false))
        assertEquals(BeforeAdhanAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.VIBRATE, true))
        assertEquals("Android vibrates by itself", BeforeAdhanAlert.ORDINARY, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.VIBRATE, false))
    }
}
