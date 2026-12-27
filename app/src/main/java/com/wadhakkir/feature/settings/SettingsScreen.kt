package com.wadhakkir.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.R
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.hijri.data.DaySettings
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek

/** What the app is built with, as its licences ask. Tanzil's terms require its address beside its name. */
private val LICENCES = listOf(
    "نص القرآن الكريم: مشروع تنزيل (tanzil.net)، رخصة Creative Commons Attribution 3.0، دون تغيير في النص.",
    "أسماء المدن وإحداثياتها: GeoNames، رخصة Creative Commons Attribution 4.0.",
    "الأذان: المركز الإسلامي في مالمو، رخصة Creative Commons Attribution 3.0، بعد اقتطاع ما بعد الأذان وتسوية الصوت.",
    "الخطوط: IBM Plex Sans Arabic وAmiri Quran وInter، رخصة SIL Open Font License 1.1.",
)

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
    ThemeMode.SYSTEM -> "حسب إعداد الجهاز"
    ThemeMode.LIGHT -> "فاتح"
    ThemeMode.DARK -> "داكن"
}

@Composable
private fun RadioLine(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
    }
}

/** One settings page per topic; each row opens it. */
@Composable
private fun SettingsLink(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = WaTheme.colors.textSecondary)
    }
}

/** One setting for the Hijri date and the countdown: what to show, and where. */
@Composable
private fun DayCard(viewModel: SettingsViewModel) {
    val day by viewModel.day.collectAsStateWithLifecycle()
    var widgetHelp by remember { mutableStateOf(false) }
    WaCard {
        SectionHeader("التاريخ الهجري وعداد رمضان")
        Text("ماذا نعرض؟", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        DayContent.entries.forEach { c -> RadioLine(c.labelAr, day.content == c) { viewModel.setDay(day.copy(content = c)) } }
        HorizontalDivider(color = WaTheme.colors.border)
        Text("وأين؟", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        PlaceSwitch("الصفحة الأولى في التطبيق", "تحت التحية في صفحة «اليوم».", day.firstPage) { viewModel.setDay(day.copy(firstPage = it)) }
        PlaceSwitch("شاشة القفل", "سطر صامت ثابت، بلا صوت ولا اهتزاز. بعض الهواتف تخفي الإشعارات الصامتة عن شاشة القفل من إعداداتها.", day.lockScreen) {
            viewModel.setDay(day.copy(lockScreen = it))
        }
        TextButton(onClick = { widgetHelp = !viewModel.addWidget() }) { Text("أضفه إلى شاشة الهاتف") }
        if (widgetHelp) {
            Text("اضغط ضغطة طويلة على شاشة الهاتف، ثم اختر الأدوات (Widgets)، ثم «وَذَكِّر».",
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun PlaceSwitch(title: String, about: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = WaTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            Text(about, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** الإعدادات: a few rows, each one says what it is for; then the look, the calendar, privacy and licences. */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onReplayIntro: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenPrayer: () -> Unit = {},
    onOpenAdhan: () -> Unit = {},
    onOpenFasting: () -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "—"
    }

    WaScreen(title = "الإعدادات", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            WaCard {
                SettingsLink("مدينتي", "منها تُحسب مواقيت الصلاة تلقائيًا. غيّرها إذا سافرت.", onOpenPrayer)
                HorizontalDivider(color = WaTheme.colors.border)
                SettingsLink("تنبيهات الصلاة", "التذكير قبل الصلاة وبعدها، وصوت الأذان، والتنبيه والهاتف صامت.", onOpenAdhan)
                HorizontalDivider(color = WaTheme.colors.border)
                SettingsLink("الصيام", "أسراره وقواعده، والتذكير بأيامه المستحبة.", onOpenFasting)
                HorizontalDivider(color = WaTheme.colors.border)
                SettingsLink("الإشعارات", "ماذا يصلك ومتى، وماذا تفعل إن تأخر إشعار.", onOpenNotifications)
                HorizontalDivider(color = WaTheme.colors.border)
                SettingsLink("إعادة الإعداد", "نمرّ معك على كل خطوة من البداية.", onReplayIntro)
            }

            WaCard {
                SectionHeader("المظهر")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                ThemeMode.entries.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = settings.themeMode == mode, role = Role.RadioButton) { viewModel.setTheme(mode) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.themeMode == mode, onClick = null)
                        Text(mode.labelAr(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
                    }
                }
                Spacer(Modifier.height(WaTheme.spacing.xs))
            }

            WaCard {
                SectionHeader("تنسيق الوقت")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                RadioLine("١٢ ساعة (${TaskSchedule.formatTime(20 * 60 + 30, use24h = false)})", !settings.use24hTime) { viewModel.setUse24h(false) }
                RadioLine("٢٤ ساعة (${TaskSchedule.formatTime(20 * 60 + 30, use24h = true)})", settings.use24hTime) { viewModel.setUse24h(true) }
            }

            WaCard {
                SectionHeader("التقويم الهجري")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                val preview = remember(settings.hijriAdjustment) {
                    HijriDates.from(java.time.LocalDate.now(), settings.hijriAdjustment).formattedAr
                }
                Text("التاريخ المعروض: $preview", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text("إن كان التاريخ الهجري في بلدك مختلفًا بيوم، فصحّحه من هنا.", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
                RadioLine("أنقص يومًا", settings.hijriAdjustment == -1) { viewModel.setHijriAdjustment(-1) }
                RadioLine("كما هو", settings.hijriAdjustment == 0) { viewModel.setHijriAdjustment(0) }
                RadioLine("زد يومًا", settings.hijriAdjustment == 1) { viewModel.setHijriAdjustment(1) }
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "لا يغيّر هذا مواقيت الصلاة.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
            }

            DayCard(viewModel)

            WaCard {
                SectionHeader("الخصوصية والبيانات")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "تُحفظ أهدافك وإجاباتك وسجل صلاتك وأذكارك على جهازك، ولا يرسلها التطبيق إلى خادمنا. " +
                        "إحداثيات موقعك التقريبي تبقى على الجهاز ولا تدخل في النسخ الاحتياطي. " +
                        "يستخدم التطبيق الإنترنت لتحديث المحتوى وتنزيل الوسائط وتواريخ رمضان فقط، ولا يحتوي على إعلانات أو أدوات تتبّع. " +
                        "قد ينسخ Android بقية بيانات التطبيق احتياطيًا إلى حسابك إن كان النسخ الاحتياطي مفعّلًا في جهازك.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
                )
                TextButton(onClick = { openLink(context, context.getString(R.string.privacy_policy_url)) }) { Text("سياسة الخصوصية") }
            }

            WaCard {
                var about by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { about = !about }) {
                    Text(if (about) "إغلاق معلومات التطبيق" else "عن التطبيق والتراخيص")
                }
                if (about) {
                Spacer(Modifier.height(WaTheme.spacing.md))
                WaBrandLockup(
                    modifier = Modifier.fillMaxWidth(),
                    logoSize = 128.dp,
                    showTagline = true,
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
                Text("وَذَكِّر — الإصدار $version", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.as_publisher),
                    contentDescription = "AS",
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                )
                LICENCES.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
                }
            }
        }
    }
}
