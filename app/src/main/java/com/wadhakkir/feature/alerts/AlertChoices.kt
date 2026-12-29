package com.wadhakkir.feature.alerts

import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.feature.fasting.data.FastingPrefs
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertMode
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.worship.domain.WorshipTimes
import com.wadhakkir.core.time.WaDates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** The additions around the prayers. «إشعار الشروق» and «إشعار الليل» follow the mode until the user switches them. */
enum class AlertExtra(val labelAr: String) {
    AFTER("بعد الصلاة"),
    MORNING("إشعار الشروق"),
    EVENING("إشعار الليل"),
    FASTING("تذكير الصيام"),
}

/** Everything the app may send, as the user chose it. */
data class AlertState(
    val app: AppSettings = AppSettings(),
    val adhan: AdhanSettings = AdhanSettings(),
    val place: PrayerLocation = PrayerLocation(),
    val fasting: Boolean = false,
) {
    val mode: AlertMode get() = AlertMode.of(adhan.on, place.before, adhan.custom)

    fun isOn(extra: AlertExtra): Boolean = when (extra) {
        AlertExtra.AFTER -> place.after.isNotEmpty()
        AlertExtra.MORNING -> app.morningPost ?: place.dailyByMode
        AlertExtra.EVENING -> app.eveningPost ?: place.dailyByMode
        AlertExtra.FASTING -> fasting
    }

    /** «١٠ دقائق», or «إيقاف» when no prayer has a reminder before it. */
    val beforeAr: String get() = if (place.before.isEmpty()) OFF else if (place.advanceOwn.isNotEmpty()) "لكل صلاة وحدها" else WorshipTimes.minutesPhraseAr(place.advanceMinutes, WaDates::formatNumber)

    companion object {
        const val OFF = "إيقاف"
    }
}

/**
 * The only place that changes a choice about the alerts, for the settings page and for the first opening, so the two can never
 * disagree. Whoever calls it arms the alarms again afterwards.
 */
class AlertChoices(
    private val app: AppPrefs,
    private val adhan: AdhanPrefs,
    private val places: PrayerLocationPrefs,
    private val fasting: FastingPrefs,
) {
    private val all = PrayerName.entries.toSet()

    val state: Flow<AlertState> = combine(app.settings, adhan.settings, places.location, fasting.settings) { a, s, p, f -> AlertState(a, s, p, f.enabled) }

    suspend fun setMode(mode: AlertMode) {
        when (mode) {
            AlertMode.CALM -> { adhan.setPrayers(all); places.setBefore(emptySet()); places.clearOwnMinutes() }
            AlertMode.USUAL -> { adhan.setPrayers(all); places.setBefore(all); places.clearOwnMinutes() }
            AlertMode.CUSTOM -> Unit
        }
        adhan.setCustom(mode == AlertMode.CUSTOM)
    }

    /** [minutes] null switches the reminder off for every prayer. Choosing a time brings it back where it was, or everywhere. */
    suspend fun setBeforeMinutes(minutes: Int?) {
        if (minutes == null) {
            places.setBefore(emptySet())
            return
        }
        places.setAdvanceMinutes(minutes)
        if (places.location.first().before.isEmpty()) places.setBefore(all)
    }

    suspend fun setAt(prayer: PrayerName, on: Boolean) = adhan.setPrayer(prayer, on)

    suspend fun setBefore(prayer: PrayerName, on: Boolean) {
        val now = places.location.first().before
        places.setBefore(if (on) now + prayer else now - prayer)
    }

    suspend fun setSound(moment: SoundMoment, choice: SoundChoice, prayer: PrayerName? = null) = adhan.setSound(moment, choice, prayer)
    suspend fun setRise(on: Boolean) = adhan.setRise(on)
    suspend fun setMinutes(prayer: PrayerName, minutes: Int) = places.setAdvanceMinutes(prayer, minutes)
    /** Sunrise and the night: quiet sounds only. */
    suspend fun setDailySound(extra: AlertExtra, sound: AlertSound) = if (extra == AlertExtra.MORNING) app.setMorningSound(sound) else app.setEveningSound(sound)
    suspend fun setVolume(volume: Float) = adhan.setVolume(volume)
    suspend fun setQuiet(choice: QuietAlert) = places.setQuietAlert(choice)
    suspend fun setForm(form: NoticeForm) = app.setNoticeForm(form)
    suspend fun setAfterMinutes(minutes: Int) = places.setAfterMinutes(minutes)

    /** The time of «إشعار الشروق» or «إشعار الليل»: with the sun, or at its fixed hour. */
    suspend fun setBySun(extra: AlertExtra, on: Boolean) = if (extra == AlertExtra.MORNING) app.setMorningAtSunrise(on) else app.setEveningAtQiyam(on)

    suspend fun setExtra(extra: AlertExtra, on: Boolean) = when (extra) {
        AlertExtra.AFTER -> places.setAfter(if (on) all else emptySet())
        AlertExtra.MORNING -> app.setMorningPost(on)
        AlertExtra.EVENING -> app.setEveningPost(on)
        AlertExtra.FASTING -> fasting.setEnabled(on)
    }
}
