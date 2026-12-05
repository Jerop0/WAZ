package com.wadhakkir.feature.reminder.ui

import android.Manifest
import android.app.Application
import android.os.Build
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.azkar.data.AdhkarReminderPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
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

/**
 * The single honest overall status of app notifications, in priority order.
 */
enum class NotificationStatus { ENABLED, NEEDS_PERMISSION, NEEDS_EXACT_ALARM, OFF }

data class NotificationsUiState(
    val masterEnabled: Boolean = true,
    val generalEnabled: Boolean = false,
    val prayerEnabled: Boolean = false,
    val prayerConfigured: Boolean = false,
    val adhkarEnabled: Boolean = false,
    val contentEnabled: Boolean = true,
    val systemNotificationsEnabled: Boolean = true,
    val channelsEnabled: Boolean = true,
    val notificationPermissionAsked: Boolean = false,
    val exactAlarmEnabled: Boolean = true,
    val batteryUnrestricted: Boolean = true,
    val backgroundRestricted: Boolean = false,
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
 * The simple, single notifications screen: an honest status line plus five plain on/off switches,
 * one per real notification source. Detailed timing lives in the existing screens (reminder timing,
 * content selection, adhkar windows, prayer settings) which this screen only links to — it never
 * duplicates or redesigns them.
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
) : AndroidViewModel(application) {

    private val reminderPrefs = ReminderPreferencesRepository(application)
    private val updateMutex = Mutex()

    // System-level status (permission + exact-alarm access + battery optimization) is not a Flow:
    // refresh it on open and every time the screen resumes (e.g. after returning from a system
    // settings page). Opening a settings screen is never assumed to mean the user changed anything.
    private data class SystemStatus(
        val notifications: Boolean,
        val channels: Boolean,
        val exactAlarm: Boolean,
        val batteryUnrestricted: Boolean,
        val backgroundRestricted: Boolean,
    )
    private val systemStatus = MutableStateFlow(readSystemStatus())

    private fun readSystemStatus(): SystemStatus {
        val app = getApplication<Application>()
        return SystemStatus(
            notifications = runCatching { NotificationAccess.areNotificationsEnabled(app) }.getOrDefault(false),
            channels = runCatching {
                listOf(
                    ReminderNotifier.CHANNEL_SCHEDULED,
                    ReminderNotifier.CHANNEL_REPEATING,
                    PrayerNotifier.CHANNEL,
                    AdhkarReminderNotifier.CHANNEL,
                ).all { NotificationAccess.isChannelEnabled(app, it) }
            }.getOrDefault(false),
            exactAlarm = NotificationAccess.canScheduleExactAlarms(app),
            batteryUnrestricted = BackgroundRestrictions.isIgnoringBatteryOptimizations(app),
            backgroundRestricted = NotificationAccess.isBackgroundRestricted(app),
        )
    }

    fun refreshStatus() {
        runCatching { systemStatus.value = readSystemStatus() }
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
        )
    }.combine(systemStatus) { base, sys ->
        base.copy(
            systemNotificationsEnabled = sys.notifications,
            channelsEnabled = sys.channels,
            exactAlarmEnabled = sys.exactAlarm,
            batteryUnrestricted = sys.batteryUnrestricted,
            backgroundRestricted = sys.backgroundRestricted,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationsUiState())

    /** A platform or scheduling failure must not crash the destination or its switches. */
    private fun launchUpdate(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            updateMutex.withLock { runCatching { block() } }
        }
    }

    /** الإشعارات العامة — master switch over every scheduled notification. */
    fun setMaster(enabled: Boolean) = launchUpdate {
        appPrefs.setNotificationsEnabled(enabled)
        NotificationGate.masterEnabled = enabled
        notificationCoordinator.reconcile()
    }

    /** الجمل والتذكيرات — the 100-sentence general reminder engine. */
    fun setGeneral(enabled: Boolean) = launchUpdate {
        reminderRepository.updateSettings { it.copy(enabled = enabled) }
        if (enabled) reminderScheduler.scheduleNext() else reminderScheduler.cancel()
    }

    /** تذكيرات الصلاة — pre-prayer reminders (needs a saved city to actually fire). */
    fun setPrayer(enabled: Boolean) = launchUpdate {
        prayerPrefs.setRemindersEnabled(enabled)
        prayerScheduler.scheduleNext()
    }

    /** أذكار الصباح والمساء والنوم — all three periods together (granular control in the Adhkar screen). */
    fun setAdhkar(enabled: Boolean) = launchUpdate {
        adhkarPrefs.setAll(enabled)
        adhkarScheduler.scheduleNext()
    }

    /** تذكيرات النية والمنشورات وحسن الخلق — blend opted-in content into the general reminders. */
    fun setContent(enabled: Boolean) = launchUpdate {
        reminderPrefs.setIncludeContentInReminders(enabled)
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

    /** Open the user-controlled battery-optimization settings (never the request dialog). */
    fun openBatterySettings() {
        BackgroundRestrictions.openBatteryOptimizationSettings(getApplication<Application>())
    }

    /** Open this app's system settings page (where OEM battery/auto-start controls live). */
    fun openAppSettings() {
        BackgroundRestrictions.openAppDetailsSettings(getApplication<Application>())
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
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }

    // Re-check permission / exact-alarm status whenever the screen resumes, so returning from a
    // system settings page shows the real state immediately — never a stale "enabled".
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    WaScreen(title = "الإشعارات", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, top = WaTheme.spacing.sm, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item {
                StatusCard(
                    state = state,
                    viewModel = viewModel,
                    onRequestPermission = {
                        if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationAccess.hasRuntimePermission(context) &&
                            !state.notificationPermissionAsked
                        ) {
                            scope.launch {
                                runCatching { viewModel.markNotificationPermissionAsked() }
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            viewModel.openAppNotificationSettings()
                        }
                    },
                )
            }

            item {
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

            item {
                WaCard {
                    SectionHeader("أنواع التذكيرات")
                    Spacer(Modifier.height(WaTheme.spacing.sm))

                    SwitchRow(
                        title = "الجمل والتذكيرات",
                        subtitle = "جُمل التذكير بالنية والآخرة بحسب جدولك.",
                        checked = state.generalEnabled,
                        enabled = state.masterEnabled,
                        onCheckedChange = viewModel::setGeneral,
                    )
                    LinkRow("ضبط التوقيت والفواصل", onOpenReminderTiming)
                    ThinDivider()

                    SwitchRow(
                        title = "تذكيرات النية والمنشورات وحسن الخلق",
                        subtitle = "تُدمج المنشورات المختارة ضمن تذكيراتك العامة.",
                        checked = state.contentEnabled,
                        enabled = state.masterEnabled && state.generalEnabled,
                        onCheckedChange = viewModel::setContent,
                    )
                    LinkRow("اختيار المنشورات والنِّسبة", onOpenContentSettings)
                    ThinDivider()

                    SwitchRow(
                        title = "تذكيرات الصلاة",
                        subtitle = if (state.prayerConfigured) "تذكير قبل دخول وقت كل صلاة." else "اختر مدينتك في شاشة الصلاة ليعمل التذكير.",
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
                }
            }

            item { BackgroundReliabilityCard(state, viewModel) }

            item { HonestNoteCard() }
        }
    }
}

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
