package com.wadhakkir.feature.alerts

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.feature.reminder.domain.DailyPost

/** «إشعار الشروق» or «إشعار الليل»: its switch and its two times, on the settings page and in the first opening. */
@Composable
fun DailyAlertCard(extra: AlertExtra, state: AlertState, onSwitch: (Boolean) -> Unit, onSun: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val morning = extra == AlertExtra.MORNING
    val post = if (morning) DailyPost.MORNING else DailyPost.EVENING
    val on = state.isOn(extra)
    WaCard(modifier.testTag("daily_${extra.name}")) {
        WaSwitchRow(extra.labelAr, on, Modifier.testTag("extra_${extra.name}"), onChange = onSwitch)
        if (on) {
            // The usual time stands first, as in the approved picture.
            val names = if (morning) listOf(post.sunLabelAr, post.clockLabelAr) else listOf(post.clockLabelAr, post.sunLabelAr)
            val bySun = if (morning) state.app.morningAtSunrise else state.app.eveningAtQiyam
            WaSegments(names, if (bySun == morning) 0 else 1, Modifier.padding(top = 6.dp, bottom = 8.dp).testTag("time_${extra.name}")) { onSun((it == 0) == morning) }
        }
        WaHint(if (morning) "العمل والرزق، ونية الأكل. وفي يوم صيامك تنتقل نية الأكل إلى المغرب." else "القيام، والموت والحساب، والذكر.")
        if (on && !state.place.isConfigured && (morning && state.app.morningAtSunrise || !morning && state.app.eveningAtQiyam)) {
            WaHint("لم تحدّد مدينتك بعد، فيأتي ${post.clockLabelAr}.", Modifier.padding(top = 4.dp))
        }
    }
}
