package com.wadhakkir.feature.today

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.prayer.domain.PrayerName

/** غايتنا كلنا — the shared ultimate purpose of every Muslim. Static; never an editor, a
 *  personal goal, or a rotation. */
private const val SHARED_PURPOSE = "غايتنا كلنا الاستعداد للآخرة والسعي لدخول الجنة."

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenSettings: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenHijriCalendar: () -> Unit,
    onOpenQuranAt: (surah: Int, ayah: Int) -> Unit,
    onOpenHadith: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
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
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "date") { DateHeader(state.nowMs, state.hijriAdjustment, onOpenHijriCalendar) }
            if (state.showNotificationWelcome) {
                item(key = "notif_welcome") { NotificationWelcomeCard(viewModel) }
            }
            state.ayah?.let { item(key = "ayah") { AyahCard(it, state.ayahSaved, viewModel::toggleSaveAyah, onOpenQuranAt) } }
            item(key = "hadith") { HadithCard(state.hadith, onOpenHadith) }
            item(key = "purpose") { SharedPurposeCard() }
            item(key = "reminder") { ReminderCard(state.reminderText) }
            item(key = "accountability") {
                AccountabilityCard(
                    prayerDone = state.prayerDone,
                    accountability = state.accountability,
                    onTogglePrayer = viewModel::togglePrayer,
                    onToggleItem = viewModel::toggleAccountability,
                )
            }
        }
    }
}

/**
 * First-launch welcome inviting the user to enable notifications. Shown once (until enabled or
 * dismissed). It requests POST_NOTIFICATIONS on Android 13+, guides to system settings if the
 * permission is denied, re-checks on return, and never re-prompts the system dialog or nags.
 */
@Composable
private fun NotificationWelcomeCard(viewModel: TodayViewModel) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    // True once the user has actively asked to enable (so a later grant means "turn reminders on",
    // rather than an upgrading user who merely already had the permission).
    var pursuing by rememberSaveable { mutableStateOf(false) }
    // Battery optimization is a separate, user-controlled background setting. Re-read on resume so a
    // return from the system battery page reflects the real state (never assumed granted).
    var batteryUnrestricted by remember { mutableStateOf(BackgroundRestrictions.isIgnoringBatteryOptimizations(context)) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.enableRemindersFromWelcome() else denied = true
    }

    // Permission already present when the card first appears → an upgrading user (or Android < 13).
    // The ask is moot, so dismiss quietly WITHOUT changing their existing reminder choices.
    LaunchedEffect(Unit) { if (!pursuing && notificationsGranted(context)) viewModel.dismissNotificationWelcome() }

    // Returning from the system settings page the user opened to grant: now enable and continue.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                batteryUnrestricted = BackgroundRestrictions.isIgnoringBatteryOptimizations(context)
                if (pursuing && notificationsGranted(context)) viewModel.enableRemindersFromWelcome()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    WaCard {
        Text("لا يفوتك التذكير", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            if (denied) {
                "لا تصلك التذكيرات دون إذن الإشعارات. يمكنك تفعيله من إعدادات النظام."
            } else {
                "وَذَكِّر يساعدك على تجديد نيتك، وتذكر الله، والاستعداد للآخرة. " +
                    "فعّل الإشعارات حتى تصلك التذكيرات في أوقاتها."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.md))
        WaPrimaryButton(
            text = if (denied) "فتح إعدادات الإشعارات" else "تفعيل الإشعارات",
            onClick = {
                when {
                    denied -> { pursuing = true; openAppNotificationSettings(context) }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    notificationsGranted(context) -> viewModel.enableRemindersFromWelcome()
                    else -> { pursuing = true; openAppNotificationSettings(context) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (!batteryUnrestricted) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                "ولوصول أثبت للتذكيرات وأنت خارج التطبيق، اسمح لوَذَكِّر باستخدام البطارية دون قيود من إعدادات النظام.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.textSecondary,
            )
            TextButton(
                onClick = { BackgroundRestrictions.openBatteryOptimizationSettings(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("تحسين موثوقية التذكيرات (البطارية)")
            }
        }
        TextButton(onClick = { viewModel.dismissNotificationWelcome() }, modifier = Modifier.fillMaxWidth()) {
            Text("لاحقًا")
        }
    }
}

private fun notificationsGranted(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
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
    prayerDone: Set<PrayerName>,
    accountability: com.wadhakkir.feature.accountability.data.AccountabilityEntity?,
    onTogglePrayer: (PrayerName) -> Unit,
    onToggleItem: (AccountabilityItem) -> Unit,
) {
    WaCard {
        SectionHeader("حاسب نفسك")
        Text("هل صليت الصلاة في وقتها؟", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        PrayerName.entries.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            CheckRow(p.labelAr, p in prayerDone) { onTogglePrayer(p) }
        }
        Spacer(Modifier.height(WaTheme.spacing.md))
        SectionHeader("الأذكار والقرآن")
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
