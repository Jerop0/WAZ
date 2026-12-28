package com.wadhakkir.feature.prayer.data

import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.fasting.data.FastingPrefs
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import kotlinx.coroutines.flow.first

/**
 * Once, at the first start of 1.1.0: whoever used an older version gets the calm start of a new user. Two alerts for each
 * prayer, none with a sound, and nothing else; then the two steps about them open. What the user had switched off stays off,
 * and the city, the minutes and every other setting stay as they were.
 */
class CalmDefaults(
    private val app: AppPrefs,
    private val places: PrayerLocationPrefs,
    private val adhan: AdhanPrefs,
    private val fasting: FastingPrefs,
) {
    suspend fun applyOnce() {
        if (app.calmDefaultsApplied()) return
        if (app.settings.first().onboardingCompleted) {
            // The sounds need nothing: since 1.1.0 they are read from new keys, and no key is «بدون صوت».
            if (places.savedReminders() == false) places.setBefore(emptySet())
            places.setAfter(emptySet())
            places.setQuietAlert(QuietAlert.NONE)
            if (adhan.savedEnabled() == null) adhan.setPrayers(PrayerName.entries.toSet())
            fasting.setEnabled(false)
            app.setAlertStepsPending(true)
        }
        app.setCalmDefaultsApplied()
    }
}
