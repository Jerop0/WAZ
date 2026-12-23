package com.wadhakkir.feature.prayer.ui

import android.media.RingtoneManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.feature.prayer.data.AdhanPlayer
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.AdhanScheduler
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanRecording
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.worship.data.WorshipReminderPrefs
import com.wadhakkir.feature.worship.data.WorshipReminderScheduler
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdhanSettingsViewModel(
    private val prefs: AdhanPrefs,
    private val scheduler: AdhanScheduler,
    private val worshipPrefs: WorshipReminderPrefs,
    private val worshipScheduler: WorshipReminderScheduler,
) : ViewModel() {
    val worship: StateFlow<WorshipReminderSettings> =
        worshipPrefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), worshipPrefs.current())

    fun updateWorship(change: (WorshipReminderSettings) -> WorshipReminderSettings) {
        worshipPrefs.update(change)
        viewModelScope.launch(Dispatchers.IO) { keepRunning("WaAdhan", "worship alarms") { worshipScheduler.scheduleNext() } }
    }

    val settings: StateFlow<AdhanSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdhanSettings())
    val catalog: AdhanCatalog get() = prefs.catalog

    /** Saves, then re-arms only the Adhan alarm: no other reminder family is touched. */
    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            block()
            scheduler.scheduleNext()
            // The advance reminder depends on the Adhan choice when it is set to 0 minutes.
            com.wadhakkir.feature.prayer.data.PrayerDependencies.scheduler?.scheduleNext()
        }
    }

    fun setEnabled(on: Boolean) = save { prefs.setEnabled(on) }
    fun setPrayer(prayer: PrayerName, on: Boolean) = save { prefs.setPrayer(prayer, on) }
    fun setSound(sound: AdhanSound) = save { prefs.setSound(sound) }
    fun setRecording(id: String) = save { prefs.setRecording(id) }
}

@Composable
fun AdhanSettingsScreen(viewModel: AdhanSettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val worship by viewModel.worship.collectAsStateWithLifecycle()
    var pickNight by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var exact by remember { mutableStateOf(NotificationAccess.canScheduleExactAlarms(context)) }
    var notifications by remember { mutableStateOf(NotificationAccess.areNotificationsEnabled(context)) }
    var previewing by remember { mutableStateOf<String?>(null) }
    val player = remember { AdhanPlayer(context) }
    val tone = remember {
        RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
    }
    fun stopPreview() {
        player.stop()
        tone?.stop()
        previewing = null
    }

    // A preview never outlives this screen; access is re-read after returning from system settings.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopPreview()
            if (event == Lifecycle.Event.ON_RESUME) {
                exact = NotificationAccess.canScheduleExactAlarms(context)
                notifications = NotificationAccess.areNotificationsEnabled(context)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            stopPreview()
        }
    }

    WaScreen(title = "الأذان", onBack = onBack) { padding ->
        AdhanSettingsContent(
            settings = settings,
            catalog = viewModel.catalog,
            notificationsAllowed = notifications,
            exactAllowed = exact,
            previewing = previewing,
            onEnabled = viewModel::setEnabled,
            onPrayer = viewModel::setPrayer,
            onSound = viewModel::setSound,
            onRecording = viewModel::setRecording,
            onPreviewTone = { stopPreview(); tone?.play() },
            onPreviewRecording = { recording ->
                stopPreview()
                if (player.play(recording) { previewing = null }) previewing = recording.id
            },
            onStopPreview = ::stopPreview,
            onOpenNotificationSettings = { NotificationAccess.openAppNotificationSettings(context) },
            onOpenExactSettings = { NotificationAccess.openExactAlarmSettings(context) },
            modifier = Modifier.padding(padding),
            sunriseAndNight = { SunriseNightAlertsCard(worship, onPickTime = { pickNight = true }, onChange = viewModel::updateWorship) },
        )
    }
    if (pickNight) {
        WaTimePickerDialog(
            title = "وقت قيام الليل", initialMinute = worship.nightMinute, use24h = false,
            onConfirm = { minute -> viewModel.updateWorship { it.copy(nightMinute = minute) }; pickNight = false },
            onDismiss = { pickNight = false },
        )
    }
}

/** Stateless, so every state (off, no recording, no access) is covered by a Compose test. */
@Composable
fun AdhanSettingsContent(
    settings: AdhanSettings,
    catalog: AdhanCatalog,
    notificationsAllowed: Boolean,
    exactAllowed: Boolean,
    previewing: String?,
    onEnabled: (Boolean) -> Unit,
    onPrayer: (PrayerName, Boolean) -> Unit,
    onSound: (AdhanSound) -> Unit,
    onRecording: (String) -> Unit,
    onPreviewTone: () -> Unit,
    onPreviewRecording: (AdhanRecording) -> Unit,
    onStopPreview: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactSettings: () -> Unit,
    modifier: Modifier = Modifier,
    sunriseAndNight: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
    ) {
        WaCard {
            ToggleRow("تنبيه عند دخول وقت الصلاة", settings.enabled, Modifier.testTag("adhan_enabled"), onEnabled)
            if (settings.enabled && !notificationsAllowed) {
                Hint("الإشعارات متوقفة لهذا التطبيق، فلن يصلك التنبيه.")
                TextButton(onClick = onOpenNotificationSettings) { Text("فتح إعدادات الإشعارات") }
            }
            if (settings.enabled && !exactAllowed) {
                Hint("التنبيهات الدقيقة غير مسموحة: قد يتأخر التنبيه، ويصلك بالنغمة القصيرة بدل الأذان الكامل.")
                TextButton(onClick = onOpenExactSettings) { Text("فتح إعدادات التنبيهات الدقيقة") }
            }
        }
        sunriseAndNight()
        if (settings.enabled) {
            WaCard {
                SectionHeader("الصلوات الخمس")
                PrayerName.entries.forEach { prayer ->
                    ToggleRow(prayer.labelAr, prayer in settings.prayers, Modifier.testTag("adhan_${prayer.name}")) { onPrayer(prayer, it) }
                }
            }
            WaCard {
                SectionHeader("الصوت")
                ChoiceRow(AdhanSound.SILENT.labelAr, settings.sound == AdhanSound.SILENT, true) { onSound(AdhanSound.SILENT) }
                ChoiceRow(AdhanSound.TONE.labelAr, settings.sound == AdhanSound.TONE, true) { onSound(AdhanSound.TONE) }
                TextButton(onClick = onPreviewTone) { Text("تجربة النغمة") }
                val hasRecordings = catalog.recordings.isNotEmpty()
                ChoiceRow(AdhanSound.FULL.labelAr, settings.sound == AdhanSound.FULL, hasRecordings) { onSound(AdhanSound.FULL) }
                if (!hasRecordings) Hint("لا يتوفر تسجيل أذان في هذا الإصدار.")
                if (hasRecordings && catalog.general.isEmpty()) {
                    Hint("الأذان الكامل متاح حاليًا لصلاة الفجر فقط. بقية الصلوات تُنبَّه بالنغمة القصيرة.")
                }
                catalog.general.forEach { recording ->
                    val selected = catalog.recordingFor(PrayerName.DHUHR, settings.recordingId)?.id == recording.id
                    ChoiceRow(recording.titleAr, selected, settings.sound == AdhanSound.FULL) { onRecording(recording.id) }
                    Preview(recording, previewing, onPreviewRecording, onStopPreview)
                }
                catalog.recordings.firstOrNull { it.fajrOnly }?.let { recording ->
                    Hint("للفجر: ${recording.titleAr}")
                    Preview(recording, previewing, onPreviewRecording, onStopPreview)
                }
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Hint("يتبع الصوت مستوى الإشعارات ووضعي الصامت وعدم الإزعاج في هاتفك، ولا يغيّرها التطبيق.")
            }
        }
    }
}

@Composable
private fun Preview(recording: AdhanRecording, previewing: String?, onPlay: (AdhanRecording) -> Unit, onStop: () -> Unit) {
    if (previewing == recording.id) {
        TextButton(onClick = onStop) { Text("إيقاف") }
    } else {
        TextButton(onClick = { onPlay(recording) }) { Text("استماع") }
    }
    Hint(recording.attributionAr.ifBlank { "${recording.creator} — ${recording.license}" })
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = WaTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(
            label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm),
            color = if (enabled) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary,
        )
    }
}
