package com.wadhakkir.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.R
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.hijri.data.DaySettings
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** «عن التطبيق والتراخيص»: the name, the fonts, the texts and the sounds, each with its licence and its owner. */
private val LICENCES = listOf(
    "خط الآيات ونصها: خط «حفص» الإصدار ٢٠ ونصه، مجمع الملك فهد لطباعة المصحف الشريف، دون تغيير.",
    "خط بقية التطبيق: WaZaker Naskh، مأخوذ من خط DigitalKhatt New Madina مع أرقام وعلامات وحروف لاتينية من Scheherazade New (SIL)، رخصة SIL Open Font License 1.1.",
    "الآيات في نصوص الإشعارات: مشروع تنزيل (tanzil.net)، رخصة Creative Commons Attribution 3.0، دون تغيير في النص.",
    "البحث في الأحاديث: الموسوعة الحديثية (hdith.com)، وأحكام العلماء من الدرر السنية (dorar.net).",
    "أذان الفجر وأذان الصلوات الأربع، و«الله أكبر الله أكبر»: المركز الإسلامي في مالمو (Besim Azemi)، رخصة Creative Commons Attribution 3.0، بعد القص وتسوية الصوت.",
    "الأذان الثاني للصلوات الأربع: Adam-synagda على ويكيميديا كومنز، CC0 1.0.",
    "النغمات الأربع (هدوء، قطرة، نسيم، نور): من صنع التطبيق.",
    "أسماء المدن وإحداثياتها: GeoNames، رخصة Creative Commons Attribution 4.0.",
)

/** Outside addresses that a licence, the privacy policy or the hadith site asks for. Nothing opens by itself. */
private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

class SettingsViewModel(private val prefs: AppPrefs, private val dayDisplay: DayDisplay) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setFirstDay(day: DayOfWeek) { viewModelScope.launch { prefs.setFirstDayOfWeek(day) } }
    fun setUse24h(v: Boolean) { viewModelScope.launch { prefs.setUse24hTime(v) } }
    fun setHijriAdjustment(days: Int) { viewModelScope.launch { prefs.setHijriAdjustment(days); dayDisplay.refresh() } }

    val day: StateFlow<DaySettings> = dayDisplay.settings
    fun setDay(next: DaySettings) { viewModelScope.launch { dayDisplay.update(next) } }
    fun addWidget(): Boolean = dayDisplay.addWidget()
}

private fun ThemeMode.labelAr() = when (this) {
    ThemeMode.SYSTEM -> "حسب الهاتف"
    ThemeMode.LIGHT -> "فاتح"
    ThemeMode.DARK -> "داكن"
}

data class SettingsActions(
    val onPlace: () -> Unit = {},
    val onAlerts: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onGuide: () -> Unit = {},
    val onSetup: () -> Unit = {},
    /** Null in the copy from Google Play, which Google updates. */
    val onUpdates: (() -> Unit)? = null,
)

/** «الإعدادات»: first the pages that matter, then the look, the calendar, privacy and the licences. A row opens under itself. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, actions: SettingsActions, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val day by viewModel.day.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(key: String) { open = if (open == key) null else key }
    WaScreen(title = "الإعدادات", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter).testTag("settings"),
        ) {
            WaLinkRow("مدينتي", about = "منها تُحسب مواقيت الصلاة تلقائيًا", onClick = actions.onPlace)
            WaLinkRow("الأذان والإشعارات", about = "كم تنبيهًا، وصوته، وشكله", onClick = actions.onAlerts)
            WaLinkRow("الصيام", about = "أيامه المستحبة، والتذكير بها", onClick = actions.onFasting)
            WaLinkRow("كيف أستخدم التطبيق؟", onClick = actions.onGuide)
            actions.onUpdates?.let { WaLinkRow("التحديث", about = "تصلك النسخة الجديدة وحدها", onClick = it) }
            WaLinkRow("إعادة الإعداد", about = "الخطوات الأربع من البداية", onClick = actions.onSetup)

            Spacer(Modifier.height(20.dp))
            WaValueRow("المظهر", settings.themeMode.labelAr(), Modifier.testTag("row_theme")) { toggle("theme") }
            if (open == "theme") Group { ThemeMode.entries.forEach { m -> WaRadioRow(m.labelAr(), settings.themeMode == m) { viewModel.setTheme(m) } } }
            WaValueRow("الوقت", if (settings.use24hTime) "٢٤ ساعة" else "١٢ ساعة", Modifier.testTag("row_time")) { toggle("time") }
            if (open == "time") Group {
                WaRadioRow("١٢ ساعة", !settings.use24hTime, about = TaskSchedule.formatTime(EXAMPLE, use24h = false)) { viewModel.setUse24h(false) }
                WaRadioRow("٢٤ ساعة", settings.use24hTime, about = TaskSchedule.formatTime(EXAMPLE, use24h = true)) { viewModel.setUse24h(true) }
            }
            val hijri = remember(settings.hijriAdjustment) { HijriDates.from(LocalDate.now(), settings.hijriAdjustment).formattedAr }
            WaValueRow("التاريخ الهجري", hijri, Modifier.testTag("row_hijri")) { toggle("hijri") }
            if (open == "hijri") Group {
                WaHint("إن كان التاريخ في بلدك مختلفًا بيوم، فصحّحه من هنا. لا يغيّر هذا مواقيت الصلاة.", Modifier.padding(vertical = 6.dp))
                WaRadioRow("أنقص يومًا", settings.hijriAdjustment == -1) { viewModel.setHijriAdjustment(-1) }
                WaRadioRow("كما هو", settings.hijriAdjustment == 0) { viewModel.setHijriAdjustment(0) }
                WaRadioRow("زد يومًا", settings.hijriAdjustment == 1) { viewModel.setHijriAdjustment(1) }
            }
            WaValueRow("أين يظهر التاريخ وعداد رمضان؟", placesOf(day), Modifier.testTag("row_day")) { toggle("day") }
            if (open == "day") Group { DayChoices(day, viewModel) }

            Spacer(Modifier.height(20.dp))
            WaValueRow("الخصوصية", "اقرأ", Modifier.testTag("row_privacy")) { toggle("privacy") }
            if (open == "privacy") Group { Privacy() }
            WaValueRow("عن التطبيق والتراخيص", versionOf(LocalContext.current), Modifier.testTag("row_about")) { toggle("about") }
            if (open == "about") Group { About() }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private const val EXAMPLE = 20 * 60 + 30

private fun versionOf(context: Context): String =
    WaDates.digits(runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "")

private fun placesOf(day: DaySettings): String =
    listOfNotNull("الصفحة الأولى".takeIf { day.firstPage }, "شاشة القفل".takeIf { day.lockScreen }).joinToString("، ").ifEmpty { "لا يظهر" }

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup().padding(start = 12.dp, bottom = 12.dp)) { content() }
}

/** One setting for the Hijri date and the countdown: what to show, and where. */
@Composable
private fun DayChoices(day: DaySettings, viewModel: SettingsViewModel) {
    var widgetHelp by remember { mutableStateOf(false) }
    DayContent.entries.forEach { c -> WaRadioRow(c.labelAr, day.content == c) { viewModel.setDay(day.copy(content = c)) } }
    WaSwitchRow("الصفحة الأولى في التطبيق", day.firstPage) { viewModel.setDay(day.copy(firstPage = it)) }
    WaSwitchRow("شاشة القفل", day.lockScreen, about = "سطر صامت ثابت، بلا صوت ولا اهتزاز.") { viewModel.setDay(day.copy(lockScreen = it)) }
    TextButton(onClick = { widgetHelp = !viewModel.addWidget() }) { Text("أضفه إلى شاشة الهاتف", style = MaterialTheme.typography.labelLarge) }
    if (widgetHelp) WaHint("اضغط ضغطة طويلة على شاشة الهاتف، ثم اختر الأدوات (Widgets)، ثم «وَذَكِّر».")
}

@Composable
private fun Privacy() {
    val context = LocalContext.current
    Text(
        "ما تكتبه وتحسبه (أهدافك، وعلامات صلاتك، وأذكارك، وخطة رمضان) يبقى على هاتفك، ولا يُرسل إلى خادمنا. " +
            "إحداثيات موقعك التقريبي لا تغادر الهاتف ولا تدخل في النسخ الاحتياطي. " +
            "يستخدم التطبيق الإنترنت لتحديث المحتوى وتواريخ رمضان، وعند بحثك في الأحاديث فقط تصل كلمات البحث وعنوان اتصالك (IP) إلى موقع hdith.com. " +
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
val FONT_LICENCES = listOf("Hafs_20-LICENSE.txt", "DigitalKhatt-Madina-OFL.txt", "ScheherazadeNew-OFL.txt")
