package com.wadhakkir.feature.alerts

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.CardPadding
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLines
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.ChipShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.SetupStatus
import com.wadhakkir.core.notifications.SetupStatusReader
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.sync.ContentSyncPrefs
import com.wadhakkir.feature.content.sync.MediaDownloadScheduler
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.notice.ui.NoticeFormCards
import com.wadhakkir.feature.prayer.data.AdhanNotifier
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerNotice
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AlertMode
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.WorshipTimes
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the phone itself allows; read again whenever the page comes back. */
data class PhoneAccess(val status: SetupStatus, val atOff: Boolean, val beforeOff: Boolean) {
    companion object {
        fun read(context: Context) = PhoneAccess(
            SetupStatusReader.read(context, emptyList()),
            AlertChannels.isBlocked(context, SoundMoment.AT), AlertChannels.isBlocked(context, SoundMoment.BEFORE),
        )
    }
}

/** The settings of downloaded videos, shown only while the dashboard has published one. */
data class VideoSettings(val automatic: Boolean, val wifiOnly: Boolean)

class AlertSettingsViewModel(
    application: Application,
    private val prefs: AppPrefs,
    private val choices: AlertChoices,
    val catalog: AdhanCatalog,
    private val places: PrayerLocationPrefs,
    private val prayers: PrayerRepository,
    private val coordinator: NotificationCoordinator,
    private val sync: ContentSyncPrefs,
    content: ContentLibraryRepository,
) : AndroidViewModel(application) {
    private val updates = Mutex()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    private val failure = CoroutineExceptionHandler { _, error ->
        Log.e(TAG, "saving an alert setting failed", error)
        _message.value = "تعذّر حفظ الإعداد. حاول مرة أخرى."
    }

    /** Null until the saved choices have been read, so the page never shows a choice that is not the user's. */
    val state: StateFlow<AlertState?> = choices.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _access = MutableStateFlow(PhoneAccess.read(application))
    val access: StateFlow<PhoneAccess> = _access
    fun refreshAccess() { _access.value = PhoneAccess.read(getApplication()) }

    val videos: StateFlow<VideoSettings?> = combine(content.observeMedia(), sync.autoVideoDownloads, sync.wifiOnlyMedia) { media, auto, wifi ->
        if (media.any { it.kind == "VIDEO" }) VideoSettings(auto, wifi) else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun change(arm: Boolean = true, block: suspend AlertChoices.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO + failure) {
            updates.withLock {
                choices.block()
                if (arm) coordinator.reconcile()
            }
            refreshAccess()
        }
    }

    fun setMode(mode: AlertMode) = change { setMode(mode) }
    fun setAt(prayer: PrayerName, on: Boolean) = change { setAt(prayer, on) }
    fun setBefore(prayer: PrayerName, on: Boolean) = change { setBefore(prayer, on) }
    fun setBeforeMinutes(minutes: Int?) = change { setBeforeMinutes(minutes) }
    fun setSound(moment: SoundMoment, choice: SoundChoice, prayer: PrayerName? = null) = change { setSound(moment, choice, prayer) }
    fun setRise(on: Boolean) = change(arm = false) { setRise(on) }
    fun setMinutes(prayer: PrayerName, minutes: Int) = change { setMinutes(prayer, minutes) }
    fun setDailySound(extra: AlertExtra, sound: AlertSound) = change(arm = false) { setDailySound(extra, sound) }
    fun setVolume(volume: Float) = change(arm = false) { setVolume(volume) }
    fun setQuiet(choice: QuietAlert) = change { setQuiet(choice) }
    fun setForm(form: NoticeForm) = change(arm = false) { setForm(form) }
    fun setExtra(extra: AlertExtra, on: Boolean) = change { setExtra(extra, on) }
    fun setAfterMinutes(minutes: Int) = change { setAfterMinutes(minutes) }
    fun setBySun(extra: AlertExtra, on: Boolean) = change { setBySun(extra, on) }

    /** The one switch over everything the app sends; every choice stays saved. */
    fun setMaster(on: Boolean) = change { prefs.setNotificationsEnabled(on) }

    fun setAutoVideos(on: Boolean) = change(arm = false) {
        sync.setAutoVideoDownloads(on)
        val app = getApplication<Application>()
        if (on) {
            MediaDownloadScheduler.resume(app, sync)
            MediaDownloadScheduler.enqueueAutoIfAllowed(app, sync)
        } else {
            MediaDownloadScheduler.cancelAll(app)
        }
    }
    fun setWifiOnly(on: Boolean) = change(arm = false) { sync.setWifiOnlyMedia(on) }

    /** Sends a real alert for the next prayer now, with the chosen form and sound. */
    fun tryNow() {
        viewModelScope.launch(Dispatchers.IO + failure) {
            val app = getApplication<Application>()
            val now = choices.state.first()
            val clock = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
            val today = prayers.getOrCreateToday(WaDates.todayEpochDay())
            val prayer = PrayerName.entries.firstOrNull { (today.minuteOf(it) ?: -1) > clock } ?: PrayerName.FAJR
            val message = PrayerNotice.of(app, prayer, Moment.AT, 0).let { it.copy(title = "تجربة: " + it.title) }
            val sent = AdhanNotifier.send(app, SoundMoment.AT, prayer, now.adhan, catalog, places.location.first().quietAlert, message)
            _message.value = if (sent) "أرسلنا إشعارًا للتجربة. انظر إلى أعلى الشاشة." else "لم يظهر الإشعار. اسمح بالإشعارات أولًا، ثم جرّب."
            refreshAccess()
        }
    }

    suspend fun permissionAsked() = prefs.setNotificationPermissionAsked(true)
    fun permissionAnswered() { refreshAccess(); change { } }

    private companion object { const val TAG = "WaAlertSettings" }
}

/** «الأذان والإشعارات»: everything about the alerts, on this page only. */
@Composable
fun AlertSettingsScreen(viewModel: AlertSettingsViewModel, showLate: Boolean = false, onBack: () -> Unit, onOpenFasting: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val access by viewModel.access.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val preview = rememberSoundPreview()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshAccess()
        onPauseOrDispose { }
    }
    WaScreen(title = "الأذان والإشعارات", onBack = onBack) { padding ->
        val s = state ?: return@WaScreen
        WaCards(padding, Modifier.testTag("alert_settings")) {
            AlertProblems(s, access, viewModel)
            AlertChoicesSection(s, viewModel, preview)
            SectionHeader("إضافات تختارها أنت")
            listOf(AlertExtra.MORNING, AlertExtra.EVENING).forEach { extra ->
                DailyAlertCard(extra, s, onSwitch = { viewModel.setExtra(extra, it) }, onSun = { viewModel.setBySun(extra, it) }) { DailySound(extra, s, preview) { viewModel.setDailySound(extra, it) } }
            }
            WaRows {
                listOf(AlertExtra.AFTER, AlertExtra.FASTING).forEach { extra ->
                    WaSwitchRow(extra.labelAr, s.isOn(extra), Modifier.testTag("extra_${extra.name}")) { viewModel.setExtra(extra, it) }
                    if (extra == AlertExtra.AFTER && s.isOn(extra)) {
                        Column { MinuteChips("كم دقيقة بعد دخول الوقت؟", PrayerLocationPrefs.AFTER_OPTIONS, s.place.afterMinutes) { viewModel.setAfterMinutes(it) } }
                    }
                    if (extra == AlertExtra.FASTING && s.isOn(extra)) WaLinkRow("بأي الأيام نذكّرك؟", onClick = onOpenFasting)
                }
            }
            WaSecondaryButton("جرّب الإشعار الآن", onClick = viewModel::tryNow, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("try_now"))
            message?.let { WaHint(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            videos?.let { v ->
                SectionHeader("فيديو المنشورات")
                WaRows {
                    WaSwitchRow("تنزيل الفيديو تلقائيًا", v.automatic, about = "لتشاهده لاحقًا بلا إنترنت.") { viewModel.setAutoVideos(it) }
                    WaSwitchRow("عبر Wi-Fi فقط", v.wifiOnly, enabled = v.automatic) { viewModel.setWifiOnly(it) }
                }
            }
            Late(access, showLate)
            WaRows { WaSwitchRow("كل الإشعارات", s.app.notificationsEnabled, Modifier.testTag("master"), about = "أوقفه ليتوقف كل ما يرسله التطبيق. تبقى اختياراتك محفوظة.") { viewModel.setMaster(it) } }
        }
    }
}

private class Problem(val text: String, val action: String? = null, val fix: () -> Unit = {})

/** What stands in the way of the alerts now, with the one step that solves it. Nothing is shown when all is well. */
@Composable
internal fun AlertProblems(s: AlertState, access: PhoneAccess, viewModel: AlertSettingsViewModel, onPlace: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.permissionAnswered() }
    fun phoneSettings() { NotificationAccess.openAppNotificationSettings(context) }
    fun allow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationAccess.hasRuntimePermission(context) && !s.app.notificationPermissionAsked) {
            scope.launch { viewModel.permissionAsked(); ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        } else {
            phoneSettings()
        }
    }
    val problem = when {
        !s.app.notificationsEnabled -> Problem("أوقفتَ كل الإشعارات.", "تشغيلها") { viewModel.setMaster(true) }
        !access.status.notificationsAllowed -> Problem("الهاتف لا يسمح للتطبيق بالإشعارات، فلن يصلك شيء.", "السماح بالإشعارات", ::allow)
        access.atOff && s.adhan.on.isNotEmpty() -> Problem("إشعار دخول الوقت متوقف في إعدادات الهاتف.", "فتح إعدادات الهاتف", ::phoneSettings)
        access.beforeOff && s.place.before.isNotEmpty() -> Problem("إشعار ما قبل الصلاة متوقف في إعدادات الهاتف.", "فتح إعدادات الهاتف", ::phoneSettings)
        access.status.backgroundRestricted -> Problem("الهاتف يمنع التطبيق من العمل في الخلفية، فقد لا يصلك شيء.", "فتح إعدادات التطبيق") { BackgroundRestrictions.openAppDetailsSettings(context) }
        !s.place.isConfigured -> if (onPlace == null) Problem("لم تحدّد مدينتك بعد، فلا مواقيت ولا تنبيه.") else Problem("لم تحدّد مدينتك بعد، فلا مواقيت ولا تنبيه.", "اختر مدينتك", onPlace)
        else -> return
    }
    WaCard(Modifier.testTag("alert_problem"), padding = if (problem.action == null) CardPadding else CardPaddingWithActions) {
        Text(problem.text, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.error)
        if (problem.action != null) WaTextAction(problem.action, problem.fix, Modifier.testTag("fix_problem"))
    }
}

/** How many alerts, their sounds, the minutes before, the silent phone and the form. A row opens its choices under it. */
@Composable
private fun AlertChoicesSection(s: AlertState, viewModel: AlertSettingsViewModel, preview: SoundPreview) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(key: String) {
        preview.stop()
        open = if (open == key) null else key
    }
    WaCard(label = "كم تنبيهًا تريد؟") {
        WaSegments(AlertMode.entries.map { it.labelAr }, s.mode.ordinal, Modifier.padding(top = 9.dp, bottom = 7.dp).testTag("alert_mode")) { viewModel.setMode(AlertMode.entries[it]) }
        WaHint(s.mode.aboutAr)
    }
    if (s.mode == AlertMode.CUSTOM) WaRows {
        PrayerName.entries.forEach { prayer ->
            val key = "each_${prayer.name}"
            WaValueRow(prayer.labelAr, summaryOf(s, prayer), Modifier.testTag(key)) { toggle(key) }
            if (open == key) EachPrayer(s, prayer, viewModel, preview)
        }
    }
    WaRows {
        WaValueRow(SoundMoment.AT.titleAr, s.adhan.at.labelAr, Modifier.testTag("row_sound_at")) { toggle("at") }
        if (open == "at") {
            SoundPicker(
                s.adhan.at, SoundMoment.AT, s.adhan, viewModel.catalog, preview,
                SoundActions({ viewModel.setSound(SoundMoment.AT, it) }, viewModel::setVolume, viewModel::setRise),
            )
        }
        WaValueRow("قبل الصلاة", s.beforeAr, Modifier.testTag("row_before")) { toggle("before") }
        if (open == "before") BeforeChips(s) { viewModel.setBeforeMinutes(it) }
        if (s.place.before.isNotEmpty()) {
            WaValueRow(SoundMoment.BEFORE.titleAr, s.adhan.before.labelAr, Modifier.testTag("row_sound_before")) { toggle("sound_before") }
            if (open == "sound_before") {
                SoundPicker(
                    s.adhan.before, SoundMoment.BEFORE, s.adhan, viewModel.catalog, preview,
                    SoundActions({ viewModel.setSound(SoundMoment.BEFORE, it) }, viewModel::setVolume, viewModel::setRise),
                )
            }
        }
        WaValueRow("والهاتف صامت", s.place.quietAlert.labelAr, Modifier.testTag("row_quiet")) { toggle("quiet") }
        if (open == "quiet") {
            Column(Modifier.selectableGroup().padding(bottom = 12.dp)) {
                WaLines {
                    QuietAlert.entries.forEach { q ->
                        WaRadioRow(q.labelAr, s.place.quietAlert == q, Modifier.testTag("quiet_${q.name}"), about = q.aboutAr) { viewModel.setQuiet(q) }
                    }
                }
                WaHint("ومثله «عدم الإزعاج»، ما دمت تسمح فيه بالمنبّهات. ولا يُسمع شيء في «الصمت التام».", Modifier.padding(top = 8.dp))
            }
        }
    }
    NoticeFormCards(s.app.noticeForm, viewModel::setForm)
}

private fun summaryOf(s: AlertState, prayer: PrayerName): String = when {
    s.adhan.isOn(prayer) && prayer in s.place.before -> "قبلها ووقتها"
    s.adhan.isOn(prayer) -> "وقتها فقط"
    prayer in s.place.before -> "قبلها فقط"
    else -> AlertState.OFF
}

/** One prayer alone: its two alerts, and a sound of its own for each. */
@Composable
private fun EachPrayer(s: AlertState, prayer: PrayerName, viewModel: AlertSettingsViewModel, preview: SoundPreview) {
    var sound by rememberSaveable(prayer) { mutableStateOf<SoundMoment?>(null) }
    WaLines(Modifier.padding(start = 14.dp, bottom = 8.dp)) {
        WaSwitchRow("عند دخول الوقت", s.adhan.isOn(prayer), Modifier.testTag("at_${prayer.name}")) { viewModel.setAt(prayer, it) }
        WaSwitchRow("قبل الصلاة", prayer in s.place.before, Modifier.testTag("before_${prayer.name}")) { viewModel.setBefore(prayer, it) }
        if (prayer in s.place.before) Column {
            MinuteChips("كم دقيقة قبلها؟", WorshipTimes.PREPARATION_OPTIONS, s.place.minutesBefore(prayer)) { viewModel.setMinutes(prayer, it) }
        }
        SoundMoment.entries.forEach { moment ->
            val on = if (moment == SoundMoment.AT) s.adhan.isOn(prayer) else prayer in s.place.before
            if (on) {
                val choice = s.adhan.soundOf(moment, prayer)
                WaValueRow(moment.titleAr, choice.labelAr, Modifier.testTag("sound_${moment.key}_${prayer.name}")) {
                    preview.stop()
                    sound = if (sound == moment) null else moment
                }
                if (sound == moment) {
                    SoundPicker(
                        choice, moment, s.adhan, viewModel.catalog, preview,
                        SoundActions({ viewModel.setSound(moment, it, prayer) }, viewModel::setVolume, viewModel::setRise),
                        prayer = prayer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeforeChips(s: AlertState, onMinutes: (Int?) -> Unit) {
    val off = s.place.before.isEmpty()
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 12.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WaChip(AlertState.OFF, off, Modifier.testTag("before_off")) { onMinutes(null) }
        WorshipTimes.PREPARATION_OPTIONS.forEach { m ->
            WaChip(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber), !off && s.place.advanceMinutes == m, Modifier.testTag("before_$m")) { onMinutes(m) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinuteChips(title: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    WaHint(title, Modifier.padding(top = 8.dp))
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { m -> WaChip(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber), selected == m) { onSelect(m) } }
    }
}

/** What to do when a notification is late. Every step shows the phone's real state; opening a page is never a grant. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Late(access: PhoneAccess, lit: Boolean = false) {
    val context = LocalContext.current
    // A hint led here: the row comes into view and is lit for two seconds.
    val view = remember { BringIntoViewRequester() }
    var light by rememberSaveable { mutableStateOf(lit) }
    LaunchedEffect(Unit) {
        if (!light) return@LaunchedEffect
        withFrameNanos { }
        view.bringIntoView()
        delay(2_000)
        light = false
    }
    val allowed = "مسموح"
    WaCard(label = "ماذا تفعل إن تأخر إشعار؟") {
    WaHint("بعض الهواتف تؤخّر الإشعارات لتوفير البطارية. راجع هذه الخطوات بالترتيب.", Modifier.padding(vertical = 4.dp))
    WaLines {
        WaValueRow(
            "المنبّهات الدقيقة", if (access.status.exactAlarmAllowed) allowed else "اسمح بها",
            Modifier.bringIntoViewRequester(view).then(if (light) Modifier.clip(ChipShape).background(WaTheme.colors.soft) else Modifier).testTag("row_exact"),
        ) { NotificationAccess.openExactAlarmSettings(context) }
        WaValueRow("البطارية: غير مقيّد", if (access.status.batteryUnrestricted) allowed else "افتح الإعداد") { BackgroundRestrictions.openBatteryOptimizationSettings(context) }
        if (access.status.backgroundRestricted) {
            WaValueRow("العمل في الخلفية ممنوع", "افتح الإعداد") { BackgroundRestrictions.openAppDetailsSettings(context) }
        }
    }
    BackgroundRestrictions.oemGuidance()?.let { oem ->
        Spacer(Modifier.height(8.dp))
        Text(oem.label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
        oem.steps.forEachIndexed { i, step -> WaHint(WaDates.formatNumber(i + 1L) + ". " + step) }
        WaTextAction("فتح إعدادات التطبيق", { BackgroundRestrictions.openAppDetailsSettings(context) })
    }
    }
}
