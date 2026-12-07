@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.wadhakkir.feature.reminder.ui

import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaInlineMessage
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.domain.CategoryFilter
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.RotationMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ar = Locale("ar")
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", ar)
private fun formatMinute(minute: Int): String = String.format(ar, "%02d:%02d", minute / 60, minute % 60)

private fun formatNextReminder(ms: Long?): String {
    if (ms == null) return "لا يوجد تذكير مقبل"
    val zdt = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val day = WaDates.relativeEpochDayLabel(zdt.toLocalDate().toEpochDay(), WaDates.todayEpochDay())
    return "$day عند ${timeFormatter.format(zdt.toLocalTime())}"
}

private fun DayOfWeek.shortAr(): String = WaDates.weekdayShortAr(this)

/**
 * Reminder settings screen. Lets the user enable/disable reminders, choose fixed
 * times or interval mode, set weekdays, categories, rotation, quiet/active hours,
 * daily cap, pause/resume/stop, and send a test preview.
 */
@Composable
fun ReminderScreen(
    viewModel: ReminderViewModel,
    onBack: () -> Unit,
    onOpenSentenceLibrary: () -> Unit,
    onOpenContentSettings: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    WaScreen(
        title = "التذكيرات",
        onBack = onBack,
        snackbarHostState = snackbar,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item { StatusCard(state, viewModel) }
            item { PermissionsCard(state, viewModel) }
            item { ModeCard(state, viewModel) }
            item { TimesCard(state, viewModel) }
            item { WeekdaysCard(state, viewModel) }
            // Sentence filter / rotation settings are hidden: sentences are not a notification source
            // in this release (their saved values are kept for a later one).
            item { IntervalCard(state, viewModel) }
            item { QuietHoursCard(state, viewModel) }
            item { ActiveHoursCard(state, viewModel) }
            item { DailyCapCard(state, viewModel) }
            item { PauseCard(state, viewModel) }
            item { PreviewCard(viewModel, onOpenSentenceLibrary) }
            item {
                WaCard(modifier = Modifier.clickable(onClick = onOpenContentSettings)) {
                    Text("تذكيرات المحتوى", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Text(
                        "المنشورات والنية وحسن الخلق — التحكم في التضمين والنِّسبة والعناصر.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary,
                    )
                }
            }
            item { HonestNotesCard() }
        }
    }
}

@Composable
private fun StatusCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("تفعيل التذكيرات", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.settings.enabled) "التذكيرات مفعّلة" else "التذكيرات معطّلة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }
            Switch(checked = state.settings.enabled, onCheckedChange = { viewModel.setEnabled(it) })
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(WaTheme.spacing.sm))
            Text(
                "التذكير المقبل: ${formatNextReminder(state.nextReminderMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textPrimary,
            )
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            if (state.settings.dailyMax <= 0) {
                "أُرسل اليوم: ${WaDates.formatNumber(state.todayShownCount.toLong())} (بلا حد يومي)"
            } else {
                "أُرسل اليوم: ${WaDates.formatNumber(state.todayShownCount.toLong())} من ${WaDates.formatNumber(state.settings.dailyMax.toLong())}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun PermissionsCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    if (state.notificationsEnabled && state.exactAlarmEnabled) return
    WaCard {
        SectionHeader("الأذونات")
        if (!state.notificationsEnabled) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                "إشعارات التطبيق معطّلة. فعّلها لتصلك التذكيرات.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(WaTheme.spacing.xs))
            WaPrimaryButton(
                text = "فتح إعدادات الإشعارات",
                onClick = { viewModel.openNotificationSettings() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!state.exactAlarmEnabled) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                "إذن المنبّه الدقيق مطلوب لتوصيل التذكيرات في وقتها على Android 12+.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(WaTheme.spacing.xs))
            WaSecondaryButton(
                text = "طلب الإذن",
                onClick = { viewModel.openExactAlarmSettings() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ModeCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    WaCard {
        SectionHeader("طريقة التذكير")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = state.settings.mode == ReminderMode.FIXED_TIMES,
                onClick = { viewModel.setMode(ReminderMode.FIXED_TIMES) },
            )
            Text("أوقات ثابتة", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = state.settings.mode == ReminderMode.INTERVAL,
                onClick = { viewModel.setMode(ReminderMode.INTERVAL) },
            )
            Text("تكرار بفاصل زمني", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
        }
    }
}

@Composable
private fun TimesCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    if (state.settings.mode != ReminderMode.FIXED_TIMES) return
    var showPicker by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableIntStateOf(-1) }

    WaCard {
        SectionHeader("الأوقات الثابتة")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.settings.fixedTimes.sorted().forEachIndexed { index, time ->
                FilterChip(
                    selected = true,
                    onClick = { editingIndex = index; showPicker = true },
                    label = { Text(timeFormatter.format(time)) },
                )
            }
            FilterChip(
                selected = false,
                onClick = { editingIndex = -1; showPicker = true },
                label = { Text("+ إضافة وقت") },
            )
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        TextButton(onClick = {
            viewModel.setFixedTimes(state.settings.fixedTimes + LocalTime.of(12, 0))
        }) {
            Text("إضافة وقت جديد")
        }
    }

    if (showPicker) {
        val initial = if (editingIndex >= 0) state.settings.fixedTimes.getOrElse(editingIndex) { LocalTime.of(12, 0) } else LocalTime.of(12, 0)
        WaTimePickerDialog(
            title = "اختر وقت التذكير",
            initialMinute = initial.hour * 60 + initial.minute,
            use24h = true,
            onConfirm = { minute ->
                val newTime = LocalTime.of(minute / 60, minute % 60)
                val next = if (editingIndex >= 0) {
                    state.settings.fixedTimes.toMutableList().apply { set(editingIndex, newTime) }
                } else {
                    state.settings.fixedTimes + newTime
                }
                viewModel.setFixedTimes(next.distinct().sorted())
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun WeekdaysCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    WaCard {
        SectionHeader("أيام الأسبوع")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                val selected = state.settings.weekdays.contains(day)
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.toggleWeekday(day) },
                    label = { Text(day.shortAr()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = WaTheme.colors.surfaceSecondary,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun FilterCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    WaCard {
        SectionHeader("المحتوى والتدوير")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text("نوع الجمل", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryFilter.entries.forEach { filter ->
                Row(
                    Modifier.toggleable(
                        value = state.settings.categoryFilter == filter,
                        role = Role.RadioButton,
                    ) { viewModel.setCategoryFilter(filter) }.padding(end = WaTheme.spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.settings.categoryFilter == filter, onClick = null)
                    Text(
                        when (filter) {
                            CategoryFilter.INTENTION -> "النية"
                            CategoryFilter.HEREAFTER -> "الآخرة"
                            CategoryFilter.BOTH -> "كلاهما"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = WaTheme.spacing.xs),
                    )
                }
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text("طريقة التدوير", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RotationMode.entries.forEach { mode ->
                Row(
                    Modifier.toggleable(
                        value = state.settings.rotationMode == mode,
                        role = Role.RadioButton,
                    ) { viewModel.setRotationMode(mode) }.padding(end = WaTheme.spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.settings.rotationMode == mode, onClick = null)
                    Text(
                        when (mode) {
                            RotationMode.SEQUENTIAL -> "بالتسلسل"
                            RotationMode.RANDOM -> "عشوائي"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = WaTheme.spacing.xs),
                    )
                }
            }
        }
    }
}

@Composable
private fun IntervalCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    if (state.settings.mode != ReminderMode.INTERVAL) return
    var showAdvancedWarning by remember { mutableStateOf(false) }

    WaCard {
        SectionHeader("فاصل التكرار")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = state.settings.intervalMinutes == 5,
                onClick = { viewModel.setIntervalMinutes(5) },
            )
            Text("كل 5 دقائق", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = state.settings.intervalMinutes == 1,
                onClick = { showAdvancedWarning = true },
            )
            Text("كل دقيقة (متقدم)", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = WaTheme.spacing.sm))
        }
        if (state.settings.intervalMinutes == 1) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            WaInlineMessage(
                text = "يستخدم وضع الدقيقة AlarmManager بدون خدمة دائمة. يعمل بدقة عند السماح بالتنبيهات الدقيقة، وقد يتأخر في الخلفية بسبب Doze أو قيود الجهاز.",
                isError = false,
            )
        }
    }

    if (showAdvancedWarning) {
        AlertDialog(
            onDismissRequest = { showAdvancedWarning = false },
            title = { Text("تنبيه: وضع الدقيقة") },
            text = { Text("الفاصل دقيقة واحدة مخصّص للاختبار أو الجلسات القصيرة التي تبدأها بنفسك. التوصيل الدقيق غير مضمون على كل جهاز بسبب قيود Android/Doze.") },
            confirmButton = {
                TextButton(onClick = { showAdvancedWarning = false; viewModel.setIntervalMinutes(1) }) {
                    Text("فهمت")
                }
            },
            dismissButton = { TextButton(onClick = { showAdvancedWarning = false }) { Text("إلغاء") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
private fun QuietHoursCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    val enabled = state.settings.quietHoursStart != null && state.settings.quietHoursEnd != null
    var startPicker by remember { mutableStateOf(false) }
    var endPicker by remember { mutableStateOf(false) }

    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionHeader("ساعات الهدوء")
                Text(
                    if (enabled) "من ${formatMinute(state.settings.quietHoursStart ?: 0)} إلى ${formatMinute(state.settings.quietHoursEnd ?: 0)}"
                    else "لا توجد ساعات هدوء",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    if (on) viewModel.setQuietHours(23 * 60, 7 * 60)
                    else viewModel.setQuietHours(null, null)
                },
            )
        }
        if (enabled) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedButton(onClick = { startPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("من ${formatMinute(state.settings.quietHoursStart ?: 0)}")
                }
                OutlinedButton(onClick = { endPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("إلى ${formatMinute(state.settings.quietHoursEnd ?: 0)}")
                }
            }
        }
    }

    if (startPicker) {
        WaTimePickerDialog(
            title = "بداية الهدوء",
            initialMinute = state.settings.quietHoursStart ?: 23 * 60,
            use24h = true,
            onConfirm = { viewModel.setQuietHours(it, state.settings.quietHoursEnd) },
            onDismiss = { startPicker = false },
        )
    }
    if (endPicker) {
        WaTimePickerDialog(
            title = "نهاية الهدوء",
            initialMinute = state.settings.quietHoursEnd ?: 7 * 60,
            use24h = true,
            onConfirm = { viewModel.setQuietHours(state.settings.quietHoursStart, it) },
            onDismiss = { endPicker = false },
        )
    }
}

@Composable
private fun ActiveHoursCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    val enabled = state.settings.activeHoursStart != null && state.settings.activeHoursEnd != null
    var startPicker by remember { mutableStateOf(false) }
    var endPicker by remember { mutableStateOf(false) }

    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionHeader("ساعات النشاط")
                Text(
                    if (enabled) "من ${formatMinute(state.settings.activeHoursStart ?: 0)} إلى ${formatMinute(state.settings.activeHoursEnd ?: 0)}"
                    else "طوال اليوم",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    if (on) viewModel.setActiveHours(8 * 60, 22 * 60)
                    else viewModel.setActiveHours(null, null)
                },
            )
        }
        if (enabled) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedButton(onClick = { startPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("من ${formatMinute(state.settings.activeHoursStart ?: 0)}")
                }
                OutlinedButton(onClick = { endPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("إلى ${formatMinute(state.settings.activeHoursEnd ?: 0)}")
                }
            }
        }
    }

    if (startPicker) {
        WaTimePickerDialog(
            title = "بداية النشاط",
            initialMinute = state.settings.activeHoursStart ?: 8 * 60,
            use24h = true,
            onConfirm = { viewModel.setActiveHours(it, state.settings.activeHoursEnd) },
            onDismiss = { startPicker = false },
        )
    }
    if (endPicker) {
        WaTimePickerDialog(
            title = "نهاية النشاط",
            initialMinute = state.settings.activeHoursEnd ?: 22 * 60,
            use24h = true,
            onConfirm = { viewModel.setActiveHours(state.settings.activeHoursStart, it) },
            onDismiss = { endPicker = false },
        )
    }
}

@Composable
private fun DailyCapCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    val unlimited = state.settings.dailyMax <= 0
    WaCard {
        SectionHeader("الحد اليومي")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "بلا حد يومي — الفاصل الزمني المختار يحدد الإيقاع",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = unlimited,
                onCheckedChange = { on -> viewModel.setDailyMax(if (on) 0 else DEFAULT_USER_CAP) },
            )
        }
        if (!unlimited) {
            Text(
                "أقصى عدد تذكيرات في اليوم: ${WaDates.formatNumber(state.settings.dailyMax.toLong())}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = state.settings.dailyMax.coerceIn(10, MAX_USER_CAP).toFloat(),
                onValueChange = { viewModel.setDailyMax((it / 10f).roundToInt() * 10) },
                valueRange = 10f..MAX_USER_CAP.toFloat(),
            )
        }
    }
}

private const val DEFAULT_USER_CAP = 100
private const val MAX_USER_CAP = 1000

@Composable
private fun PauseCard(state: ReminderUiState, viewModel: ReminderViewModel) {
    WaCard {
        SectionHeader("إيقاف مؤقت")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        if (state.isPaused) {
            Text("التذكيرات متوقفة مؤقتًا.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(WaTheme.spacing.sm))
            WaPrimaryButton(text = "استئناف", onClick = { viewModel.resume() }, modifier = Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                WaSecondaryButton(text = "ساعة", onClick = { viewModel.pauseFor(1) }, modifier = Modifier.weight(1f))
                WaSecondaryButton(text = "3 ساعات", onClick = { viewModel.pauseFor(3) }, modifier = Modifier.weight(1f))
                WaSecondaryButton(text = "حتى الغد", onClick = { viewModel.stopForToday() }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PreviewCard(viewModel: ReminderViewModel, onOpenSentenceLibrary: () -> Unit) {
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshStatus()
        if (granted) viewModel.testPreview()
    }

    WaCard {
        SectionHeader("معاينة")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text(
            "أرسل الآن المنشور التالي الذي سيُختار لترى كيف يظهر. لا يُحتسب ضمن الحد اليومي ولا يُسجَّل كتذكير مُرسَل. " +
                "التذكيرات العامة في هذا الإصدار من المنشورات المنشورة فقط.",
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        WaPrimaryButton(
            text = "إرسال معاينة",
            onClick = {
                if (viewModel.hasNotificationPermission()) {
                    viewModel.testPreview()
                } else {
                    permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        WaSecondaryButton(text = "مكتبة الجمل (للقراءة فقط — لا تُرسل كإشعارات)", onClick = onOpenSentenceLibrary, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun HonestNotesCard() {
    WaCard {
        SectionHeader("ملاحظات")
        Text(
            "التذكيرات العامة منشورات من منصة المحتوى فقط؛ تذكيرات الصلاة والأذكار منفصلة. " +
                "Android لا يضمن توصيل التذكير بالدقيقة على كل جهاز بسبب Doze والمصنّعين؛ " +
                "نستخدم AlarmManager مع fallback غير دقيق عند الحاجة.",
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Start,
        )
    }
}
