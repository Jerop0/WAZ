package com.wadhakkir.feature.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLines
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.alerts.AlertExtra
import com.wadhakkir.feature.alerts.AlertState
import com.wadhakkir.feature.alerts.DailyAlertCard
import com.wadhakkir.feature.alerts.SoundActions
import com.wadhakkir.feature.alerts.SoundPicker
import com.wadhakkir.feature.alerts.rememberSoundPreview
import com.wadhakkir.feature.notice.ui.NoticeFormCards
import com.wadhakkir.feature.prayer.domain.AlertMode
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.prayer.ui.LocationChooser
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Four short steps: the city, how many alerts, their sound, and the one permission. [onlyAlerts] shows the two in the middle. */
@Composable
fun SetupScreen(viewModel: SetupViewModel, onlyAlerts: Boolean = false, onAddWidget: (() -> Unit)? = null, onDone: () -> Unit) {
    val saved by viewModel.state.collectAsStateWithLifecycle()
    val steps = remember(onlyAlerts) { SetupStep.of(onlyAlerts) }
    var index by rememberSaveable { mutableStateOf(0) }
    val step = steps[index.coerceIn(steps.indices)]
    val last = index >= steps.lastIndex
    fun next() { if (last) viewModel.finish(onDone) else index += 1 }
    BackHandler(enabled = index > 0) { index -= 1 }
    LifecycleResumeEffect(viewModel) { onPauseOrDispose { viewModel.armAlarms() } }

    val state = saved
    if (state == null) {
        WaLoading()
        return
    }
    // The navigation bar inset is already applied around every screen (AppRoot).
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = WaTheme.spacing.screenGutter)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                WaDates.formatNumber(index + 1L) + " من " + WaDates.formatNumber(steps.size.toLong()),
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.weight(1f),
            )
            QuietAction("تخطي", Modifier.testTag("setup_skip"), ::next)
        }
        // A new step starts at its top.
        val scroll = remember(step) { ScrollState(0) }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).testTag("step_${step.name}")) {
            if (step == SetupStep.CITY) WaBrandLockup(Modifier.fillMaxWidth().padding(bottom = 14.dp), logoSize = 88.dp)
            Text(step.titleAr, style = MaterialTheme.typography.headlineLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
            when (step) {
                SetupStep.CITY -> CityStep(state, viewModel)
                SetupStep.ALERTS -> AlertsStep(state, viewModel, onlyAlerts)
                SetupStep.SOUND -> SoundStep(state, viewModel)
                SetupStep.DONE -> DoneStep(state, onAddWidget)
            }
            Spacer(Modifier.height(16.dp))
        }
        if (step == SetupStep.DONE) {
            PermissionButtons(viewModel::permissionAsked, ::next)
        } else {
            WaPrimaryButton(if (last) "تم" else "التالي", onClick = ::next, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("setup_next"))
            if (index > 0) QuietAction("السابق", Modifier.fillMaxWidth().testTag("setup_previous")) { index -= 1 } else Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuietAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
    }
}

@Composable
private fun Lead(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun CityStep(state: AlertState, viewModel: SetupViewModel) {
    Lead("منها نحسب مواقيت الصلاة تلقائيًا، ولا يغادر موقعك هاتفك.")
    LocationChooser(
        state.place, viewModel.cities, onPick = { viewModel.pickCity(it, false) }, onDevice = { viewModel.pickCity(it, true) },
        modifier = Modifier.padding(top = 20.dp),
    )
    val time = remember(state.place) { CityTime.of(state.place, LocalDate.now(), LocalTime.now(), ZoneId.systemDefault()) } ?: return
    val accent = WaTheme.colors.accent
    Text(
        buildAnnotatedString {
            append("صلاة ${time.prayer.labelAr} اليوم في ${time.city}: ")
            withStyle(SpanStyle(color = accent)) { append(TaskSchedule.formatClock(time.minute, state.app.use24hTime)) }
        },
        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 16.dp).testTag("city_time"),
    )
}

@Composable
private fun AlertsStep(state: AlertState, viewModel: SetupViewModel, updating: Boolean) {
    Lead(state.mode.aboutAr)
    WaSegments(AlertMode.entries.map { it.labelAr }, state.mode.ordinal, Modifier.padding(top = 12.dp).testTag("alert_mode")) { viewModel.setMode(AlertMode.entries[it]) }
    if (state.mode == AlertMode.CUSTOM) {
        PrayerName.entries.forEach { prayer ->
            WaCard(Modifier.padding(top = 12.dp), label = prayer.labelAr, padding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 2.dp)) {
                WaLines {
                    WaSwitchRow("عند دخول الوقت", state.adhan.isOn(prayer), Modifier.testTag("at_${prayer.name}")) { viewModel.setAt(prayer, it) }
                    WaSwitchRow("قبل الصلاة", prayer in state.place.before, Modifier.testTag("before_${prayer.name}")) { viewModel.setBefore(prayer, it) }
                }
            }
        }
    }
    Text("وكيف تحب شكله؟", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    NoticeFormCards(state.app.noticeForm, viewModel::setForm)
    SectionHeader("إضافات تختارها أنت", Modifier.padding(top = 12.dp, bottom = 8.dp))
    // Whoever updates may have used the fasting reminders before: they are offered here too.
    WaRows {
        listOf(AlertExtra.AFTER, AlertExtra.FASTING).filter { it != AlertExtra.FASTING || updating }.forEach { extra ->
            WaSwitchRow(extra.labelAr, state.isOn(extra), Modifier.testTag("extra_${extra.name}")) { viewModel.setExtra(extra, it) }
        }
    }
    listOf(AlertExtra.MORNING, AlertExtra.EVENING).forEach { extra ->
        DailyAlertCard(extra, state, { viewModel.setExtra(extra, it) }, { viewModel.setBySun(extra, it) }, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun SoundStep(state: AlertState, viewModel: SetupViewModel) {
    val preview = rememberSoundPreview()
    Lead("اضغط على أي صوت لتسمعه. يمكنك تغييره في أي وقت.")
    WaRows(Modifier.padding(top = 16.dp)) { SoundPicker(
        state.adhan.at, SoundMoment.AT, state.adhan, viewModel.catalog, preview,
        SoundActions(viewModel::setSound, viewModel::setVolume, viewModel::setRise), offerTakbir = true,
    ) }
}

/** What was chosen, in four lines. */
private fun summary(state: AlertState): List<Pair<String, String>> = listOf(
    "مدينتك" to (state.place.cityAr ?: "لم تحدّد"),
    "التنبيهات" to when (state.mode) {
        AlertMode.CALM -> "وقت الصلاة فقط"
        AlertMode.USUAL -> "قبل الصلاة ووقتها"
        AlertMode.CUSTOM -> "كما اخترت"
    },
    "الشكل" to state.app.noticeForm.labelAr,
    "الصوت" to state.adhan.at.labelAr,
)

@Composable
private fun DoneStep(state: AlertState, onAddWidget: (() -> Unit)?) {
    WaRows(Modifier.padding(top = 14.dp)) {
        summary(state).forEachIndexed { i, (name, value) ->
            val done = i > 0 || state.place.isConfigured
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(if (done) WaIcons.Check else WaIcons.Close, contentDescription = null, tint = if (done) WaTheme.colors.accent else WaTheme.colors.error, modifier = Modifier.size(24.dp))
                Text(name, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                Text(value, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
    onAddWidget?.let { add ->
        WaCard(Modifier.padding(top = 12.dp)) {
            Text("الصلاة القادمة على شاشة هاتفك", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            WaSecondaryButton("أضفها الآن", add, Modifier.padding(top = 8.dp).testTag("setup_widget"))
        }
    }
    Column(Modifier.fillMaxWidth()) {
        val context = LocalContext.current
        if (!NotificationAccess.areNotificationsEnabled(context)) {
            Text("بقي إذن واحد", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 26.dp))
            Lead("بدون السماح بالإشعارات لا يصلك تذكير الصلاة. لن نرسل إلا ما اخترته الآن.")
        }
    }
}

/** The permission is asked for here and only here in the setup. Whatever the answer, the app opens. */
@Composable
private fun PermissionButtons(onAsked: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onNext() }
    val allowed = NotificationAccess.areNotificationsEnabled(context)
    if (allowed) {
        WaPrimaryButton("ادخل إلى التطبيق", onClick = onNext, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).testTag("setup_next"))
        return
    }
    WaPrimaryButton(
        "السماح بالإشعارات",
        onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationAccess.hasRuntimePermission(context)) {
                onAsked()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                NotificationAccess.openAppNotificationSettings(context)
                onNext()
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("setup_allow"),
    )
    QuietAction("ليس الآن", Modifier.fillMaxWidth().testTag("setup_next"), onNext)
}
