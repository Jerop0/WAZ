package com.wadhakkir.feature.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.reminder.domain.DailyPost

/** «إشعار الشروق» or «إشعار الليل»: its switch and its two times, on the settings page and in the first opening. */
@Composable
fun DailyAlertCard(extra: AlertExtra, state: AlertState, onSwitch: (Boolean) -> Unit, onSun: (Boolean) -> Unit, modifier: Modifier = Modifier, sound: @Composable () -> Unit = {}) {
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
        if (on) sound()
    }
}

/** The sound of sunrise or of the night: none, a vibration or a quiet tone, and never a call to prayer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailySound(extra: AlertExtra, state: AlertState, preview: SoundPreview, onChoose: (AlertSound) -> Unit) {
    val chosen = if (extra == AlertExtra.MORNING) state.app.morningSound else state.app.eveningSound
    var open by rememberSaveable(extra) { mutableStateOf(false) }
    WaValueRow("الصوت", chosen.labelAr, Modifier.testTag("sound_${extra.name}")) { preview.stop(); open = !open }
    if (open) FlowRow(Modifier.padding(vertical = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AlertSound.QUIET.forEach { sound ->
            WaChip(sound.labelAr, sound == chosen, Modifier.testTag("quiet_${extra.name}_${sound.name}")) {
                onChoose(sound)
                preview.toggle("${extra.name}_${sound.name}", preview.of(SoundChoice(sound), null))
            }
        }
    }
}
