package com.wadhakkir.feature.prayer.domain

/** What a prayer alert does while the phone is silent or in Do Not Disturb. */
enum class QuietAlert(val labelAr: String, val aboutAr: String) {
    NONE("يبقى صامتًا", "يصلك الإشعار في صمت، مثل بقية التطبيقات."),
    VIBRATE("يهتز", "يهتز الهاتف مرتين دون أي صوت. مناسب للعمل والمسجد."),
    TONE("نغمة قصيرة", "تسمع النغمة بصوت المنبّه، حتى والهاتف صامت."),
}

/** The phone's own sound mode. */
enum class RingMode { NORMAL, VIBRATE, SILENT }

/** How one prayer alert is sent. */
enum class PhoneAlert { ORDINARY, ORDINARY_AND_VIBRATE, ALARM_TONE }

object QuietAlertPolicy {
    /**
     * An audible phone always gets the ordinary notification; the user's choice only matters when it is quiet.
     * [channelVibrates]: the notification brings its own vibration, which Android still gives in the vibrate mode.
     */
    fun choose(choice: QuietAlert, ring: RingMode, doNotDisturb: Boolean, channelVibrates: Boolean = false): PhoneAlert = when {
        ring == RingMode.NORMAL && !doNotDisturb -> PhoneAlert.ORDINARY
        choice == QuietAlert.TONE -> PhoneAlert.ALARM_TONE
        choice == QuietAlert.VIBRATE && !(channelVibrates && ring == RingMode.VIBRATE && !doNotDisturb) -> PhoneAlert.ORDINARY_AND_VIBRATE
        else -> PhoneAlert.ORDINARY
    }
}
