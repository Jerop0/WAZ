package com.wadhakkir.feature.reminder.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.OverlayAccess
import com.wadhakkir.core.notifications.PresentationMode
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderDiagnostics
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.notifications.SetupStatus
import com.wadhakkir.core.notifications.SetupStatusReader
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.azkar.data.AdhkarReminderPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.sync.ContentApiConfig
import com.wadhakkir.feature.content.sync.ContentSyncPrefs
import com.wadhakkir.feature.content.sync.ContentSyncScheduler
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.reminder.data.GeneralStream
import com.wadhakkir.feature.reminder.data.NotificationHistoryStore
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.reminder.data.RotationPrefs
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.RotationCategory
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The single honest overall status of app notifications, in priority order. */
enum class NotificationStatus { ENABLED, NEEDS_PERMISSION, NEEDS_EXACT_ALARM, OFF }

data class NotificationsUiState(
    val masterEnabled: Boolean = true,
    val generalEnabled: Boolean = false,
    val prayerEnabled: Boolean = false,
    val prayerConfigured: Boolean = false,
    val adhkarEnabled: Boolean = false,
    /** "General posts": whether opted-in posts, character and intention items join the stream. */
    val contentEnabled: Boolean = true,
    val systemNotificationsEnabled: Boolean = true,
    val channelsEnabled: Boolean = true,
    val notificationPermissionAsked: Boolean = false,
    val exactAlarmEnabled: Boolean = true,
    val batteryUnrestricted: Boolean = true,
    val backgroundRestricted: Boolean = false,
    val overlayGranted: Boolean = false,
    val presentationMode: PresentationMode = PresentationMode.NOTIFICATION,
    val overlayDurationSec: Int = 10,
    val rotation: RotationPrefs = RotationPrefs(),
    val intervalMode: Boolean = false,
    val intervalMinutes: Int = 60,
    val quietHoursStart: Int? = null,
    val quietHoursEnd: Int? = null,
    val distribution: Map<RotationCategory, Double> = emptyMap(),
    val wifiOnlyMedia: Boolean = true,
    val autoVideoDownloads: Boolean = true,
    val downloadControl: com.wadhakkir.feature.content.sync.DownloadControl = com.wadhakkir.feature.content.sync.DownloadControl.ACTIVE,
    /** Uploaded videos on this device by state: offline / downloading / not downloaded / failed. */
    val videoCounts: VideoCounts = VideoCounts(),
    val syncConfigured: Boolean = false,
    val syncRevision: Long = 0,
    val lastSyncSuccessMs: Long = 0,
    val lastSyncError: String? = null,
    /** The latest alarms that reached the app, newest first (local diagnostics only). */
    val recentDeliveries: List<DeliveryLogEntry> = emptyList(),
    val errorMessage: String? = null,
) {
    val status: NotificationStatus
        get() = when {
            !systemNotificationsEnabled || !channelsEnabled -> NotificationStatus.NEEDS_PERMISSION
            !masterEnabled -> NotificationStatus.OFF
            !exactAlarmEnabled -> NotificationStatus.NEEDS_EXACT_ALARM
            else -> NotificationStatus.ENABLED
        }
}

/**
 * The Notifications screen: an honest status line, one row per Android capability (each re-read from
 * the system on every resume), the presentation choice (floating card or notification), the
 * rotating-stream categories, frequency, and content-update controls. Detailed timing lives in the
 * existing screens, which this one only links to.
 *
 * Failures while saving a setting are logged with their stack trace and shown to the user; they are
 * neither swallowed nor allowed to crash the screen.
 */
class NotificationsViewModel(
    application: Application,
    private val appPrefs: AppPrefs,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderAlarmScheduler,
    private val prayerPrefs: PrayerLocationPrefs,
    private val prayerScheduler: PrayerReminderScheduler,
    private val adhkarPrefs: AdhkarReminderPrefs,
    private val adhkarScheduler: AdhkarReminderScheduler,
    private val notificationCoordinator: NotificationCoordinator,
    private val reminderPrefs: ReminderPreferencesRepository,
    private val historyStore: NotificationHistoryStore,
    private val generalStream: GeneralStream,
    private val contentRepository: ContentLibraryRepository,
    private val syncPrefs: ContentSyncPrefs,
    private val mediaCache: com.wadhakkir.feature.content.sync.MediaCache? = null,
    private val adhanScheduler: com.wadhakkir.feature.prayer.data.AdhanScheduler? = null,
) : AndroidViewModel(application) {

    private val updateMutex = Mutex()
    private val errorMessage = MutableStateFlow<String?>(null)

    private val failureHandler = CoroutineExceptionHandler { _, error ->
        Log.e(TAG, "saving a notification setting failed", error)
        errorMessage.value = "تعذّر حفظ الإعداد. حاول مرة أخرى."
    }

    private val channelIds = listOf(
        ReminderNotifier.CHANNEL_SCHEDULED,
        ReminderNotifier.CHANNEL_REPEATING,
        PrayerNotifier.CHANNEL,
        AdhkarReminderNotifier.CHANNEL,
    )

    // System-level status is not a Flow: it is re-read on open and every time the screen resumes
    // (for example after returning from a system settings page). Opening a settings page never counts
    // as a grant.
    private val systemStatus = MutableStateFlow(readSystemStatus())

    private fun readSystemStatus(): SetupStatus =
        SetupStatusReader.read(getApplication<Application>(), channelIds)

    private data class Extras(
        val distribution: Map<RotationCategory, Double> = emptyMap(),
        val syncRevision: Long = 0,
        val lastSuccessMs: Long = 0,
        val lastError: String? = null,
        val deliveries: List<DeliveryLogEntry> = emptyList(),
    )

    private val extras = MutableStateFlow(Extras())

    init {
        refreshExtras()
    }

    fun refreshStatus() {
        systemStatus.value = readSystemStatus()
        refreshExtras()
    }

    private fun refreshExtras() {
        viewModelScope.launch(Dispatchers.IO + failureHandler) {
            val distribution = generalStream.distribution()
            val state = contentRepository.syncState()
            val deliveries = ReminderDeliveryLog.get(getApplication<Application>()).entries().takeLast(5).asReversed()
            extras.update {
                Extras(distribution, state.revision, state.lastSuccessAtMs, state.lastError, deliveries)
            }
        }
    }

    /** Manufacturer-specific background guidance for this device, or null if none is known. */
    val oemGuidance: BackgroundRestrictions.OemGuidance? = BackgroundRestrictions.oemGuidance()

    val uiState: StateFlow<NotificationsUiState> = combine(
        appPrefs.settings,
        reminderRepository.settings,
        prayerPrefs.location,
        adhkarPrefs.settings,
        reminderPrefs.contentNotificationSettings,
    ) { app, reminder, loc, adhkar, content ->
        NotificationsUiState(
            masterEnabled = app.notificationsEnabled,
            generalEnabled = reminder.enabled,
            prayerEnabled = loc.remindersEnabled,
            prayerConfigured = loc.isConfigured,
            adhkarEnabled = adhkar.anyEnabled,
            contentEnabled = content.includeContent,
            notificationPermissionAsked = app.notificationPermissionAsked,
            presentationMode = app.presentationMode,
            overlayDurationSec = app.overlayDurationSec,
            intervalMode = reminder.mode == ReminderMode.INTERVAL,
            intervalMinutes = reminder.intervalMinutes,
            quietHoursStart = reminder.quietHoursStart,
            quietHoursEnd = reminder.quietHoursEnd,
            syncConfigured = ContentApiConfig.BASE_URL.startsWith("https://"),
        )
    }.combine(historyStore.prefs) { base, rotation ->
        base.copy(rotation = rotation)
    }.combine(syncPrefs.wifiOnlyMedia) { base, wifi ->
        base.copy(wifiOnlyMedia = wifi)
    }.combine(syncPrefs.autoVideoDownloads) { base, auto ->
        base.copy(autoVideoDownloads = auto)
    }.combine(syncPrefs.downloadControl) { base, control ->
        base.copy(downloadControl = control)
    }.combine(contentRepository.observeMedia()) { base, media ->
        base.copy(videoCounts = VideoCounts.of(media))
    }.combine(extras) { base, x ->
        base.copy(
            distribution = x.distribution,
            syncRevision = x.syncRevision,
            lastSyncSuccessMs = x.lastSuccessMs,
            lastSyncError = x.lastError,
            recentDeliveries = x.deliveries,
        )
    }.combine(systemStatus) { base, sys ->
        base.copy(
            systemNotificationsEnabled = sys.notificationsAllowed,
            channelsEnabled = sys.channelsEnabled,
            exactAlarmEnabled = sys.exactAlarmAllowed,
            batteryUnrestricted = sys.batteryUnrestricted,
            backgroundRestricted = sys.backgroundRestricted,
            overlayGranted = sys.overlayGranted,
        )
    }.combine(errorMessage) { base, error ->
        base.copy(errorMessage = error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationsUiState())

    private fun launchUpdate(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO + failureHandler) {
            updateMutex.withLock { block() }
        }
    }

    fun consumeError() { errorMessage.value = null }

    /** الإشعارات العامة — master switch over every scheduled notification. */
    fun setMaster(enabled: Boolean) = launchUpdate {
        appPrefs.setNotificationsEnabled(enabled)
        NotificationGate.masterEnabled = enabled
        notificationCoordinator.reconcile()
    }

    /** The general rotating stream (adhkar, prayer, hereafter, work/rizq, posts, intentions). */
    fun setGeneral(enabled: Boolean) = launchUpdate {
        reminderRepository.updateSettings { it.copy(enabled = enabled) }
        if (enabled) reminderScheduler.scheduleNext() else reminderScheduler.cancel()
    }

    fun setPrayer(enabled: Boolean) = launchUpdate {
        prayerPrefs.setRemindersEnabled(enabled)
        prayerScheduler.scheduleNext()
    }

    fun setAdhkar(enabled: Boolean) = launchUpdate {
        adhkarPrefs.setAll(enabled)
        adhkarScheduler.scheduleNext()
    }

    /** "General posts": blend opted-in posts, character and intention items into the stream. */
    fun setContent(enabled: Boolean) = launchUpdate {
        reminderPrefs.setIncludeContentInReminders(enabled)
    }

    fun setCategory(category: RotationCategory, enabled: Boolean) = launchUpdate {
        historyStore.setCategory(category, enabled)
    }

    fun setIntervalMinutes(minutes: Int) = launchUpdate {
        reminderRepository.updateSettings { it.copy(mode = ReminderMode.INTERVAL, intervalMinutes = minutes) }
        reminderScheduler.scheduleNext()
    }

    /**
     * Choosing the floating card without the special access sends the user to the system page instead;
     * the choice is stored only when access is actually granted, so the setting never lies.
     */
    fun setPresentation(mode: PresentationMode) {
        if (mode == PresentationMode.OVERLAY && !OverlayAccess.canDrawOverlays(getApplication<Application>())) {
            OverlayAccess.openOverlaySettings(getApplication<Application>())
            return
        }
        launchUpdate { appPrefs.setPresentationMode(mode) }
    }

    fun setOverlayDuration(seconds: Int) = launchUpdate { appPrefs.setOverlayDurationSec(seconds) }

    fun setWifiOnlyMedia(enabled: Boolean) = launchUpdate { syncPrefs.setWifiOnlyMedia(enabled) }

    /** Off: no automatic video downloads (queued automatic ones are cancelled); cached videos stay. */
    fun setAutoVideoDownloads(enabled: Boolean) = launchUpdate {
        syncPrefs.setAutoVideoDownloads(enabled)
        val app = getApplication<Application>()
        if (enabled) com.wadhakkir.feature.content.sync.MediaDownloadScheduler.enqueueAutoIfAllowed(app, syncPrefs)
        else com.wadhakkir.feature.content.sync.MediaDownloadScheduler.cancelAll(app)
    }

    fun pauseDownloads() = launchUpdate {
        mediaCache?.let { com.wadhakkir.feature.content.sync.MediaDownloadScheduler.pause(getApplication<Application>(), syncPrefs, it) }
    }

    fun stopDownloads() = launchUpdate {
        mediaCache?.let { com.wadhakkir.feature.content.sync.MediaDownloadScheduler.stop(getApplication<Application>(), syncPrefs, it) }
    }

    fun resumeDownloads() = launchUpdate {
        com.wadhakkir.feature.content.sync.MediaDownloadScheduler.resume(getApplication<Application>(), syncPrefs)
    }

    fun checkForUpdates() {
        ContentSyncScheduler.syncNow(getApplication<Application>())
    }

    suspend fun markNotificationPermissionAsked() = withContext(Dispatchers.IO) {
        appPrefs.setNotificationPermissionAsked(true)
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshStatus()
        if (granted) reconcileNotifications()
    }

    fun reconcileNotifications() = launchUpdate {
        notificationCoordinator.reconcile()
        refreshStatus()
    }

    fun openAppNotificationSettings() {
        NotificationAccess.openAppNotificationSettings(getApplication<Application>())
    }

    fun openExactAlarmSettings() {
        NotificationAccess.openExactAlarmSettings(getApplication<Application>())
    }

    fun openOverlaySettings() {
        OverlayAccess.openOverlaySettings(getApplication<Application>())
    }

    /** Open the user-controlled battery-optimization settings (never the request dialog). */
    fun openBatterySettings() {
        BackgroundRestrictions.openBatteryOptimizationSettings(getApplication<Application>())
    }

    /** Open this app's system settings page (where OEM battery/auto-start controls live). */
    fun openAppSettings() {
        BackgroundRestrictions.openAppDetailsSettings(getApplication<Application>())
    }

    /** The text the user may share after a device test. Built on demand, never stored or sent. */
    suspend fun deliveryReport(): String = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val now = System.currentTimeMillis()
        val next = mapOf(
            "general" to reminderRepository.nextReminderTime(now),
            "prayer" to prayerScheduler.nextReminderMs(now),
            "adhkar" to adhkarScheduler.nextReminderMs(now),
            "adhan" to adhanScheduler?.nextDue(now)?.atMs,
        )
        ReminderDiagnostics.report(
            facts = ReminderDiagnostics.facts(app, channelIds, next),
            entries = ReminderDeliveryLog.get(app).entries(),
            zone = java.time.ZoneId.systemDefault(),
        )
    }

    private companion object {
        const val TAG = "WaNotificationsUi"
    }
}

@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel,
    onBack: () -> Unit,
    onOpenReminderTiming: () -> Unit,
    onOpenContentSettings: () -> Unit,
    onOpenAdhkar: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenFasting: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }

    // Re-check every capability whenever the screen resumes, so returning from a system settings
    // page shows the real state immediately - never a stale "enabled".
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestPermission: () -> Unit = {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationAccess.hasRuntimePermission(context) &&
            !state.notificationPermissionAsked
        ) {
            scope.launch {
                viewModel.markNotificationPermissionAsked()
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.openAppNotificationSettings()
        }
    }

    WaScreen(title = "الإشعارات", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, top = WaTheme.spacing.sm, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            state.errorMessage?.let { message ->
                item(key = "error") {
                    WaCard {
                        Text(message, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.error)
                        TextButton(onClick = viewModel::consumeError) { Text("حسنًا") }
                    }
                }
            }

            item(key = "status") { StatusCard(state, viewModel, onRequestPermission = requestPermission) }

            item(key = "master") {
                WaCard {
                    SwitchRow(
                        title = "الإشعارات العامة",
                        subtitle = "المفتاح الرئيسي لكل الإشعارات. عند إيقافه تتوقف جميع التذكيرات.",
                        checked = state.masterEnabled,
                        enabled = true,
                        onCheckedChange = viewModel::setMaster,
                    )
                }
            }

            item(key = "capabilities") { CapabilitiesCard(state, viewModel, requestPermission) }

            item(key = "presentation") { PresentationCard(state, viewModel) }

            item(key = "stream") { StreamCard(state, viewModel, onOpenContentSettings) }

            item(key = "frequency") { FrequencyCard(state, viewModel, onOpenReminderTiming) }

            item(key = "fixed") {
                WaCard {
                    SectionHeader("التنبيهات المستقلة")
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "تنبيهات الصلاة وأذكار الصباح والمساء والنوم مستقلة عن تدوير المحتوى، ولا يزاحمها شيء.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaTheme.colors.textSecondary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    SwitchRow(
                        title = "تذكيرات الصلاة",
                        subtitle = if (state.prayerConfigured) "نيّة قبل الصلاة وأذكار بعدها، وورد بعد الفجر." else "اختر المدينة أو حدّد موقعك لتفعيل المواقيت.",
                        checked = state.prayerEnabled,
                        enabled = state.masterEnabled,
                        onCheckedChange = viewModel::setPrayer,
                    )
                    LinkRow("إعدادات الصلاة والمدينة", onOpenPrayer)
                    ThinDivider()
                    SwitchRow(
                        title = "أذكار الصباح والمساء والنوم",
                        subtitle = "تذكير بأذكار الصباح بعد الفجر، والمساء بعد العصر، والنوم.",
                        checked = state.adhkarEnabled,
                        enabled = state.masterEnabled,
                        onCheckedChange = viewModel::setAdhkar,
                    )
                    LinkRow("أوقات الأذكار التفصيلية", onOpenAdhkar)
                    ThinDivider()
                    LinkRow("تذكيرات الصيام", onOpenFasting)
                }
            }

            item(key = "updates") { UpdatesCard(state, viewModel) }

            item(key = "background") { BackgroundReliabilityCard(state, viewModel) }

            item(key = "delivery_log") { DeliveryLogCard(state.recentDeliveries, viewModel) }


        }
    }
}

@Composable
private fun CapabilitiesCard(state: NotificationsUiState, viewModel: NotificationsViewModel, requestPermission: () -> Unit) {
    WaCard {
        SectionHeader("حالة الأذونات")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        PermissionRow(
            title = "إذن الإشعارات",
            essential = true,
            state = if (state.systemNotificationsEnabled) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
            stateText = if (state.systemNotificationsEnabled) "مفعّل" else "غير مفعّل",
            description = "ضروري لوصول التذكيرات بشكل طبيعي.",
            actionLabel = if (state.systemNotificationsEnabled) "إعدادات الإشعارات" else "تفعيل الإشعارات",
            onAction = if (state.systemNotificationsEnabled) viewModel::openAppNotificationSettings else requestPermission,
        )
        ThinDivider()
        PermissionRow(
            title = "التذكيرات العائمة (العرض فوق التطبيقات)",
            essential = false,
            state = if (state.overlayGranted) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
            stateText = if (state.overlayGranted) "مسموح" else "غير مسموح",
            description = "اختياري. إذن خاص يُمنح من إعدادات النظام. بدونه تصلك التذكيرات كإشعارات عادية.",
            actionLabel = "فتح إعدادات العرض فوق التطبيقات",
            onAction = viewModel::openOverlaySettings,
        )
        ThinDivider()
        PermissionRow(
            title = "العمل في الخلفية (البطارية)",
            essential = false,
            state = if (state.batteryUnrestricted) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
            stateText = if (state.batteryUnrestricted) "غير مقيّد" else "مقيّد بتوفير البطارية",
            description = "اختياري. يزيد ثبات وصول التذكيرات وأنت خارج التطبيق ولا يضمنها على كل جهاز.",
            actionLabel = "فتح إعدادات البطارية",
            onAction = viewModel::openBatterySettings,
        )
        ThinDivider()
        PermissionRow(
            title = "التنبيهات الدقيقة",
            essential = false,
            state = if (state.exactAlarmEnabled) PermissionRowState.GRANTED else PermissionRowState.UNAVAILABLE,
            stateText = if (state.exactAlarmEnabled) "مسموح" else "غير مسموح — تعمل التذكيرات بتوقيت تقريبي",
            description = "اختياري. بدونه قد تتأخر التذكيرات قليلًا؛ لا تتوقف.",
            actionLabel = if (state.exactAlarmEnabled) null else "فتح إعدادات التنبيهات الدقيقة",
            onAction = viewModel::openExactAlarmSettings,
        )
    }
}

@Composable
private fun PresentationCard(state: NotificationsUiState, viewModel: NotificationsViewModel) {
    WaCard {
        SectionHeader("طريقة عرض التذكير")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "بطاقة عائمة هادئة تنزلق من يمين الشاشة بدل إشعار الأعلى، أو إشعار عادي. يصلك التذكير بإحدى الطريقتين فقط، ويعود إلى الإشعار العادي إن لم تتوفر البطاقة.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            FilterChip(
                selected = state.presentationMode == PresentationMode.NOTIFICATION,
                onClick = { viewModel.setPresentation(PresentationMode.NOTIFICATION) },
                label = { Text("إشعار عادي") },
            )
            FilterChip(
                selected = state.presentationMode == PresentationMode.OVERLAY && state.overlayGranted,
                onClick = { viewModel.setPresentation(PresentationMode.OVERLAY) },
                label = { Text("بطاقة عائمة") },
            )
        }
        if (state.presentationMode == PresentationMode.OVERLAY && !state.overlayGranted) {
            Spacer(Modifier.height(WaTheme.spacing.xs))
            Text(
                "إذن العرض فوق التطبيقات غير ممنوح حاليًا؛ تصلك التذكيرات كإشعارات عادية حتى تمنحه.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.warning,
            )
        }
        if (state.presentationMode == PresentationMode.OVERLAY && state.overlayGranted) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text("مدة بقاء البطاقة", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                listOf(6, 10, 15, 30).forEach { sec ->
                    FilterChip(
                        selected = state.overlayDurationSec == sec,
                        onClick = { viewModel.setOverlayDuration(sec) },
                        label = { Text("${arabicNumber(sec)} ث") },
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamCard(state: NotificationsUiState, viewModel: NotificationsViewModel, onOpenContentSettings: () -> Unit) {
    WaCard {
        SectionHeader("محتوى التذكيرات")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        SwitchRow(
            title = "النوايا ومنشور المساء",
            subtitle = "تذكّر نية العمل والطعام في بداية يومك.",
            checked = state.generalEnabled,
            enabled = state.masterEnabled,
            onCheckedChange = viewModel::setGeneral,
        )
        val on = state.masterEnabled && state.generalEnabled
        ThinDivider()
        SwitchRow("المنشورات", "منشور واحد في موعد المساء.", state.rotation.posts && state.contentEnabled, on) {
            viewModel.setContent(it)
            viewModel.setCategory(RotationCategory.POST, it)
        }
        LinkRow("اختيار المنشورات", onOpenContentSettings)
        Text(
            "الموعد الافتراضي للنيّة ٧ صباحًا، وللمنشور ٩ مساءً.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun FrequencyCard(state: NotificationsUiState, viewModel: NotificationsViewModel, onOpenReminderTiming: () -> Unit) {
    WaCard {
        SectionHeader("التكرار")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            com.wadhakkir.feature.reminder.domain.ReminderSchedule.intervals.forEach { (minutes, label) ->
                FilterChip(
                    selected = state.intervalMode && state.intervalMinutes == minutes,
                    onClick = { viewModel.setIntervalMinutes(minutes) },
                    enabled = state.masterEnabled && state.generalEnabled,
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "التكرار للنوايا فقط. مواعيد الصلاة والأذكار مستقلة.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        val quiet = if (state.quietHoursStart != null && state.quietHoursEnd != null) {
            "ساعات الهدوء: ${clock(state.quietHoursStart)} – ${clock(state.quietHoursEnd)}"
        } else {
            "ساعات الهدوء غير مضبوطة"
        }
        Text(quiet, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        LinkRow("ضبط ساعات الهدوء والأوقات والحدّ اليومي", onOpenReminderTiming)
    }
}

@Composable
private fun UpdatesCard(state: NotificationsUiState, viewModel: NotificationsViewModel) {
    WaCard {
        SectionHeader("تحديث المحتوى")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            if (!state.syncConfigured) {
                "خادم المحتوى غير مفعّل في هذا الإصدار؛ يعمل التطبيق بالمحتوى المضمّن دون إنترنت."
            } else if (state.lastSyncSuccessMs > 0) {
                "آخر تحديث ناجح: رقم الإصدار ${arabicNumber(state.syncRevision.toInt())}."
            } else {
                "لم يتم التحديث بعد. يعمل التطبيق بالمحتوى المضمّن."
            },
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        if (state.lastSyncError != null) {
            Text(
                "تعذّر آخر تحديث؛ المحتوى المحفوظ سليم ولم يتغيّر.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.warning,
            )
        }
        TextButton(onClick = viewModel::checkForUpdates, enabled = state.syncConfigured) { Text("التحقق من وجود تحديثات") }
        ThinDivider()
        Text(
            "نصوص المنشورات تُحدَّث عند الاتصال بالإنترنت وتبقى محفوظة للقراءة دون اتصال.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        ThinDivider()
        SectionHeader("تنزيل الفيديو")
        SwitchRow(
            title = "تنزيل فيديو المنشورات تلقائيًا",
            subtitle = "يُنزَّل بعد التحديث عند وجود اتصال فقط. إيقافه لا يحذف ما نُزِّل.",
            checked = state.autoVideoDownloads,
            enabled = true,
            onCheckedChange = viewModel::setAutoVideoDownloads,
        )
        SwitchRow(
            title = "عبر Wi-Fi فقط",
            subtitle = "للتنزيل التلقائي. «تنزيل الآن» من صفحة المنشور يستخدم أي اتصال.",
            checked = state.wifiOnlyMedia,
            enabled = state.autoVideoDownloads,
            onCheckedChange = viewModel::setWifiOnlyMedia,
        )
        val c = state.videoCounts
        Text(
            "متاح دون اتصال: ${arabicNumber(c.offline)} • قيد التنزيل: ${arabicNumber(c.downloading)} • " +
                "غير منزَّل: ${arabicNumber(c.notDownloaded)} • تعذّر: ${arabicNumber(c.failed)}",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        Text(
            when (state.downloadControl) {
                com.wadhakkir.feature.content.sync.DownloadControl.ACTIVE -> "حالة التنزيل: نشط."
                com.wadhakkir.feature.content.sync.DownloadControl.PAUSED -> "حالة التنزيل: متوقف مؤقتًا. يُستأنف الملف الحالي من بدايته."
                com.wadhakkir.feature.content.sync.DownloadControl.STOPPED -> "حالة التنزيل: متوقف. أُلغيت التنزيلات الجارية والمنتظرة وحُذفت الملفات الناقصة."
            },
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            if (state.downloadControl == com.wadhakkir.feature.content.sync.DownloadControl.ACTIVE) {
                TextButton(onClick = viewModel::pauseDownloads) { Text("إيقاف مؤقت") }
            } else {
                TextButton(onClick = viewModel::resumeDownloads) { Text("استئناف") }
            }
            if (state.downloadControl != com.wadhakkir.feature.content.sync.DownloadControl.STOPPED) {
                TextButton(onClick = viewModel::stopDownloads) { Text("إيقاف وإلغاء كل التنزيلات") }
            }
        }
    }
}

/** Counts of uploaded videos by local state. */
data class VideoCounts(val offline: Int = 0, val downloading: Int = 0, val notDownloaded: Int = 0, val failed: Int = 0) {
    companion object {
        fun of(media: List<com.wadhakkir.feature.content.data.ContentMediaEntity>): VideoCounts {
            val videos = media.filter { it.kind == "VIDEO" }
            return VideoCounts(
                offline = videos.count { it.state == com.wadhakkir.feature.content.data.MediaState.DOWNLOADED },
                downloading = videos.count { it.state == com.wadhakkir.feature.content.data.MediaState.DOWNLOADING },
                notDownloaded = videos.count { it.state == com.wadhakkir.feature.content.data.MediaState.NOT_DOWNLOADED },
                failed = videos.count { it.state == com.wadhakkir.feature.content.data.MediaState.FAILED },
            )
        }
    }
}

private fun arabicNumber(n: Int): String =
    n.toString().map { c -> if (c in '0'..'9') ('٠' + (c - '0')) else c }.joinToString("")

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/**
 * Background reliability: battery-optimization status (+ a shortcut to the user-controlled system
 * setting) and, on manufacturers with extra limits, concise manual steps plus an app-settings
 * shortcut. Honest about what this does and does not guarantee; status is re-read on resume.
 */
@Composable
private fun BackgroundReliabilityCard(state: NotificationsUiState, viewModel: NotificationsViewModel) {
    WaCard {
        SectionHeader("موثوقية التذكيرات في الخلفية")
        Spacer(Modifier.height(WaTheme.spacing.sm))

        val (icon, line, tint) = if (state.batteryUnrestricted) {
            Triple(Icons.Outlined.CheckCircle, "استخدام البطارية: غير مقيّد", WaTheme.colors.success)
        } else {
            Triple(Icons.Outlined.Warning, "استخدام البطارية: مقيّد", WaTheme.colors.warning)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                line,
                style = MaterialTheme.typography.bodyLarge,
                color = WaTheme.colors.textPrimary,
                modifier = Modifier.padding(start = WaTheme.spacing.sm),
            )
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "عندما يكون استخدام البطارية «غير مقيّد» تصل التذكيرات بثبات أكبر وأنت خارج التطبيق. هذا إعداد تتحكم فيه أنت من النظام، وفتحه لا يعني تفعيله تلقائيًا.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        if (state.backgroundRestricted) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                "قيود الخلفية مفعّلة لهذا التطبيق في النظام؛ قد تتأخر التذكيرات حتى تزيلها.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.warning,
            )
        }
        if (!state.batteryUnrestricted || state.backgroundRestricted) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            WaPrimaryButton(
                text = "فتح إعدادات البطارية",
                onClick = { viewModel.openBatterySettings() },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = { viewModel.openAppSettings() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("فتح إعدادات التطبيق في النظام") }
        }

        viewModel.oemGuidance?.let { oem ->
            ThinDivider()
            Text(oem.label, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
            Spacer(Modifier.height(WaTheme.spacing.xs))
            oem.steps.forEach { step ->
                Text("• $step", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
            Spacer(Modifier.height(WaTheme.spacing.sm))
            TextButton(onClick = { viewModel.openAppSettings() }) { Text("فتح إعدادات التطبيق") }
        }
    }
}

/** What really happened to the latest alarms, with an export only the user can start. */
@Composable
private fun DeliveryLogCard(entries: List<DeliveryLogEntry>, viewModel: NotificationsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    WaCard {
        SectionHeader("سجل وصول التذكيرات")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "يُحفظ على جهازك فقط: نوع التذكير وموعده ووقت وصوله ونتيجته، دون نصّه. لا يُرسل إلا إذا شاركته أنت، وقد تدل أوقات الصلاة فيه على منطقتك.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        if (entries.isEmpty()) {
            Text("لم يصل أي تذكير بعد.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
        }
        entries.forEach { e ->
            Text(
                "${familyLabel(e.family)} • ${slotTime(e.scheduledMs)} • ${outcomeLabel(e)}",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textPrimary,
            )
        }
        TextButton(
            onClick = {
                scope.launch {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, viewModel.deliveryReport())
                    context.startActivity(Intent.createChooser(send, null))
                }
            },
        ) { Text("مشاركة تقرير الوصول") }
    }
}

private fun slotTime(ms: Long): String {
    val local = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    return TaskSchedule.formatTime(local.hour * 60 + local.minute, use24h = false)
}

private fun familyLabel(family: ReminderFamily): String = when (family) {
    ReminderFamily.GENERAL -> "النوايا والمنشورات"
    ReminderFamily.PRAYER -> "الصلاة"
    ReminderFamily.ADHKAR -> "الأذكار"
    ReminderFamily.ADHAN -> "الأذان"
    ReminderFamily.FASTING -> "الصيام"
}

private fun outcomeLabel(e: DeliveryLogEntry): String = when (e.outcome) {
    DeliveryOutcome.POSTED -> {
        val late = (e.latenessMs / 60_000L).toInt()
        if (late <= 0) "وصل في موعده" else "وصل متأخرًا ${arabicNumber(late)} د"
    }
    DeliveryOutcome.BLOCKED -> "منعه إعداد الإشعارات"
    DeliveryOutcome.NOTHING_TO_SHOW -> "لا يوجد محتوى جديد"
    DeliveryOutcome.SKIPPED_LATE -> "تُخطّي لتأخره"
    DeliveryOutcome.SKIPPED_QUIET -> "تُخطّي لساعات الهدوء"
    DeliveryOutcome.SKIPPED_DUPLICATE -> "تُخطّي لأنه مكرر"
}

@Composable
private fun StatusCard(
    state: NotificationsUiState,
    viewModel: NotificationsViewModel,
    onRequestPermission: () -> Unit,
) {
    val (icon, text, tint) = when (state.status) {
        NotificationStatus.ENABLED -> Triple(Icons.Outlined.CheckCircle, "الإشعارات مفعّلة", WaTheme.colors.success)
        NotificationStatus.NEEDS_PERMISSION -> Triple(Icons.Outlined.Warning, "الإشعارات تحتاج إذنًا", WaTheme.colors.warning)
        NotificationStatus.NEEDS_EXACT_ALARM -> Triple(Icons.Outlined.Schedule, "التنبيهات الدقيقة تحتاج تفعيلًا", WaTheme.colors.warning)
        NotificationStatus.OFF -> Triple(Icons.Outlined.NotificationsOff, "الإشعارات متوقفة", WaTheme.colors.textSecondary)
    }
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Text(
                text,
                style = MaterialTheme.typography.titleMedium,
                color = WaTheme.colors.textPrimary,
                modifier = Modifier.padding(start = WaTheme.spacing.sm),
            )
        }
        when (state.status) {
            NotificationStatus.NEEDS_PERMISSION -> {
                Spacer(Modifier.height(WaTheme.spacing.sm))
                Text(
                    if (!state.systemNotificationsEnabled) {
                        "لم يسمح النظام للتطبيق بإظهار الإشعارات. امنح الإذن أو فعّله من إعدادات النظام."
                    } else {
                        "إحدى قنوات التذكير متوقفة في إعدادات النظام. فعّل القنوات لاستئناف الوصول."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.sm))
                WaPrimaryButton(
                    text = if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !state.notificationPermissionAsked
                    ) "السماح بالإشعارات" else "فتح إعدادات الإشعارات",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            NotificationStatus.NEEDS_EXACT_ALARM -> {
                Spacer(Modifier.height(WaTheme.spacing.sm))
                Text(
                    "لتوصيل التذكيرات في وقتها بدقة على Android 12+ يلزم السماح بالتنبيهات الدقيقة. التذكيرات تعمل بدونها لكن قد تتأخر قليلًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.sm))
                WaPrimaryButton(
                    text = "فتح إعدادات التنبيهات الدقيقة",
                    onClick = { viewModel.openExactAlarmSettings() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            NotificationStatus.OFF -> {
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "أوقفت الإشعارات العامة. فعّل المفتاح الرئيسي أدناه لاستئنافها.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }
            NotificationStatus.ENABLED -> {}
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.padding(top = 2.dp)) { Text(label) }
}

@Composable
private fun ThinDivider() {
    androidx.compose.material3.HorizontalDivider(
        color = WaTheme.colors.border,
        modifier = Modifier.padding(vertical = WaTheme.spacing.xs),
    )
}

@Composable
private fun HonestNoteCard() {
    WaCard {
        Text(
            "التذكيرات محلية على جهازك وتعمل دون إنترنت. Android قد يؤخّر بعض التذكيرات أثناء وضع توفير الطاقة (Doze) بحسب الجهاز والمصنّع؛ نستخدم تنبيهًا دقيقًا عند السماح به وبديلًا تقريبيًا عند عدمه.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
    }
}
