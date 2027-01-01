package com.wadhakkir.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.R
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.QURAN_TEXT_SIZES
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIconSquare
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.WaDhikrStyle
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.diagnostics.ProblemReport
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.alerts.AlertProblems
import com.wadhakkir.feature.alerts.AlertSettingsViewModel
import com.wadhakkir.feature.alerts.AlertState
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.hijri.data.DaySettings
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.share.ui.TextSharing
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** «عن التطبيق والتراخيص»: the name, the fonts, the texts and the sounds, each with its licence and its owner. */
private val LICENCES = listOf(
    "خط الآيات ونصها: خط «حفص» الإصدار ٢٠ ونصه، مجمع الملك فهد لطباعة المصحف الشريف، دون تغيير.",
    "خط العناوين والقوائم والشرح: IBM Plex Sans Arabic، رخصة SIL Open Font License 1.1.",
    "خط الأحاديث والأذكار: WaZaker Naskh، مأخوذ من خط DigitalKhatt New Madina مع أرقام وعلامات وحروف لاتينية من Scheherazade New (SIL)، رخصة SIL Open Font License 1.1.",
    "الآيات في نصوص الإشعارات: مشروع تنزيل (tanzil.net)، رخصة Creative Commons Attribution 3.0، دون تغيير في النص.",
    "البحث في الأحاديث: الموسوعة الحديثية (hdith.com)، وأحكام العلماء من الدرر السنية (dorar.net).",
    "أذان الفجر وأذان الصلوات الأربع، والتكبير والأذان المختصر منه: المركز الإسلامي في مالمو (Besim Azemi)، رخصة Creative Commons Attribution 3.0. التعديلات: حذف الصمت من أوله وما بعد الأذان، وحذف «الصلاة خير من النوم» من أذان الصلوات الأربع، وتسوية علو الصوت.",
    "الأذان الثاني للصلوات الأربع: Adam-synagda على ويكيميديا كومنز، CC0 1.0.",
    "النغمات الخمس (هدوء، قطرة، نسيم، نور، نقرة): من صنع التطبيق.",
    "أسماء المدن وإحداثياتها: GeoNames، رخصة Creative Commons Attribution 4.0.",
)

/** Outside addresses that a licence, the privacy policy or the hadith site asks for. Nothing opens by itself. */
private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

class SettingsViewModel(private val prefs: AppPrefs, private val dayDisplay: DayDisplay, private val adhkar: AdhkarProgressPrefs, private val sampleAyah: suspend () -> String) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val adhkarStep: StateFlow<Int> = adhkar.textStep.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdhkarProgressPrefs.DEFAULT_STEP)

    private val _sample = MutableStateFlow("")
    /** An ayah that shows the size of the letters. */
    val sample: StateFlow<String> = _sample.asStateFlow()
    private val _placed = MutableStateFlow(0)
    /** How many of the three widgets lie on the phone's screens. */
    val placed: StateFlow<Int> = _placed.asStateFlow()

    init {
        viewModelScope.launch { keepRunning("WaSettings", "the sample") { _sample.value = sampleAyah() } }
    }

    fun refresh() { viewModelScope.launch(Dispatchers.IO) { keepRunning("WaSettings", "the widgets") { _placed.value = dayDisplay.placed().size } } }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setUse24h(v: Boolean) { viewModelScope.launch { prefs.setUse24hTime(v); dayDisplay.refresh() } }
    fun setHijriAdjustment(days: Int) { viewModelScope.launch { prefs.setHijriAdjustment(days); dayDisplay.refresh() } }
    fun setQuranSize(size: Int) { viewModelScope.launch { prefs.setQuranTextSize(size) } }
    fun setAdhkarStep(step: Int) { viewModelScope.launch { adhkar.setTextStep(step) } }

    val day: StateFlow<DaySettings> = dayDisplay.settings
    fun setDay(next: DaySettings) { viewModelScope.launch { dayDisplay.update(next) } }
}

private fun ThemeMode.labelAr() = when (this) {
    ThemeMode.SYSTEM -> "حسب الهاتف"
    ThemeMode.LIGHT -> "فاتح"
    ThemeMode.DARK -> "داكن"
}

data class SettingsActions(
    val onPlace: () -> Unit = {},
    val onAlerts: () -> Unit = {},
    /** The steps for an alert that came late, at the end of the page of the alerts. */
    val onLate: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onGuide: () -> Unit = {},
    val onSetup: () -> Unit = {},
    val onWidgets: () -> Unit = {},
    /** Null in the copy from Google Play, which Google updates. */
    val onUpdates: (() -> Unit)? = null,
)

private enum class SettingsGroup(val titleAr: String, val aboutAr: String, val icon: ImageVector) {
    PRAYER("الصلاة والمدينة", "من مدينتك تُحسب المواقيت كل يوم.", WaIcons.Mosque),
    ALERTS("الأذان والإشعارات", "ما يصلك، ومتى، وبأي صوت.", WaIcons.Sound),
    PHONE("شاشة هاتفي", "التطبيق على شاشتك الرئيسية وشاشة القفل.", WaIcons.Home),
    LOOK("الشكل والخط والوقت", "كيف يبدو التطبيق وكيف تُكتب الأوقات.", WaIcons.TextSize),
    HELP("التحديث والمساعدة والخصوصية", "كل ما يخص التطبيق نفسه.", WaIcons.Leaf),
}

/** One setting. [words] are what the search finds it by; with [onlyInSearch] it stands on the page that it opens, and here only as a way to it. */
private class SettingRow(val group: SettingsGroup, val words: String, val onlyInSearch: Boolean = false, val content: @Composable () -> Unit)

/**
 * «الإعدادات»: only settings, in five groups. Each row shows its present value, and each setting stands in one place. First of all stands
 * what stops the notifications now, with one button that solves it.
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, alerts: AlertSettingsViewModel, actions: SettingsActions, onBack: () -> Unit) {
    val alertState by alerts.state.collectAsStateWithLifecycle()
    val access by alerts.access.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LifecycleResumeEffect(viewModel) {
        alerts.refreshAccess()
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val rows = settingRows(viewModel, alertState, actions)
    WaScreen(title = "الإعدادات", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("settings")) {
            WaSearchField(query, "ابحث في الإعدادات", { query = it })
            val wanted = remember(query) { PostFeed.normalize(query.trim()).split(' ').filter { it.isNotEmpty() } }
            if (wanted.isEmpty()) {
                alertState?.let { AlertProblems(it, access, alerts, actions.onPlace) }
                SettingsGroup.entries.forEach { group ->
                    GroupHead(group)
                    WaRows(Modifier.testTag("group_${group.name}")) { rows.filter { it.group == group && !it.onlyInSearch }.forEach { it.content() } }
                }
            } else {
                val found = rows.filter { row -> PostFeed.normalize(row.group.titleAr + " " + row.words).let { text -> wanted.all { it in text } } }
                if (found.isEmpty()) WaHint("لا يوجد إعداد بهذا الاسم. جرّب كلمة أخرى، مثل: الصوت، المدينة، داكن.")
                else WaRows(Modifier.testTag("settings_found")) { found.forEach { it.content() } }
            }
        }
    }
}

@Composable
private fun GroupHead(group: SettingsGroup) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    WaIconSquare(group.icon)
    Column(Modifier.weight(1f)) {
        Text(group.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
        WaHint(group.aboutAr)
    }
}

@Composable
private fun settingRows(viewModel: SettingsViewModel, alerts: AlertState?, actions: SettingsActions): List<SettingRow> {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val day by viewModel.day.collectAsStateWithLifecycle()
    val placed by viewModel.placed.collectAsStateWithLifecycle()
    val adhkarStep by viewModel.adhkarStep.collectAsStateWithLifecycle()
    val sample by viewModel.sample.collectAsStateWithLifecycle()
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(key: String) { shown = if (shown == key) null else key }
    val version = remember { versionOf(context) }
    val hijri = remember(settings.hijriAdjustment) { HijriDates.from(LocalDate.now(), settings.hijriAdjustment).formattedAr }

    return buildList {
        fun row(group: SettingsGroup, words: String, onlyInSearch: Boolean = false, content: @Composable () -> Unit) { add(SettingRow(group, words, onlyInSearch, content)) }

        row(SettingsGroup.PRAYER, "مدينتك المدينة الموقع البلد مواقيت") {
            WaLinkRow("مدينتك", Modifier.testTag("row_city"), value = alerts?.place?.let { it.cityAr ?: if (it.isConfigured) "موقعك التقريبي" else "اخترها" }, onClick = actions.onPlace)
        }

        row(SettingsGroup.ALERTS, "التنبيهات عدد هادئ معتاد مخصص كم تنبيها") {
            WaLinkRow("التنبيهات", Modifier.testTag("row_alerts"), about = "كم تنبيهًا يصلك لكل صلاة", value = alerts?.let { if (it.app.notificationsEnabled) it.mode.labelAr else "متوقفة" }, onClick = actions.onAlerts)
        }
        row(SettingsGroup.ALERTS, "صوت الأذان نغمة تكبير المؤذن قطرة هدوء اهتزاز علو") {
            WaLinkRow("الصوت عند دخول الوقت", Modifier.testTag("row_sound"), value = alerts?.adhan?.at?.labelAr, onClick = actions.onAlerts)
        }
        row(SettingsGroup.ALERTS, "قبل الصلاة دقائق") { WaLinkRow("قبل الصلاة", Modifier.testTag("row_before"), value = alerts?.beforeAr, onClick = actions.onAlerts) }
        row(SettingsGroup.ALERTS, "الصيام الاثنين الخميس الأيام البيض السحور تذكير") {
            WaLinkRow("التذكير بالصيام", Modifier.testTag("row_fasting"), value = alerts?.let { if (it.fasting) "يعمل" else AlertState.OFF }, onClick = actions.onFasting)
        }
        row(SettingsGroup.ALERTS, "الهاتف صامت عدم الإزعاج", onlyInSearch = true) { WaLinkRow("والهاتف صامت", value = alerts?.place?.quietAlert?.labelAr, onClick = actions.onAlerts) }
        row(SettingsGroup.ALERTS, "القصير الطويل شكل الإشعار منشور الصباح المساء الشروق الليل", onlyInSearch = true) { WaLinkRow("شكل الإشعار وإضافاته", onClick = actions.onAlerts) }
        row(SettingsGroup.ALERTS, "تأخر إشعار بطارية منبهات دقيقة خلفية لا يصل", onlyInSearch = true) { WaLinkRow("ماذا تفعل إن تأخر إشعار؟", onClick = actions.onLate) }

        row(SettingsGroup.PHONE, "ويدجت الأدوات الشاشة الرئيسية الصلاة القادمة widget") {
            WaLinkRow("الويدجت", Modifier.testTag("row_widgets"), about = "الصلاة القادمة، والأذكار، وصلوات اليوم", value = if (placed == 0) "لم تُضف" else "أُضيف ${WaDates.formatNumber(placed.toLong())}", onClick = actions.onWidgets)
        }
        row(SettingsGroup.PHONE, "شاشة القفل مغلق") { WaLinkRow("شاشة القفل", Modifier.testTag("row_lock"), value = if (day.lockScreen) "تعمل" else AlertState.OFF, onClick = actions.onWidgets) }

        row(SettingsGroup.LOOK, "المظهر فاتح داكن ليلي الوضع لون") {
            WaValueRow("المظهر", settings.themeMode.labelAr(), Modifier.testTag("row_theme")) { toggle("theme") }
            if (shown == "theme") Group { ThemeMode.entries.forEach { m -> WaRadioRow(m.labelAr(), settings.themeMode == m) { viewModel.setTheme(m) } } }
        }
        row(SettingsGroup.LOOK, "خط المصحف القرآن حجم كبير صغير") {
            WaValueRow("خط المصحف", WaDates.formatNumber(settings.quranTextSize.toLong()), Modifier.testTag("row_quran_size")) { toggle("quran_size") }
            if (shown == "quran_size") Group { QuranTextSize(settings.quranTextSize, sample, viewModel::setQuranSize) }
        }
        row(SettingsGroup.LOOK, "خط الأذكار حجم كبير صغير") {
            WaValueRow("خط الأذكار", ADHKAR_SIZES[adhkarStep], Modifier.testTag("row_adhkar_size")) { toggle("adhkar_size") }
            if (shown == "adhkar_size") Group {
                Text("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", style = WaDhikrStyle.run { copy(fontSize = fontSize * AdhkarProgressPrefs.TEXT_STEPS[adhkarStep]) }, color = WaTheme.colors.textPrimary)
                ADHKAR_SIZES.forEachIndexed { i, name -> WaRadioRow(name, adhkarStep == i) { viewModel.setAdhkarStep(i) } }
            }
        }
        row(SettingsGroup.LOOK, "الوقت الساعة ١٢ ٢٤ 12 24") {
            WaValueRow("الوقت", if (settings.use24hTime) "٢٤ ساعة" else "١٢ ساعة", Modifier.testTag("row_time")) { toggle("time") }
            if (shown == "time") Group {
                WaRadioRow("١٢ ساعة", !settings.use24hTime, about = TaskSchedule.formatTime(EXAMPLE, use24h = false)) { viewModel.setUse24h(false) }
                WaRadioRow("٢٤ ساعة", settings.use24hTime, about = TaskSchedule.formatTime(EXAMPLE, use24h = true)) { viewModel.setUse24h(true) }
            }
        }
        row(SettingsGroup.LOOK, "التاريخ الهجري يوم تصحيح") {
            WaValueRow("التاريخ الهجري", hijri, Modifier.testTag("row_hijri")) { toggle("hijri") }
            if (shown == "hijri") Group {
                WaHint("إن كان التاريخ في بلدك مختلفًا بيوم، فصحّحه من هنا. لا يغيّر هذا مواقيت الصلاة.", Modifier.padding(vertical = 6.dp))
                WaRadioRow("أنقص يومًا", settings.hijriAdjustment == -1) { viewModel.setHijriAdjustment(-1) }
                WaRadioRow("كما هو", settings.hijriAdjustment == 0) { viewModel.setHijriAdjustment(0) }
                WaRadioRow("زد يومًا", settings.hijriAdjustment == 1) { viewModel.setHijriAdjustment(1) }
            }
        }
        row(SettingsGroup.LOOK, "صفحة اليوم التاريخ عداد رمضان") {
            WaValueRow("التاريخ وعداد رمضان في «اليوم»", if (day.firstPage) SHORT_CONTENT.getValue(day.content) else "لا يظهر", Modifier.testTag("row_day")) { toggle("day") }
            if (shown == "day") Group { DayChoices(day, viewModel) }
        }

        actions.onUpdates?.let { onUpdates -> row(SettingsGroup.HELP, "التحديث نسخة جديدة إصدار") { WaLinkRow("التحديث", Modifier.testTag("row_updates"), value = version, onClick = onUpdates) } }
        row(SettingsGroup.HELP, "كيف أستخدم التطبيق شرح مساعدة دليل") { WaLinkRow("كيف أستخدم التطبيق؟", Modifier.testTag("row_guide"), onClick = actions.onGuide) }
        row(SettingsGroup.HELP, "إعادة الإعداد البداية") { WaLinkRow("إعادة الإعداد", Modifier.testTag("row_setup"), about = "الخطوات الأربع من البداية", onClick = actions.onSetup) }
        row(SettingsGroup.HELP, "تقرير المشكلة خطأ توقف عطل") { ReportRow() }
        row(SettingsGroup.HELP, "الخصوصية بياناتي") {
            WaValueRow("الخصوصية", if (shown == "privacy") "إخفاء" else "اقرأ", Modifier.testTag("row_privacy")) { toggle("privacy") }
            if (shown == "privacy") Group { Privacy() }
        }
        row(SettingsGroup.HELP, "عن التطبيق التراخيص رخص الخطوط النسخة") {
            WaValueRow("عن التطبيق والتراخيص", version, Modifier.testTag("row_about")) { toggle("about") }
            if (shown == "about") Group { About() }
        }
    }
}

private val ADHKAR_SIZES = listOf("صغير", "عادي", "كبير", "كبير جدًا")
private val SHORT_CONTENT = mapOf(DayContent.BOTH to "كلاهما", DayContent.HIJRI to "التاريخ فقط", DayContent.RAMADAN to "رمضان فقط")

/** The size of the letters of the Mushaf with an ayah that changes at once. */
@Composable
private fun QuranTextSize(size: Int, sample: String, onSize: (Int) -> Unit) {
    Text(sample, style = WaQuranReadingStyle.copy(fontSize = size.sp), color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WaSecondaryButton("أصغر", { onSize(size - 2) }, Modifier.weight(1f).testTag("text_smaller"), enabled = size > QURAN_TEXT_SIZES.first)
        WaSecondaryButton("أكبر", { onSize(size + 2) }, Modifier.weight(1f).testTag("text_larger"), enabled = size < QURAN_TEXT_SIZES.last)
    }
}

/** «انسخ تقرير المشكلة»: only copied, for the person to paste where they like. */
@Composable
private fun ReportRow() {
    val context = LocalContext.current
    var said by rememberSaveable { mutableStateOf<String?>(null) }
    WaLinkRow("انسخ تقرير المشكلة", Modifier.testTag("row_report"), about = said ?: "لا يُرسل شيء وحده. فيه نوع الخطأ ومكانه، وليس فيه ما كتبته.") {
        val report = ProblemReport.text(context)
        report?.let { TextSharing.copy(context, it) }
        said = if (report == null) "لا توجد مشكلة مسجّلة على هاتفك." else "نُسخ. الصقه في رسالتك إلينا."
    }
}

private const val EXAMPLE = 20 * 60 + 30

private fun versionOf(context: Context): String =
    WaDates.digits(runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "")

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup().padding(start = 10.dp, bottom = 12.dp)) { content() }
}

/** One setting for the Hijri date and the countdown: what to show, and where. */
@Composable
private fun DayChoices(day: DaySettings, viewModel: SettingsViewModel) {
    DayContent.entries.forEach { c -> WaRadioRow(c.labelAr, day.content == c) { viewModel.setDay(day.copy(content = c)) } }
    WaSwitchRow("الصفحة الأولى في التطبيق", day.firstPage) { viewModel.setDay(day.copy(firstPage = it)) }
}

@Composable
private fun Privacy() {
    val context = LocalContext.current
    Text(
        "ما تكتبه وتحسبه (أهدافك، وعلامات صلاتك، وأذكارك، وخطة رمضان) يبقى على هاتفك، ولا يُرسل إلى خادمنا. " +
            "إحداثيات موقعك التقريبي لا تغادر الهاتف ولا تدخل في النسخ الاحتياطي. " +
            "يستخدم التطبيق الإنترنت لتحديث المحتوى وتواريخ رمضان، وعند بحثك في الأحاديث فقط تصل كلمات البحث وعنوان اتصالك (IP) إلى موقع hdith.com. " +
            "وحين تستمع إلى تلاوة يأتي الصوت مباشرة من everyayah.com أو mp3quran.net، فيرى الموقع عنوان اتصالك. " +
            "وحين تفتح كتابًا طويلًا من كتب التفسير يأتي نصه مباشرة من surahapp.com (تطبيق «سورة»، مركز تفسير)، فيرى الموقع عنوان اتصالك والآية التي فتحتها. " +
            "لا إعلانات، ولا أدوات تتبّع. قد ينسخ Android بقية بيانات التطبيق احتياطيًا إلى حسابك إن كان النسخ الاحتياطي مفعّلًا في هاتفك.",
        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp),
    )
    TextButton(onClick = { openLink(context, context.getString(R.string.privacy_policy_url)) }) { Text("سياسة الخصوصية", style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun About() {
    val context = LocalContext.current
    WaBrandLockup(Modifier.fillMaxWidth().padding(vertical = 16.dp), showTagline = true)
    Image(
        painterResource(R.drawable.as_publisher), contentDescription = "AS", modifier = Modifier.fillMaxWidth().height(72.dp),
    )
    LICENCES.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 8.dp)) }
    TextButton(onClick = { openLink(context, HADITH_SITE) }) { Text("hdith.com", style = MaterialTheme.typography.labelLarge) }
    var full by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { full = !full }, modifier = Modifier.testTag("font_licences")) { Text(if (full) "إخفاء رخص الخطوط" else "نص رخص الخطوط", style = MaterialTheme.typography.labelLarge) }
    if (full) {
        val texts = remember { FONT_LICENCES.map { name -> runCatching { context.assets.open("licenses/$name").bufferedReader().use { it.readText() } }.getOrDefault("") } }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            texts.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 12.dp)) }
        }
    }
}

private const val HADITH_SITE = "https://hdith.com"
val FONT_LICENCES = listOf("Hafs_20-LICENSE.txt", "IBMPlexSansArabic-OFL.txt", "DigitalKhatt-Madina-OFL.txt", "ScheherazadeNew-OFL.txt")
