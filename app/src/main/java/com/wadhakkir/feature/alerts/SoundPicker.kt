package com.wadhakkir.feature.alerts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLines
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.prayer.data.AdhanPlayer
import com.wadhakkir.feature.prayer.data.Playable
import com.wadhakkir.feature.prayer.data.SoundFiles
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanRecording
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.MuezzinVoice
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundGroup
import com.wadhakkir.feature.prayer.domain.SoundMoment
import kotlinx.coroutines.launch

/** Listening to a sound in the settings. One at a time, and never after the page is left. */
class SoundPreview(private val context: Context) {
    private val player = AdhanPlayer(context)

    /** The key of what is playing now, or null. */
    var playing by mutableStateOf<String?>(null)
        private set

    fun toggle(key: String, sound: Playable?, volume: Float = 1f, rise: Boolean = false) {
        val same = playing == key
        stop()
        if (!same && sound != null && player.play(sound, volume, rise) { playing = null }) playing = key
    }

    fun volume(volume: Float) = player.setVolume(volume)

    fun stop() {
        player.stop()
        playing = null
    }

    /** What [choice] sounds like; null for silence, for vibration and for a file that is gone. */
    fun of(choice: SoundChoice, recording: AdhanRecording?): Playable? = when (choice.sound) {
        AlertSound.TAKBIR_FOUR, AlertSound.SHORT, AlertSound.ADHAN -> recording?.let { Playable.Asset(it.assetPath, choice.untilMs) }
        AlertSound.DEVICE -> choice.file?.let { SoundFiles.file(context, it) }?.takeIf { it.length() > 0L }?.let { Playable.Local(it) }
        else -> choice.raw?.let { Playable.Raw(it) }
    }
}

@Composable
fun rememberSoundPreview(): SoundPreview {
    val context = LocalContext.current
    val preview = remember(context) { SoundPreview(context.applicationContext) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, preview) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) preview.stop() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            preview.stop()
        }
    }
    return preview
}

/** What the picker changes. */
data class SoundActions(
    val onSound: (SoundChoice) -> Unit,
    val onVolume: (Float) -> Unit = {},
    val onRise: (Boolean) -> Unit = {},
)

private fun SoundChoice.isIn(group: SoundGroup) = sound.group == group

/**
 * The six kinds of sound, «بدون صوت» first. A tap chooses a sound and plays it once; what belongs to the chosen one (the four
 * tones, the recording and its volume, or the sound from the phone) opens under it.
 */
@Composable
fun SoundPicker(
    selected: SoundChoice,
    moment: SoundMoment,
    settings: AdhanSettings,
    catalog: AdhanCatalog,
    preview: SoundPreview,
    actions: SoundActions,
    modifier: Modifier = Modifier,
    /** The prayer that the sound is for; null for all of them. */
    prayer: PrayerName? = null,
    /** In the first opening «الله أكبر، الله أكبر» stands right below «بدون صوت». */
    offerTakbir: Boolean = false,
) {
    val context = LocalContext.current
    fun play(choice: SoundChoice) = preview.toggle(
        choice.stored, preview.of(choice, catalog.recordingFor(prayer ?: PrayerName.DHUHR, choice)),
        if (choice.sound.played) settings.adhanVolume else 1f, rise = choice.sound.played && settings.rise,
    )
    fun choose(choice: SoundChoice) {
        actions.onSound(choice)
        play(choice)
    }
    WaLines(modifier.selectableGroup()) {
        val groups = if (offerTakbir) listOf(SoundGroup.NONE, SoundGroup.TAKBIR) + (SoundGroup.entries - SoundGroup.NONE - SoundGroup.TAKBIR) else SoundGroup.entries
        groups.forEach { group ->
            val on = selected.isIn(group)
            // What the row stands for before anything inside it is chosen.
            val choice = when {
                on -> selected
                group == SoundGroup.DEVICE -> null
                // The muezzin chosen for one length is offered for the others too.
                else -> AlertSound.entries.first { it.group == group }.let { SoundChoice(it, voice = selected.voice.takeIf { _ -> it.voiced }) }
            }
            WaRadioRow(
                title = group.labelAr,
                about = if (on && (group == SoundGroup.CALM || group == SoundGroup.DEVICE)) selected.labelAr else group.aboutAr,
                selected = on,
                modifier = Modifier.testTag("sound_${group.name}"),
                trailing = {
                    if (choice != null && group != SoundGroup.NONE && group != SoundGroup.VIBRATE && (group != SoundGroup.DEVICE || SoundFiles.isReady(context, choice))) {
                        ListenButton(group.labelAr, preview.playing == choice.stored) { play(choice) }
                    }
                },
                onSelect = { if (choice != null) choose(choice) else actions.onSound(SoundChoice(AlertSound.DEVICE)) },
            )
            val voiced = selected.sound.voiced
            if (on && (voiced || group == SoundGroup.CALM || group == SoundGroup.DEVICE)) {
                Column(Modifier.fillMaxWidth().padding(start = 38.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (group) {
                        SoundGroup.CALM -> Tones(selected, ::choose)
                        SoundGroup.TAKBIR, SoundGroup.TAKBIR_FOUR, SoundGroup.SHORT, SoundGroup.ADHAN -> Voices(selected, prayer, settings, catalog, preview, actions, ::choose, ::play)
                        SoundGroup.DEVICE -> FromPhone(selected, !SoundFiles.isReady(context, selected), ::choose)
                        else -> Unit
                    }
                    if (voiced && moment == SoundMoment.BEFORE) {
                        WaHint("تسمعه قبل دخول الوقت، لا عند دخوله.")
                    }
                }
            }
        }
    }
}

@Composable
private fun ListenButton(name: String, playing: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = if (playing) "إيقاف: $name" else "استماع: $name" }) {
        Icon(if (playing) WaIcons.Stop else WaIcons.Sound, contentDescription = null, tint = WaTheme.colors.accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tones(selected: SoundChoice, onChoose: (SoundChoice) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AlertSound.CALM.forEach { tone ->
            WaChip(tone.labelAr, selected.sound == tone, Modifier.testTag("tone_${tone.name}")) { onChoose(SoundChoice(tone)) }
        }
    }
}

/** The muezzins, each with his credit; for a recording that the app plays itself also its volume and its slow start. */
@Composable
private fun Voices(
    selected: SoundChoice, prayer: PrayerName?, settings: AdhanSettings, catalog: AdhanCatalog, preview: SoundPreview, actions: SoundActions,
    onChoose: (SoundChoice) -> Unit, onPlay: (SoundChoice) -> Unit,
) {
    val fajr = catalog.recordings.firstOrNull { it.fajrOnly }.takeIf { selected.sound == AlertSound.ADHAN }
    if (prayer != PrayerName.FAJR || fajr == null) MuezzinVoice.entries.forEach { voice ->
        val choice = selected.copy(voice = voice)
        WaRadioRow(
            title = voice.labelAr, about = catalog.general.firstOrNull { it.id == voice.recordingId }?.attributionAr, selected = selected.speaker == voice,
            modifier = Modifier.testTag("voice_${voice.key}"),
            trailing = { ListenButton(voice.labelAr, preview.playing == choice.stored) { onPlay(choice) } },
            onSelect = { onChoose(choice) },
        )
    }
    var volume by remember(settings.adhanVolume) { mutableFloatStateOf(settings.adhanVolume) }
    if (fajr != null) WaRadioRow(
        title = "للفجر دائمًا: " + fajr.titleAr, about = fajr.attributionAr, selected = true,
        trailing = { ListenButton(fajr.titleAr, preview.playing == fajr.id) { preview.toggle(fajr.id, Playable.Asset(fajr.assetPath), volume, settings.rise) } },
        onSelect = {},
    )
    if (!selected.sound.played) return
    WaSwitchRow("يبدأ هادئًا ويعلو على مهل", settings.rise, Modifier.testTag("adhan_rise"), onChange = actions.onRise)
    Text("صوت الأذان داخل التطبيق", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
    Slider(
        value = volume, onValueChange = { volume = it; preview.volume(it) }, onValueChangeFinished = { actions.onVolume(volume) },
        valueRange = AdhanSettings.MIN_VOLUME..1f, modifier = Modifier.testTag("adhan_volume").semantics { contentDescription = "صوت الأذان" },
    )
    WaHint("لإيقافه: الزر في الإشعار، أو زر الصوت في الهاتف. يحتاج إذن المنبّهات الدقيقة، ولا يعمل والهاتف صامت.")
}

/** The phone's own list of tones, or a file from Android's picker. No storage permission is asked for either. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FromPhone(selected: SoundChoice, missing: Boolean, onChoose: (SoundChoice) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    fun take(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            problem = null
            when (val result = SoundFiles.import(context, uri)) {
                is SoundFiles.Import.Ready -> onChoose(result.choice)
                SoundFiles.Import.TooLarge -> problem = "الملف أكبر من ٢٠ ميجابايت. اختر ملفًا أصغر."
                SoundFiles.Import.Unplayable -> problem = "تعذّر تشغيل هذا الصوت. اختر ملفًا آخر."
            }
        }
    }
    val tones = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            take(result.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) })
        }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { take(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WaChip("من نغمات الهاتف", false, Modifier.testTag("pick_tone")) {
            val list = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            runCatching { tones.launch(list) }.onFailure { problem = "لا توجد قائمة نغمات في هذا الهاتف. اختر ملفًا." }
        }
        WaChip("ملف من جهازي", false, Modifier.testTag("pick_file")) {
            runCatching { files.launch(arrayOf("audio/*", "application/ogg")) }.onFailure { problem = "تعذّر فتح الملفات في هذا الهاتف." }
        }
    }
    val message = problem ?: when {
        selected.file == null -> "لم تختر صوتًا بعد. يبقى التنبيه بدون صوت حتى تختار."
        missing -> "لم يعد هذا الصوت متاحًا، فالتنبيه الآن بدون صوت. اختره من جديد."
        else -> null
    }
    if (message != null) {
        Text(
            message, style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("sound_problem"),
            color = if (problem != null || missing && selected.file != null) WaTheme.colors.error else WaTheme.colors.textSecondary,
        )
    }
}
