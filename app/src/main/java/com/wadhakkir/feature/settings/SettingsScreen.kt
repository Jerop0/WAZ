package com.wadhakkir.feature.settings

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.protectedday.platform.ProtectedDayAccessibilityService
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek

class SettingsViewModel(private val prefs: AppPrefs) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setFirstDay(day: DayOfWeek) { viewModelScope.launch { prefs.setFirstDayOfWeek(day) } }
    fun setUse24h(v: Boolean) { viewModelScope.launch { prefs.setUse24hTime(v) } }
    fun setHijriAdjustment(days: Int) { viewModelScope.launch { prefs.setHijriAdjustment(days) } }

    /** Check Usage Access permission (PACKAGE_USAGE_STATS). */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Check POST_NOTIFICATIONS on API 33+; on older versions check if notifications are enabled. */
    fun hasNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.areNotificationsEnabled()
        }
    }

    /** Check exact-alarm permission on API 33+; always true below. */
    fun hasExactAlarm(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /** Check whether the optional Protected Day AccessibilityService is enabled. */
    fun hasAccessibility(context: Context): Boolean {
        val expected = ComponentName(context, ProtectedDayAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabledServices.split(":").map { it.trim() }.contains(expected)
    }
}

private fun ThemeMode.labelAr() = when (this) {
    ThemeMode.SYSTEM -> "حسب إعداد الجهاز"
    ThemeMode.LIGHT -> "فاتح"
    ThemeMode.DARK -> "داكن"
}

/**
 * الإعدادات. Every control here changes something real and persists (DataStore).
 * Groups for notifications, focus and alarms are added together with those features —
 * never as placeholder switches.
 */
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

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onReplayIntro: () -> Unit,
    onOpenNotifications: () -> Unit = {},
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
                SectionHeader("الجدول والوقت")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text("أول يوم في الأسبوع", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
                listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY).forEach { d ->
                    RadioLine(WaDates.weekdayFullAr(d), settings.firstDayOfWeek == d) { viewModel.setFirstDay(d) }
                }
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text("تنسيق الوقت", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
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
                Text("تعديل اليوم (لاختلاف رؤية الهلال محليًّا)", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
                RadioLine("−١ يوم", settings.hijriAdjustment == -1) { viewModel.setHijriAdjustment(-1) }
                RadioLine("بدون تعديل (أم القرى)", settings.hijriAdjustment == 0) { viewModel.setHijriAdjustment(0) }
                RadioLine("+١ يوم", settings.hijriAdjustment == 1) { viewModel.setHijriAdjustment(1) }
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "لا يغيّر هذا التاريخ الميلادي للنظام ولا حسابات مواقيت الصلاة.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
            }

            WaCard(modifier = Modifier.clickable(onClick = onOpenNotifications)) {
                SectionHeader("التذكيرات والإشعارات")
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "تفعيل الإشعارات، تذكيرات الصلاة والأذكار والنية والمنشورات وجمل التذكير — ومن هنا تصل إلى ضبط التوقيت.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
            }

            PermissionsCard(viewModel)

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
                Spacer(Modifier.height(WaTheme.spacing.md))
                WaBrandLockup(
                    modifier = Modifier.fillMaxWidth(),
                    logoSize = 128.dp,
                    showTagline = true,
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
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

@Composable
private fun PermissionsCard(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val usageAccess = remember { viewModel.hasUsageAccess(context) }
    val notifications = remember { viewModel.hasNotifications(context) }
    val exactAlarm = remember { viewModel.hasExactAlarm(context) }
    val accessibility = remember { viewModel.hasAccessibility(context) }

    WaCard {
        SectionHeader("الأذونات والحماية")
        Spacer(Modifier.height(WaTheme.spacing.xs))

        PermissionRow(
            icon = Icons.Outlined.Visibility,
            title = "إحصائيات الاستخدام",
            granted = usageAccess,
            description = "مطلوب لاكتشاف التطبيق المفتوح أثناء «يومي في أمان» وإعادته إلى وَذَكِّر.",
            onOpenSettings = { openSettingsScreen(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
        )

        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))

        PermissionRow(
            icon = Icons.Outlined.Notifications,
            title = "الإشعارات",
            granted = notifications,
            description = "مطلوب لتذكيرات النية والآخرة وتنبيهات يومي في أمان.",
            onOpenSettings = { openAppNotificationSettings(context) },
        )

        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))

        PermissionRow(
            icon = Icons.Outlined.Schedule,
            title = "المنبّه الدقيق",
            granted = exactAlarm,
            description = "يحسّن توقيت التذكيرات على Android 12+.",
            onOpenSettings = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    openSettingsScreen(context, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                }
            },
        )

        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))

        PermissionRow(
            icon = Icons.Outlined.Accessibility,
            title = "الوصول المحسّن (اختياري)",
            granted = accessibility,
            description = "اكتشاف أسرع للتطبيق المفتوح أثناء الحماية. لا يقرأ محتوى الشاشة ولا ضغطات المفاتيح.",
            onOpenSettings = { openSettingsScreen(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
        )
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    granted: Boolean,
    description: String,
    onOpenSettings: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = if (granted) WaTheme.colors.success else WaTheme.colors.warning, modifier = Modifier.size(24.dp))
        Spacer(Modifier.padding(start = WaTheme.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            Text(
                if (granted) "$description — مفعّل" else description,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) WaTheme.colors.success else WaTheme.colors.textSecondary,
            )
        }
        if (!granted) {
            WaPrimaryButton(text = "منح", onClick = onOpenSettings)
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openSettingsScreen(context: Context, action: String) {
    val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    if (action == Settings.ACTION_USAGE_ACCESS_SETTINGS) {
        // Usage access screen is global; the user must pick وَذَكِّر from the list.
    }
    runCatching { context.startActivity(intent) }
}
