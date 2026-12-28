package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.domain.PhoneAlert
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.QuietAlertPolicy
import com.wadhakkir.feature.prayer.domain.RingMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** A prayer alert on a silent phone does what the user chose, and nothing on an audible one. */
class QuietAlertTest {
    @Test
    fun anAudiblePhoneAlwaysGetsTheOrdinaryNotification() {
        for (choice in QuietAlert.entries) assertEquals(PhoneAlert.ORDINARY, QuietAlertPolicy.choose(choice, RingMode.NORMAL, false))
    }

    @Test
    fun withoutAChoiceASilentPhoneStaysSilent() {
        for (ring in RingMode.entries) for (dnd in listOf(true, false)) {
            assertEquals(PhoneAlert.ORDINARY, QuietAlertPolicy.choose(QuietAlert.NONE, ring, dnd))
        }
    }

    @Test
    fun theToneSoundsInSilentVibrateAndDoNotDisturb() {
        assertEquals(PhoneAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.SILENT, false))
        assertEquals(PhoneAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.VIBRATE, false))
        assertEquals(PhoneAlert.ALARM_TONE, QuietAlertPolicy.choose(QuietAlert.TONE, RingMode.NORMAL, true))
    }

    @Test
    fun theVibrationIsSentOnceOnly() {
        assertEquals(PhoneAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.SILENT, false))
        assertEquals(PhoneAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.VIBRATE, true))
        assertEquals(PhoneAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.VIBRATE, false))
    }

    @Test
    fun aChannelThatVibratesIsNotDoubled() {
        assertEquals(PhoneAlert.ORDINARY, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.VIBRATE, false, channelVibrates = true))
        assertEquals(PhoneAlert.ORDINARY_AND_VIBRATE, QuietAlertPolicy.choose(QuietAlert.VIBRATE, RingMode.SILENT, false, channelVibrates = true))
    }
}
