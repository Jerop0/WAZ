package com.wadhakkir.feature.reminder.ui

import com.wadhakkir.feature.notice.ui.NoticeFormCards
import com.wadhakkir.feature.notice.domain.NoticeForm
import android.Manifest
import android.app.Application
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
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
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.SetupStatus
import com.wadhakkir.core.notifications.SetupStatusReader
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.sync.ContentSyncPrefs
import com.wadhakkir.feature.content.sync.MediaDownloadScheduler
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The single honest overall status of app notifications, in priority order. */
enum class NotificationStatus { ENABLED, NEEDS_PERMISSION, NEEDS_EXACT_ALARM, OFF }

data class NotificationsUiState(
    val masterEnabled: Boolean = true,
    val noticeForm: NoticeForm = NoticeForm.FULL,
    val systemNotificationsEnabled: Boolean = true,
    val channelsEnabled: Boolean = true,
    val notificationPermissionAsked: Boolean = false,
    val exactAlarmEnabled: Boolean = true,
    val batteryUnrestricted: Boolean = true,
    val backgroundRestricted: Boolean = false,
    val wifiOnlyMedia: Boolean = true,
    val autoVideoDownloads: Boolean = true,
    /** Uploaded videos on this device by state: offline / downloading / not downloaded / failed. */
    val videoCounts: VideoCounts = VideoCounts(),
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
 * الإشعارات: is it working, what arrives and when, and what to do when a reminder is late. There is nothing to
 * tune here; the choices around the prayers and the fasting reminders live on their own pages. Every Android
 * capability is read again whenever the screen resumes, so it never shows a stale "enabled".
 */
class NotificationsViewModel(
    application: Application,
    private val appPrefs: AppPrefs,
    private val notificationCoordinator: NotificationCoordinator,
    private val syncPrefs: ContentSyncPrefs,
    contentRepository: ContentLibraryRepository,
) : AndroidViewModel(application) {

    private val updateMutex = Mutex()
    private val errorMessage = MutableStateFlow<String?>(null)
    private val failureHandler = CoroutineExceptionHandler { _, error ->
        Log.e(TAG, "saving a notification setting failed", error)
        errorMessage.value = "تعذّر حفظ الإعداد. حاول مرة أخرى."
    }

    private val channelIds = listOf(AlertChannel.PRAYER.id, AlertChannel.ADHAN.id, AlertChannel.DAILY.id)
    private val systemStatus = MutableStateFlow(readSystemStatus())

    private fun readSystemStatus(): SetupStatus = SetupStatusReader.read(getApplication<Application>(), channelIds)

    fun refreshStatus() { systemStatus.value = readSystemStatus() }

    /** Manufacturer-specific background guidance for this device, or null if none is known. */
    val oemGuidance: BackgroundRestrictions.OemGuidance? = BackgroundRestrictions.oemGuidance()

    val uiState: StateFlow<NotificationsUiState> = combine(
        appPrefs.settings, syncPrefs.wifiOnlyMedia, syncPrefs.autoVideoDownloads, contentRepository.observeMedia(), systemStatus,
    ) { app, wifi, auto, media, system ->
        NotificationsUiState(
            masterEnabled = app.notificationsEnabled,
            noticeForm = app.noticeForm,
            notificationPermissionAsked = app.notificationPermissionAsked,
            systemNotificationsEnabled = system.notificationsAllowed,
            channelsEnabled = system.channelsEnabled,
            exactAlarmEnabled = system.exactAlarmAllowed,
            batteryUnrestricted = system.batteryUnrestricted,
            backgroundRestricted = system.backgroundRestricted,
            wifiOnlyMedia = wifi,
            autoVideoDownloads = auto,
            videoCounts = VideoCounts.of(media),
        )
    }.combine(errorMessage) { state, error -> state.copy(errorMessage = error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationsUiState())

    private fun launchUpdate(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO + failureHandler) { updateMutex.withLock { block() } }
    }

    fun consumeError() { errorMessage.value = null }

    /** The one switch over everything the app sends. */
    fun setMaster(enabled: Boolean) = launchUpdate {
        appPrefs.setNotificationsEnabled(enabled)
        NotificationGate.masterEnabled = enabled
        notificationCoordinator.reconcile()
    }

    /** Read when the next notification is made; nothing has to be armed again. */
    fun setNoticeForm(form: NoticeForm) = launchUpdate { appPrefs.setNoticeForm(form) }

    fun setWifiOnlyMedia(enabled: Boolean) = launchUpdate { syncPrefs.setWifiOnlyMedia(enabled) }

    /** Off: no automatic video downloads (queued automatic ones are cancelled); cached videos stay. */
    fun setAutoVideoDownloads(enabled: Boolean) = launchUpdate {
        syncPrefs.setAutoVideoDownloads(enabled)
        val app = getApplication<Application>()
        if (enabled) {
            // A download that was paused or stopped with the controls of an older version starts again too.
            MediaDownloadScheduler.resume(app, syncPrefs)
            MediaDownloadScheduler.enqueueAutoIfAllowed(app, syncPrefs)
        } else {
            MediaDownloadScheduler.cancelAll(app)
        }
    }

    suspend fun markNotificationPermissionAsked() = withContext(Dispatchers.IO) { appPrefs.setNotificationPermissionAsked(true) }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshStatus()
        if (granted) launchUpdate {
            notificationCoordinator.reconcile()
            refreshStatus()
        }
    }

    fun openAppNotificationSettings() { NotificationAccess.openAppNotificationSettings(getApplication<Application>()) }
    fun openExactAlarmSettings() { NotificationAccess.openExactAlarmSettings(getApplication<Application>()) }
    /** The user-controlled battery settings page (never the request dialog). */
    fun openBatterySettings() { BackgroundRestrictions.openBatteryOptimizationSettings(getApplication<Application>()) }
    /** This app's system page, where manufacturers put their own battery and auto-start controls. */
    fun openAppSettings() { BackgroundRestrictions.openAppDetailsSettings(getApplication<Application>()) }

    private companion object { const val TAG = "WaNotificationsUi" }
}

@Composable
fun NotificationsScreen(viewModel: NotificationsViewModel, onBack: () -> Unit, onOpenPrayerAlerts: () -> Unit, onOpenFasting: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }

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
                        title = "كل الإشعارات",
                        subtitle = "أوقفه ليتوقف كل ما يرسله التطبيق، حتى الأذان. تبقى اختياراتك محفوظة.",
                        checked = state.masterEnabled,
                        enabled = true,
                        onCheckedChange = viewModel::setMaster,
                    )
                }
            }
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    SectionHeader("شكل الإشعارات")
                    NoticeFormCards(state.noticeForm, viewModel::setNoticeForm)
                }
            }
            item(key = "what") { WhatArrivesCard(onOpenPrayerAlerts, onOpenFasting) }
            item(key = "background") { BackgroundReliabilityCard(state, viewModel) }
            item(key = "videos") { VideosCard(state, viewModel) }
        }
    }
}

/** Everything the app sends, in the order of the day. The two daily posts have no settings on purpose. */
@Composable
private fun WhatArrivesCard(onOpenPrayerAlerts: () -> Unit, onOpenFasting: () -> Unit) {
    WaCard {
        SectionHeader("ماذا يصلك؟")
        listOf(
            "قبل كل صلاة" to "النية والتهيؤ واسم من أسماء الله وآية.",
            "عند دخول الوقت" to "الأذان أو نغمة قصيرة، كما تختار.",
            "بعد كل صلاة" to "أذكار الصلاة وفائدة من فوائد الذكر.",
            "٧ صباحًا" to "منشور الصباح.",
            "٩ مساءً" to "منشور المساء.",
        ).forEach { (time, what) ->
            Column(Modifier.padding(vertical = WaTheme.spacing.xs)) {
                Text(time, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                Text(what, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            }
        }
        ThinDivider()
        LinkRow("تغيير تنبيهات الصلاة", onOpenPrayerAlerts)
        LinkRow("تغيير تذكيرات الصيام", onOpenFasting)
    }
}

@Composable
private fun VideosCard(state: NotificationsUiState, viewModel: NotificationsViewModel) {
    WaCard {
        SectionHeader("فيديو المنشورات")
        SwitchRow(
            title = "تنزيل الفيديو تلقائيًا",
            subtitle = "لتشاهده لاحقًا بلا إنترنت. إيقافه لا يحذف ما نُزِّل.",
            checked = state.autoVideoDownloads, enabled = true, onCheckedChange = viewModel::setAutoVideoDownloads,
        )
        SwitchRow(
            title = "عبر Wi-Fi فقط",
            subtitle = "حتى لا يستهلك باقة الهاتف.",
            checked = state.wifiOnlyMedia, enabled = state.autoVideoDownloads, onCheckedChange = viewModel::setWifiOnlyMedia,
        )
        if (state.videoCounts.offline > 0) {
            Text("على هاتفك الآن: ${arabicNumber(state.videoCounts.offline)} فيديو.",
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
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

/**
 * Background reliability: battery-optimization status (+ a shortcut to the user-controlled system
 * setting) and, on manufacturers with extra limits, concise manual steps plus an app-settings
 * shortcut. Honest about what this does and does not guarantee; status is re-read on resume.
 */
@Composable
private fun BackgroundReliabilityCard(state: NotificationsUiState, viewModel: NotificationsViewModel) {
    WaCard {
        SectionHeader("تتأخر الإشعارات أو لا تصل؟")
        Spacer(Modifier.height(WaTheme.spacing.sm))

        val (icon, line, tint) = if (state.batteryUnrestricted) {
            Triple(Icons.Outlined.CheckCircle, "البطارية: لا تمنع الإشعارات", WaTheme.colors.success)
        } else {
            Triple(Icons.Outlined.Warning, "البطارية: قد تؤخّر الإشعارات", WaTheme.colors.warning)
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
            "افتح إعدادات البطارية واختر «غير مقيّد» لتطبيق وَذَكِّر، فتصل الإشعارات في وقتها والتطبيق مغلق.",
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
                        "أحد أنواع الإشعارات متوقف في إعدادات الهاتف. افتحها وفعّله."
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
                    "اسمح بالتنبيهات الدقيقة ليصلك الأذان في دقيقته. بدونها تصل الإشعارات وقد تتأخر قليلًا.",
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
                    "أوقفتَ كل الإشعارات. شغّل المفتاح بالأسفل لتعود.",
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
