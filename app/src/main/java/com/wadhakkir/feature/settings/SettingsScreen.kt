package com.wadhakkir.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val prefs: AppPrefs) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
}

private fun ThemeMode.labelAr() = when (this) {
    ThemeMode.SYSTEM -> "حسب إعداد الجهاز"
    ThemeMode.LIGHT -> "فاتح"
    ThemeMode.DARK -> "داكن"
}

/**
 * الإعدادات. Every control here changes something real and persists (DataStore).
 * Groups for notifications, scheduling, focus and alarms are added together with those
 * features — never as placeholder switches.
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onReplayIntro: () -> Unit) {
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
                Text("اللغة: العربية (اللغة المتاحة حاليًا).", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }

            WaCard {
                SectionHeader("الخصوصية والبيانات")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "كل ما تكتبه — غايتك وأهدافك وإجاباتك — يُحفظ على جهازك فقط. لا يحتاج التطبيق إلى اتصال بالإنترنت، ولا يرفع بياناتك، ولا يستخدم أدوات تتبّع أو تحليلات.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "تصدير البيانات والنسخ الاحتياطي لم يُبنَ بعد (مخطط له في المهمة WAZ-026).",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
            }

            WaCard {
                SectionHeader("عن التطبيق")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text("وَذَكِّر — الإصدار $version", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "الخط: IBM Plex Sans Arabic — مرخّص برخصة SIL Open Font License 1.1.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
                TextButton(onClick = onReplayIntro) { Text("عرض المقدمة مرة أخرى") }
            }
        }
    }
}

