package com.wadhakkir.core.time

/** A length of time in words, with the Arabic agreement of the counted noun and Arabic digits. */
object DurationWords {
    private fun n(value: Int) = WaDates.formatNumber(value.toLong())

    private fun hours(h: Int, subject: Boolean): String = when (h) {
        1 -> "ساعة"
        2 -> if (subject) "ساعتان" else "ساعتين"
        in 3..10 -> "${n(h)} ساعات"
        else -> "${n(h)} ساعة"
    }

    private fun minutes(m: Int, subject: Boolean): String = when (m) {
        1 -> "دقيقة"
        2 -> if (subject) "دقيقتان" else "دقيقتين"
        in 3..10 -> "${n(m)} دقائق"
        else -> "${n(m)} دقيقة"
    }

    /** «ساعتان و١٠ دقائق»; with [subject] false as it stands after «بعد»: «ساعتين و١٠ دقائق». */
    fun of(total: Int, subject: Boolean = true): String {
        val h = total / 60
        val m = total % 60
        return when {
            total <= 0 -> "أقل من دقيقة"
            h == 0 -> minutes(m, subject)
            m == 0 -> hours(h, subject)
            else -> hours(h, subject) + " و" + minutes(m, subject)
        }
    }

    fun after(total: Int): String = "بعد " + of(total, subject = false)
}
