package com.wadhakkir.feature.prayer.domain

/** What the reminder before the Adhan does while the phone is silent or in Do Not Disturb. */
enum class QuietAlert(val labelAr: String, val aboutAr: String) {
    NONE("بلا صوت", "يصلك الإشعار في صمت، مثل بقية التطبيقات."),
    VIBRATE("اهتزاز", "يهتز الهاتف مرتين دون أي صوت. مناسب للعمل والمسجد."),
    TONE("نغمة قصيرة", "تسمع نغمة من ثانية ونصف بصوت المنبّه، حتى والهاتف صامت."),
}

/** The phone's own sound mode. */
enum class RingMode { NORMAL, VIBRATE, SILENT }

/** How one reminder before the Adhan is sent. */
enum class BeforeAdhanAlert { ORDINARY, ORDINARY_AND_VIBRATE, ALARM_TONE }

object QuietAlertPolicy {
    /** An audible phone always gets the ordinary notification; the user's choice only matters when it is quiet. */
    fun choose(choice: QuietAlert, ring: RingMode, doNotDisturb: Boolean): BeforeAdhanAlert = when {
        ring == RingMode.NORMAL && !doNotDisturb -> BeforeAdhanAlert.ORDINARY
        choice == QuietAlert.TONE -> BeforeAdhanAlert.ALARM_TONE
        // In vibrate mode Android already vibrates for the ordinary notification.
        choice == QuietAlert.VIBRATE && (ring == RingMode.SILENT || doNotDisturb) -> BeforeAdhanAlert.ORDINARY_AND_VIBRATE
        else -> BeforeAdhanAlert.ORDINARY
    }
}
