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
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.feature.prayer.data.AdhanPlayer
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.AdhanScheduler
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanRecording
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdhanSettingsViewModel(
    private val prefs: AdhanPrefs,
    private val scheduler: AdhanScheduler,
    private val locationPrefs: PrayerLocationPrefs,
    private val reminderScheduler: PrayerReminderScheduler,
) : ViewModel() {
    val settings: StateFlow<AdhanSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdhanSettings())
    /** Null until the saved place and reminder choices have been read. */
    val location: StateFlow<PrayerLocation?> =
        locationPrefs.location.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val catalog: AdhanCatalog get() = prefs.catalog

    /** Saves, then re-arms the two prayer alarms: the reminder before the Adhan depends on the Adhan choice. */
    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            keepRunning("WaAdhan", "saving a prayer alert setting") { block() }
            keepRunning("WaAdhan", "adhan alarms") { scheduler.scheduleNext() }
            keepRunning("WaAdhan", "prayer alarms") { reminderScheduler.scheduleNext() }
        }
    }

    fun setEnabled(on: Boolean) = save { prefs.setEnabled(on) }
    fun setPrayer(prayer: PrayerName, on: Boolean) = save { prefs.setPrayer(prayer, on) }
    fun setSound(sound: AdhanSound) = save { prefs.setSound(sound) }
    fun setRecording(id: String) = save { prefs.setRecording(id) }

    fun setReminders(on: Boolean) = save { locationPrefs.setRemindersEnabled(on) }
    fun setAdvance(minutes: Int) = save { locationPrefs.setAdvanceMinutes(minutes) }
    fun setAfterMinutes(minutes: Int) = save { locationPrefs.setAfterMinutes(minutes) }
    fun setQuietAlert(choice: QuietAlert) = save { locationPrefs.setQuietAlert(choice) }
    fun setBefore(prayer: PrayerName, on: Boolean) = save { onlyThis(on) { locationPrefs.setBefore(prayer, on) } }
    fun setAfter(prayer: PrayerName, on: Boolean) = save { onlyThis(on) { locationPrefs.setAfter(prayer, on) } }

    /** One reminder switched on while all reminders are off: that one comes on alone. */
    private suspend fun onlyThis(on: Boolean, set: suspend () -> Unit) {
        if (on && !locationPrefs.location.first().remindersEnabled) {
            PrayerName.entries.forEach {
                locationPrefs.setBefore(it, false)
                locationPrefs.setAfter(it, false)
            }
            locationPrefs.setRemindersEnabled(true)
        }
        set()
    }
}

/** تنبيهات الصلاة: everything that is sent around the five prayers, on one page. */
@Composable
fun AdhanSettingsScreen(viewModel: AdhanSettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val location by viewModel.location.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exact by remember { mutableStateOf(NotificationAccess.canScheduleExactAlarms(context)) }
    var notifications by remember { mutableStateOf(NotificationAccess.areNotificationsEnabled(context)) }
    var previewing by remember { mutableStateOf<String?>(null) }
    val player = remember { AdhanPlayer(context) }
    val tone = remember { RingtoneManager.getRingtone(context, AlertChannels.tone(context)) }
    val actions = remember(viewModel) { PrayerActions(viewModel::setBefore, viewModel::setAfter) }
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
    fun playTone() {
        stopPreview()
        tone?.play()
    }

    WaScreen(title = "تنبيهات الصلاة", onBack = onBack) { padding ->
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
            onPreviewTone = ::playTone,
            onPreviewRecording = { recording ->
                stopPreview()
                if (player.play(recording) { previewing = null }) previewing = recording.id
            },
            onStopPreview = ::stopPreview,
            onOpenNotificationSettings = { NotificationAccess.openAppNotificationSettings(context) },
            onOpenExactSettings = { NotificationAccess.openExactAlarmSettings(context) },
            modifier = Modifier.padding(padding),
            before = {
                location?.let { place ->
                    PrayerRemindersCard(place, viewModel::setReminders, viewModel::setAdvance, viewModel::setAfterMinutes)
                    if (place.remindersEnabled) QuietAlertCard(place.quietAlert, onListen = ::playTone, onSelect = viewModel::setQuietAlert)
                }
            },
            after = { location?.takeIf { it.remindersEnabled }?.let { EachPrayerCard(it, actions) } },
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
    /** The reminder cards, above and below the Adhan itself. */
    before: @Composable () -> Unit = {},
    after: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
    ) {
        before()
        WaCard {
            ToggleRow("تنبيه الأذان عند دخول الوقت", settings.enabled, Modifier.testTag("adhan_enabled"), onEnabled)
            if (settings.enabled && !notificationsAllowed) {
                Hint("الإشعارات متوقفة لهذا التطبيق، فلن يصلك التنبيه.")
                TextButton(onClick = onOpenNotificationSettings) { Text("فتح إعدادات الإشعارات") }
            }
            if (settings.enabled && !exactAllowed) {
                Hint("التنبيهات الدقيقة غير مسموحة: قد يتأخر التنبيه، ويصلك بالنغمة القصيرة بدل الأذان الكامل.")
                TextButton(onClick = onOpenExactSettings) { Text("فتح إعدادات التنبيهات الدقيقة") }
            }
        }
        if (settings.enabled) {
            WaCard {
                SectionHeader("أذان أي الصلوات؟")
                PrayerName.entries.forEach { prayer ->
                    ToggleRow(prayer.labelAr, prayer in settings.prayers, Modifier.testTag("adhan_${prayer.name}")) { onPrayer(prayer, it) }
                }
            }
            WaCard {
                SectionHeader("الصوت")
                ChoiceRow(AdhanSound.SILENT.labelAr, settings.sound == AdhanSound.SILENT, true) { onSound(AdhanSound.SILENT) }
                ChoiceRow(AdhanSound.TONE.labelAr, settings.sound == AdhanSound.TONE, true) { onSound(AdhanSound.TONE) }
                TextButton(onClick = onPreviewTone) { Text("استمع إلى النغمة") }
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
                Hint("إذا كان هاتفك صامتًا، يصلك إشعار الأذان دون صوت.")
            }
        }
        after()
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
