package com.wadhakkir.feature.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.media.VideoPlayer
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.ui.LocationChooser
import com.wadhakkir.feature.prayer.ui.MethodChooser
import com.wadhakkir.feature.prayer.ui.PrayerRemindersCard
import com.wadhakkir.feature.prayer.ui.SettingChoice
import com.wadhakkir.feature.prayer.ui.SettingSwitch
import com.wadhakkir.feature.prayer.ui.SunriseNightAlertsCard

/** The how-to video shown first (assets, 9:16, captions inside the picture). */
const val HOWTO_VIDEO = "videos/howto/howto.mp4"

/** First-launch setup: a how-to video, then one topic per page with السابق / تخطي / التالي. */
@Composable
fun SetupScreen(viewModel: SetupViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var stepName by rememberSaveable { mutableStateOf(SetupStep.WELCOME.name) }
    val step = SetupStep.valueOf(stepName)
    fun go(to: SetupStep) { stepName = to.name }

    BackHandler(enabled = step != SetupStep.WELCOME) { go(step.previous) }
    LifecycleResumeEffect(viewModel) { onPauseOrDispose { viewModel.armAlarms() } }

    // The navigation bar inset is already applied around every screen (AppRoot).
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (step != SetupStep.WELCOME) {
            LinearProgressIndicator(
                progress = { step.ordinal.toFloat() / SetupStep.entries.lastIndex },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // A new page starts at its top.
        val scroll = remember(step) { androidx.compose.foundation.ScrollState(0) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            Text(
                step.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            when (step) {
                SetupStep.WELCOME -> WelcomePage()
                SetupStep.LOCATION -> LocationChooser(
                    state.location, viewModel.cities,
                    onPick = { viewModel.pickCity(it, false) }, onDevice = { viewModel.pickCity(it, true) },
                )
                SetupStep.METHOD -> MethodChooser(state.location, viewModel::setMethod, viewModel::setAsrHanafi)
                SetupStep.PRAYERS -> PrayersPage(state, viewModel)
                SetupStep.PERMISSIONS -> PermissionsPage(viewModel::permissionAsked)
                SetupStep.SOUND -> SoundPage(state, viewModel)
                SetupStep.REMINDERS -> RemindersPage(state, viewModel)
                SetupStep.LOOK -> LookPage(state, viewModel)
                SetupStep.DONE -> DonePage(state)
            }
        }
        BottomBar(
            step = step,
            onPrevious = { go(step.previous) },
            onSkip = { if (step == SetupStep.WELCOME) viewModel.skipAll(onDone) else go(step.next) },
            onNext = { if (step == SetupStep.DONE) viewModel.finish(onDone) else go(step.next) },
        )
    }
}

@Composable
private fun BottomBar(step: SetupStep, onPrevious: () -> Unit, onSkip: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm)) {
        WaPrimaryButton(
            text = when (step) {
                SetupStep.WELCOME -> "ابدأ الإعداد"
                SetupStep.DONE -> "ادخل إلى التطبيق"
                else -> "التالي"
            },
            onClick = onNext, modifier = Modifier.fillMaxWidth().testTag("setup_next"),
        )
        if (step != SetupStep.DONE) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (step == SetupStep.WELCOME) {
                    // The whole setup can be done later from Settings.
                    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().testTag("intro_enter")) { Text("تخطَّ الإعداد الآن") }
                } else {
                    TextButton(onClick = onPrevious) { Text("السابق") }
                    TextButton(onClick = onSkip, modifier = Modifier.testTag("setup_skip")) { Text("تخطي") }
                }
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    val context = LocalContext.current
    val hasVideo = remember { runCatching { context.assets.open(HOWTO_VIDEO).close() }.isSuccess }
    Text(
        "تذكير بالنية وأسماء الله الحسنى والأذكار قبل كل صلاة وبعدها، لا مواقيت فقط.",
        style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textSecondary,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
    )
    if (hasVideo) {
        VideoPlayer(assetPath = HOWTO_VIDEO, aspectRatio = 4f / 5f, autoPlay = true)
    }
}

/** One Android setting the alerts depend on: what it gives, its real state, and the way to change it. */
@Composable
private fun AccessRow(title: String, why: String, granted: Boolean, action: String, onAction: () -> Unit) {
    WaCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Text(why, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        if (granted) {
            Text("مفعّل", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.success)
        } else {
            WaPrimaryButton(text = action, onClick = onAction, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * The three things that decide whether an Adhan arrives on time: notifications, exact alarms and battery
 * limits. Each is re-read when the user comes back from the system page; opening a page is never a grant.
 * Nothing here blocks the setup.
 */
@Composable
private fun PermissionsPage(onAsked: () -> Unit) {
    val context = LocalContext.current
    fun read() = Triple(
        NotificationAccess.areNotificationsEnabled(context),
        NotificationAccess.canScheduleExactAlarms(context),
        BackgroundRestrictions.isIgnoringBatteryOptimizations(context),
    )
    var access by remember { mutableStateOf(read()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) access = read() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        access = read()
    }
    AccessRow("الإشعارات", "ضرورية: بدونها لا يصلك أذان ولا تذكير.", access.first, "السماح بالإشعارات") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !refused) {
            onAsked()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            NotificationAccess.openAppNotificationSettings(context)
        }
    }
    AccessRow("المنبّهات الدقيقة", "ليصلك الأذان في دقيقته، ولتشغيل الأذان الكامل.", access.second, "السماح بالمنبّهات الدقيقة") {
        NotificationAccess.openExactAlarmSettings(context)
    }
    AccessRow("البطارية", "بعض الهواتف توقف التنبيهات لتوفير الطاقة. اختر «غير مقيّد» لتطبيق وَذَكِّر.", access.third, "فتح إعدادات البطارية") {
        BackgroundRestrictions.openBatteryOptimizationSettings(context)
    }
    BackgroundRestrictions.oemGuidance()?.let { oem ->
        WaCard {
            SectionHeader(oem.label)
            oem.steps.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary) }
            TextButton(onClick = { BackgroundRestrictions.openAppDetailsSettings(context) }) { Text("فتح إعدادات التطبيق") }
        }
    }
}

@Composable
private fun NeedsLocation() {
    WaCard {
        Text("ارجع خطوة وحدّد موقعك أولًا؛ فمواقيت الصلاة والشروق والقيام تُحسب منه.",
            style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
    }
}

@Composable
private fun PrayersPage(state: SetupState, viewModel: SetupViewModel) {
    if (!state.location.isConfigured) {
        NeedsLocation()
        return
    }
    LaunchedEffect(Unit) { viewModel.offerDefaults() }
    var pickNight by remember { mutableStateOf(false) }
    WaCard {
        SectionHeader("الأذان عند دخول الوقت")
        PrayerName.entries.forEach { p -> SettingSwitch(p.labelAr, state.adhan.isOn(p)) { viewModel.setAdhan(p, it) } }
    }
    SunriseNightAlertsCard(state.worship, onPickTime = { pickNight = true }, onChange = viewModel::updateWorship)
    if (pickNight) {
        WaTimePickerDialog(
            title = "وقت قيام الليل", initialMinute = state.worship.nightMinute, use24h = state.app.use24hTime,
            onConfirm = { m -> viewModel.updateWorship { it.copy(nightMinute = m) }; pickNight = false },
            onDismiss = { pickNight = false },
        )
    }
}

@Composable
private fun SoundPage(state: SetupState, viewModel: SetupViewModel) {
    WaCard {
        AdhanSound.entries.filter { it != AdhanSound.FULL || viewModel.hasRecording }.forEach { sound ->
            SettingChoice(sound.labelAr, state.adhan.sound == sound) { viewModel.setSound(sound) }
        }
        Text("الشروق والقيام يصلان بنغمة الإشعار دائمًا. يمكنك سماع الأصوات من إعدادات الأذان.",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
    }
}

@Composable
private fun RemindersPage(state: SetupState, viewModel: SetupViewModel) {
    if (state.location.isConfigured) {
        PrayerRemindersCard(state.location, viewModel::setPrayerReminders, viewModel::setAdvance, viewModel::setAfter)
    }
    WaCard {
        SectionHeader("الأذكار")
        if (state.location.isConfigured) {
            SettingSwitch("أذكار الصباح", state.adhkar.morningEnabled, subtitle = "بعد الفجر") { viewModel.setMorning(it) }
            SettingSwitch("أذكار المساء", state.adhkar.eveningEnabled, subtitle = "بعد العصر") { viewModel.setEvening(it) }
        }
        SettingSwitch("أذكار النوم", state.adhkar.sleepEnabled, subtitle = "١٠ مساءً، ويمكن تغييره من الأذكار") { viewModel.setSleep(it) }
    }
    WaCard {
        SectionHeader("النوايا والمنشورات")
        SettingSwitch(
            "نية الصباح ومنشور المساء", state.generalOn,
            subtitle = "اسم من أسماء الله أو نية أو فائدة من فوائد الذكر، ولا يتكرر المنشور في الأسبوع نفسه",
        ) { viewModel.setGeneral(it) }
        SettingSwitch("صلاة الضحى", state.worship.duha) { on -> viewModel.updateWorship { it.copy(duha = on) } }
        SettingSwitch("صلاة الوتر", state.worship.witr) { on -> viewModel.updateWorship { it.copy(witr = on) } }
        SettingSwitch("نية العمل", state.worship.work) { on -> viewModel.updateWorship { it.copy(work = on) } }
    }
}

@Composable
private fun LookPage(state: SetupState, viewModel: SetupViewModel) {
    WaCard {
        SectionHeader("المظهر")
        SettingChoice("حسب إعداد الجهاز", state.app.themeMode == ThemeMode.SYSTEM) { viewModel.setTheme(ThemeMode.SYSTEM) }
        SettingChoice("فاتح", state.app.themeMode == ThemeMode.LIGHT) { viewModel.setTheme(ThemeMode.LIGHT) }
        SettingChoice("داكن", state.app.themeMode == ThemeMode.DARK) { viewModel.setTheme(ThemeMode.DARK) }
    }
    WaCard {
        SectionHeader("تنسيق الوقت")
        SettingChoice("١٢ ساعة", !state.app.use24hTime) { viewModel.setUse24h(false) }
        SettingChoice("٢٤ ساعة", state.app.use24hTime) { viewModel.setUse24h(true) }
    }
}

@Composable
private fun DonePage(state: SetupState) {
    val on = buildList {
        val prayers = PrayerName.entries.filter { state.adhan.isOn(it) }
        if (state.location.isConfigured) add("الموقع: ${state.location.cityAr}")
        if (prayers.isNotEmpty()) add("الأذان: " + prayers.joinToString("، ") { it.labelAr })
        if (state.worship.sunrise) add("الشروق")
        if (state.worship.night) add("قيام الليل: ${state.worship.nightAt.labelAr}")
        if (state.location.remindersEnabled) add("النية والاسم والآية قبل الصلاة، والأذكار وفوائدها بعدها")
        if (state.adhkar.anyEnabled) add("الأذكار")
        if (state.generalOn) add("نية الصباح ومنشور المساء")
    }
    WaCard {
        if (on.isEmpty()) {
            Text("لم تفعّل أي تذكير. يمكنك تفعيل ما تريد من الإعدادات في أي وقت.", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
        } else {
            SectionHeader("فعّلت")
            on.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }
        }
    }
    Text("تجد هذا الإعداد كاملًا في: الإعدادات ← إعادة الإعداد.", style = MaterialTheme.typography.bodyMedium,
        color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}
