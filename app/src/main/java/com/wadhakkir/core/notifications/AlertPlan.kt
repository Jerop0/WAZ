package com.wadhakkir.core.notifications

/**
 * What the app sends, as the owner decided on 2026-12-24: the alerts around the five prayers, one post in the
 * morning and one in the evening ([com.wadhakkir.feature.reminder.domain.DailyPosts]), and the fasting
 * reminders. Nothing else.
 *
 * Sunrise, Duha, night, last third, Witr and work alerts, and the separate adhkar alerts, are therefore not
 * sent. Their content is still read in the app, and the adhkar open from buttons on the prayer and daily
 * notifications. The two schedulers stay, with their tests and the user's saved choices, behind this one switch.
 */
object AlertPlan {
    const val SEPARATE_WORSHIP_ALERTS = false
}
