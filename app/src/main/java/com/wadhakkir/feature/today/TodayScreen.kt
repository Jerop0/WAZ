package com.wadhakkir.feature.today

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.OverlayAccess
import com.wadhakkir.feature.reminder.ui.PermissionRow
import com.wadhakkir.feature.reminder.ui.PermissionRowState
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.hadith.data.HadithEntity
import kotlinx.coroutines.launch

/** غايتنا كلنا — the shared ultimate purpose of every Muslim. Static; never an editor, a
 *  personal goal, or a rotation. */
private const val SHARED_PURPOSE = "غايتنا كلنا الاستعداد للآخرة والسعي لدخول الجنة."

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    worshipViewModel: TodayWorshipViewModel,
    fastingViewModel: com.wadhakkir.feature.fasting.ui.FastingCardViewModel? = null,
    onOpenSettings: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenHijriCalendar: () -> Unit,
    onOpenQuranAt: (surah: Int, ayah: Int) -> Unit,
    onOpenHadith: () -> Unit,
    prayerLocation: kotlinx.coroutines.flow.Flow<com.wadhakkir.feature.prayer.data.PrayerLocation> = kotlinx.coroutines.flow.emptyFlow(),
    onOpenPrayer: () -> Unit = onOpenSettings,
    onOpenAlerts: () -> Unit = onOpenSettings,
    onOpenItem: (Long) -> Unit = {},
    onReadQuran: () -> Unit = {},
    onOpenQuranPlan: () -> Unit = {},
    onOpenAdhkar: (String) -> Unit = {},
    onOpenMyWird: () -> Unit = {},
    onOpenFasting: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val worship by worshipViewModel.state.collectAsStateWithLifecycle()
    val fastingCard = fastingViewModel?.card?.collectAsStateWithLifecycle()?.value
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val city by prayerLocation.collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(com.wadhakkir.core.notifications.SetupStatusReader.read(context, emptyList())) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) status = com.wadhakkir.core.notifications.SetupStatusReader.read(context, emptyList())
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "اليوم",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = onOpenMore) { Icon(Icons.Outlined.GridView, contentDescription = "المزيد") }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") }
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("today_list"),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "date") { DateHeader(state.nowMs, state.hijriAdjustment, onOpenHijriCalendar) }
            if (!worship.loading) {
                item(key = "prayer") { PrayerTodayCard(worship, viewModel::togglePrayer, onOpenPrayer) }
            }
            if (city?.isConfigured == true && city?.remindersEnabled == false) {
                item(key = "prayer_setup") {
                    TextButton(onClick = onOpenPrayer) { Text("ضبط تذكير الصلاة") }
                }
            }
            // A quiet, non-blocking reminder on later launches, only while the essential permission is missing.
            // It opens the settings screen; the system dialog is never re-launched on its own.
            if (!state.showNotificationWelcome && !status.notificationsAllowed) {
                item(key = "alert_setup") {
                    TextButton(onClick = onOpenAlerts) { Text("التذكيرات متوقفة. تفعيل الإشعارات") }
                }
            }
            if (state.showNotificationWelcome) {
                item(key = "notif_welcome") {
                    NotificationWelcomeCard(viewModel, state.notificationPermissionAsked)
                }
            }
            worship.intention?.let { prompt ->
                item(key = "intention") { IntentionTodayCard(prompt, onOpenItem) }
            }
            if (fastingCard != null && fastingViewModel != null) {
                item(key = "fasting") {
                    com.wadhakkir.feature.fasting.ui.FastingTodayCard(
                        card = fastingCard,
                        onIntend = { fastingViewModel.answer(it, true) },
                        onNotNow = { fastingCard.askFor?.let { d -> fastingViewModel.answer(d, false) } ?: fastingViewModel.notToday() },
                        onRemindMe = fastingViewModel::remindMe,
                        onOpenGuide = onOpenFasting,
                    )
                }
            }
            if (!worship.loading) {
                item(key = "wird") { WirdTodayCard(worship, onReadQuran, onOpenQuranPlan, onOpenAdhkar, onOpenMyWird) }
            }
            state.ayah?.let { item(key = "ayah") { AyahCard(it, state.ayahSaved, viewModel::toggleSaveAyah, onOpenQuranAt) } }
            item(key = "hadith") { HadithCard(state.hadith, onOpenHadith) }
            item(key = "purpose") { SharedPurposeCard() }
            item(key = "reminder") { ReminderCard(state.reminderText) }
            item(key = "accountability") {
                AccountabilityCard(
                    accountability = state.accountability,
                    onToggleItem = viewModel::toggleAccountability,
                )
            }
        }
    }
}

/**
 * First-launch setup for the three SEPARATE capabilities reminders rely on:
 *  A. notification permission (essential) - requested only when the user taps the button under this
 *     explanation, verified afterwards, never requested automatically;
 *  B. floating reminder card (optional special access, granted only in system settings);
 *  C. background operation / battery (optional reliability, user-controlled system setting).
 * Every row shows the real state, re-read on resume. Declining optional rows never blocks the app.
 */
@Composable
private fun NotificationWelcomeCard(
    viewModel: TodayViewModel,
    permissionAlreadyAsked: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var promptLaunched by rememberSaveable { mutableStateOf(false) }
    var pursuingSettings by rememberSaveable { mutableStateOf(false) }
    var pursuingOverlay by rememberSaveable { mutableStateOf(false) }
    var optionalOpen by rememberSaveable { mutableStateOf(false) }
    var notificationsOn by remember { mutableStateOf(NotificationAccess.areNotificationsEnabled(context)) }
    var overlayGranted by remember { mutableStateOf(OverlayAccess.canDrawOverlays(context)) }
    var batteryUnrestricted by remember {
        mutableStateOf(BackgroundRestrictions.isIgnoringBatteryOptimizations(context))
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Verify the real state instead of trusting the callback boolean (the app-level switch also counts).
        notificationsOn = NotificationAccess.areNotificationsEnabled(context)
        if (notificationsOn) viewModel.enableRemindersFromWelcome()
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                notificationsOn = NotificationAccess.areNotificationsEnabled(context)
                overlayGranted = OverlayAccess.canDrawOverlays(context)
                batteryUnrestricted = BackgroundRestrictions.isIgnoringBatteryOptimizations(context)
                if (pursuingSettings && notificationsOn) {
                    pursuingSettings = false
                    viewModel.enableRemindersFromWelcome()
                }
                if (pursuingOverlay) {
                    pursuingOverlay = false
                    // Respect the decision: only switch to floating cards if the user really granted it.
                    if (overlayGranted) viewModel.useFloatingReminders()
                }
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    WaCard {
        Text("لا يفوتك التذكير", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "وَذَكِّر مصمَّم ليذكّرك على مدار يومك — لتذكر الله، وتجدّد نيتك، وتتذكّر غايتك، وتستعدّ للآخرة. " +
                "ويُفترض أن تستمر هذه التذكيرات حتى بعد أن تغادر التطبيق.",
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.md))

        PermissionRow(
            title = "إذن الإشعارات",
            essential = true,
            state = if (notificationsOn) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
            stateText = if (notificationsOn) "مفعّل" else "غير مفعّل",
            description = if (notificationsOn) {
                "ستصلك التذكيرات في أوقاتها."
            } else {
                "دون هذا الإذن لا تصلك التذكيرات بشكل طبيعي، لكن يمكنك قراءة المحتوى بحرية."
            },
            actionLabel = when {
                notificationsOn -> null
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !permissionAlreadyAsked && !promptLaunched -> "السماح بالإشعارات"
                else -> "فتح إعدادات الإشعارات"
            },
            prominent = true,
            onAction = {
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationAccess.hasRuntimePermission(context) &&
                    !permissionAlreadyAsked && !promptLaunched
                ) {
                    promptLaunched = true
                    scope.launch {
                        viewModel.markNotificationPermissionAsked()
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    pursuingSettings = true
                    NotificationAccess.openAppNotificationSettings(context)
                }
            },
        )

        // Once notifications are on, the two optional capabilities stay one tap away instead of
        // filling the first screen; until then the whole setup is shown.
        val showOptional = optionalOpen || !notificationsOn
        if (notificationsOn) {
            TextButton(onClick = { optionalOpen = !optionalOpen }, modifier = Modifier.fillMaxWidth()) {
                Text(if (optionalOpen) "إخفاء الخيارات الإضافية" else "خيارات إضافية: التذكيرات العائمة والعمل في الخلفية")
            }
        }
        if (showOptional) {
            ThinSetupDivider()
            PermissionRow(
                title = "التذكيرات العائمة",
                essential = false,
                state = if (overlayGranted) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
                stateText = if (overlayGranted) "مسموح" else "غير مفعّل",
                description = "بطاقة صغيرة هادئة تنزلق من يمين الشاشة فوق التطبيقات الأخرى بدل إشعار الأعلى المزعج. " +
                    "هذا إذن خاص يُمنح من إعدادات النظام، وهو اختياري، ويمكنك إيقافه متى شئت.",
                actionLabel = if (overlayGranted) null else "تفعيل التذكيرات العائمة",
                onAction = {
                    pursuingOverlay = true
                    viewModel.markOverlayOffered()
                    OverlayAccess.openOverlaySettings(context)
                },
            )

            ThinSetupDivider()
            PermissionRow(
                title = "العمل في الخلفية",
                essential = false,
                state = if (batteryUnrestricted) PermissionRowState.GRANTED else PermissionRowState.NOT_GRANTED,
                stateText = if (batteryUnrestricted) "غير مقيّد" else "مقيّد بتوفير البطارية",
                description = "السماح بالعمل في الخلفية يساعد التذكيرات على الوصول وأنت خارج التطبيق. " +
                    "هو إعداد تتحكم فيه أنت، وفتحه لا يعني تفعيله تلقائيًا، ولا يضمن Android التوقيت الدقيق على كل الأجهزة.",
                actionLabel = if (batteryUnrestricted) null else "السماح بالتذكيرات في الخلفية",
                onAction = { BackgroundRestrictions.openBatteryOptimizationSettings(context) },
            )
        }

        Spacer(Modifier.height(WaTheme.spacing.sm))
        TextButton(onClick = { viewModel.dismissNotificationWelcome() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (notificationsOn) "تم" else "لاحقًا")
        }
    }
}

@Composable
private fun ThinSetupDivider() {
    androidx.compose.material3.HorizontalDivider(
        color = WaTheme.colors.border,
        modifier = Modifier.padding(vertical = WaTheme.spacing.sm),
    )
}

@Composable
private fun DateHeader(nowMs: Long, adjustment: Int, onOpenHijriCalendar: () -> Unit) {
    val hijri = remember(nowMs, adjustment) { HijriDates.from(WaDates.localDate(nowMs), adjustment) }
    Column {
        Text("السلام عليكم", style = MaterialTheme.typography.headlineMedium, color = WaTheme.colors.textPrimary)
        Text(WaDates.formatFullDate(nowMs), style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(onClick = onOpenHijriCalendar).padding(vertical = 2.dp),
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(WaTheme.spacing.xs))
            Text(hijri.formattedAr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun AyahCard(ayah: Ayah, saved: Boolean, onToggleSave: () -> Unit, onOpenQuranAt: (Int, Int) -> Unit) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("آية اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent, modifier = Modifier.weight(1f))
            IconButton(onClick = onToggleSave) {
                Icon(
                    if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (saved) "محفوظة" else "حفظ الآية",
                    tint = if (saved) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(ayah.textAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.xs))
        Text(ayah.referenceAr, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text("المصدر: ${ayah.source}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        TextButton(onClick = { onOpenQuranAt(ayah.surahNumber, ayah.ayahStart) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(" اقرأ في السياق")
        }
    }
}

@Composable
private fun HadithCard(hadith: HadithEntity?, onOpenHadith: () -> Unit) {
    WaCard {
        Text("حديث اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        if (hadith == null) {
            Text("سيتوفر حديث اليوم بعد إضافة مجموعة الأحاديث.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        } else {
            Text(hadith.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Spacer(Modifier.height(WaTheme.spacing.xs))
            val meta = listOfNotNull(hadith.collectionAr, hadith.numberAr, hadith.gradeAr).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            TextButton(onClick = onOpenHadith) { Text("اقرأ الحديث كاملًا") }
        }
    }
}

@Composable
private fun SharedPurposeCard() {
    WaCard {
        Text("غايتنا كلنا", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(SHARED_PURPOSE, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReminderCard(text: String) {
    WaCard {
        Text("تذكير اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(text, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Text("تذكير تحريري — ليس قرآنًا ولا حديثًا.", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
    }
}

@Composable
private fun AccountabilityCard(
    accountability: com.wadhakkir.feature.accountability.data.AccountabilityEntity?,
    onToggleItem: (AccountabilityItem) -> Unit,
) {
    WaCard {
        SectionHeader("حاسب نفسك")
        Text("الأذكار والقرآن. تسجيل الصلوات في بطاقة الصلاة أعلى الصفحة.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        AccountabilityItem.entries.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            CheckRow(item.labelAr, accountability?.isDone(item) == true) { onToggleItem(item) }
        }
    }
}

@Composable
private fun CheckRow(label: String, done: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = WaTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (done) "تم" else "لم يتم",
            tint = if (done) WaTheme.colors.accent else WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.size(WaTheme.spacing.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (done) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary)
    }
}
