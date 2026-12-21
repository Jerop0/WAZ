@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private fun formatMinute(minute: Int?): String =
    if (minute == null) "—" else String.format(java.util.Locale("ar"), "%02d:%02d", minute / 60, minute % 60)

data class PrayerTrackerState(
    val today: Long = WaDates.todayEpochDay(),
    val row: PrayerTimeEntity? = null,
    val location: PrayerLocation = PrayerLocation(),
)

class PrayerTrackerViewModel(
    private val repository: PrayerRepository,
    private val cityRepository: CityRepository,
    private val locationPrefs: PrayerLocationPrefs,
    private val reminderScheduler: PrayerReminderScheduler,
    private val adhanScheduler: com.wadhakkir.feature.prayer.data.AdhanScheduler,
    private val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler,
) : ViewModel() {

    private val today = WaDates.todayEpochDay()
    val cities: List<City> get() = cityRepository.all()

    val state: StateFlow<PrayerTrackerState> = combine(
        repository.observeToday(today),
        locationPrefs.location,
    ) { row, loc -> PrayerTrackerState(today, row, loc) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerTrackerState())

    init { recalc() }

    private fun tzHours(): Double {
        val zone = ZoneId.systemDefault()
        return zone.rules.getOffset(LocalDate.ofEpochDay(today).atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
    }

    private fun recalc() {
        viewModelScope.launch {
            val loc = locationPrefs.location.first()
            if (loc.isConfigured) repository.autofillTimes(today, loc, tzHours())
        }
    }

    private suspend fun refreshAlarms() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        reminderScheduler.scheduleNext()
        com.wadhakkir.feature.azkar.data.AdhkarDependencies.scheduler?.scheduleNext()
        adhanScheduler.scheduleNext()
        fastingScheduler.scheduleNext()
    }

    fun selectCity(city: City) = saveCity(city, false)

    fun selectDeviceFix(city: City) = saveCity(city, true)

    private fun saveCity(city: City, fromDevice: Boolean) {
        viewModelScope.launch {
            locationPrefs.setCity(city, fromDevice)
            repository.autofillTimes(today, locationPrefs.location.first(), tzHours())
            refreshAlarms()
        }
    }

    fun setMethod(method: CalculationMethod) {
        viewModelScope.launch { locationPrefs.setMethod(method); recalc(); refreshAlarms() }
    }

    fun setAsrHanafi(hanafi: Boolean) {
        viewModelScope.launch { locationPrefs.setAsrHanafi(hanafi); recalc(); refreshAlarms() }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch { locationPrefs.setRemindersEnabled(enabled); reminderScheduler.scheduleNext() }
    }

    fun setAdvanceMinutes(minutes: Int) {
        viewModelScope.launch { locationPrefs.setAdvanceMinutes(minutes); reminderScheduler.scheduleNext() }
    }

    fun setDone(name: PrayerName, done: Boolean) {
        viewModelScope.launch { repository.setDone(today, name, done) }
    }
}

@Composable
fun PrayerTrackerScreen(viewModel: PrayerTrackerViewModel, onBack: () -> Unit, onOpenLearning: () -> Unit = {}, onOpenAdhan: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCityPicker by remember { mutableStateOf(false) }

    WaScreen(title = "الصلاة", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "location") { LocationCard(state.location, onPickCity = { showCityPicker = true }, onLocated = viewModel::selectDeviceFix) }
            if (state.location.isConfigured) {
                item(key = "times") { TimesCard(state.row, viewModel) }
                item(key = "sunrise-night") { SunriseNightCard(state) }
                item(key = "method") { MethodCard(state.location, viewModel) }
                item(key = "reminders") { RemindersCard(state.location, viewModel) }
                item(key = "adhan") {
                    WaCard(modifier = Modifier.clickable(onClick = onOpenAdhan)) {
                        SectionHeader("الأذان عند دخول الوقت")
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(
                            "اختر الصلوات والصوت. متوقف حتى تفعّله.",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                        )
                    }
                }
            }
            item(key = "learning") {
                WaCard(modifier = Modifier.clickable(onClick = onOpenLearning)) {
                    SectionHeader("تعلّم أحكام الصلاة")
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "شروط الصلاة، أركانها، واجباتها، وسننها — مع ذكر المصدر والمذهب.",
                        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }

    if (showCityPicker) {
        CityPickerDialog(
            cities = viewModel.cities,
            onPick = { viewModel.selectCity(it); showCityPicker = false },
            onDismiss = { showCityPicker = false },
        )
    }
}

@Composable
private fun LocationCard(location: PrayerLocation, onPickCity: () -> Unit, onLocated: (City) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = android.Manifest.permission.ACCESS_COARSE_LOCATION
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<androidx.core.os.CancellationSignal?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { request?.cancel() }
    }
    fun locate() {
        problem = false
        val manager = context.getSystemService(android.location.LocationManager::class.java)
        if (manager == null || context.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            problem = true
            return
        }
        val signal = androidx.core.os.CancellationSignal()
        request = signal
        busy = true
        runCatching {
            val provider = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
                .first { manager.isProviderEnabled(it) }
            androidx.core.location.LocationManagerCompat.getCurrentLocation(
                manager, provider, signal, androidx.core.content.ContextCompat.getMainExecutor(context),
            ) { point ->
                if (!signal.isCanceled) {
                    busy = false
                    problem = point == null
                    if (point != null) onLocated(City("موقعي التقريبي", "توقيت الجهاز", point.latitude, point.longitude))
                }
            }
        }.onFailure { busy = false; problem = true }
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) locate() else problem = true }
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(WaTheme.spacing.sm))
            Column(Modifier.weight(1f)) {
                SectionHeader("المدينة")
                Text(
                    if (location.isConfigured) "${location.cityAr}، ${location.countryAr}" else "اختر مدينتك أو حدّد موقعك لحساب المواقيت",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        WaPrimaryButton(text = if (location.isConfigured) "تغيير المدينة" else "اختيار المدينة", onClick = { request?.cancel(); busy = false; onPickCity() }, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = {
            if (context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) locate()
            else launcher.launch(permission)
        }, enabled = !busy) { Text(if (busy) "جارٍ تحديد الموقع…" else "استخدام موقعي التقريبي مرة واحدة") }
        Text("يُقرأ موقعك التقريبي مرة واحدة عند الضغط فقط، ويُحفظ على جهازك لحساب المواقيت ولا يُرسل إلى أي خادم. يمكنك اختيار المدينة بدلًا منه، وسحب الإذن من إعدادات النظام. حدّثه عند السفر.", style = MaterialTheme.typography.bodySmall)
        if (problem) Text("تعذّر تحديد الموقع. اختر مدينتك أو فعّل الموقع وحاول مجددًا.")
    }
}

@Composable
private fun SunriseNightCard(state: PrayerTrackerState) {
    val loc = state.location
    val lat = loc.lat ?: return
    val lon = loc.lon ?: return
    val zone = ZoneId.systemDefault()
    val date = LocalDate.ofEpochDay(state.today)
    fun offset(day: LocalDate) = day.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
    val sunrise = PrayerTimes.sunrise(date, lat, lon, offset(date))
    val tomorrow = date.plusDays(1)
    val next = PrayerTimes.compute(tomorrow, lat, lon, offset(tomorrow), loc.calcMethod, loc.asrMethod)
    val sunset = state.row?.minuteOf(PrayerName.MAGHRIB)
    val isha = state.row?.minuteOf(PrayerName.ISHA)
    val dawn = next[PrayerName.FAJR]
    val night = if (sunset != null && isha != null && dawn != null) {
        PrayerTimes.night(date, zone, sunset, isha, dawn)
    } else null
    WaCard {
        SectionHeader("الشروق وقيام الليلة المقبلة")
        Text("الشروق اليوم  " + formatMinute(sunrise), style = MaterialTheme.typography.bodyLarge)
        if (night != null) {
            Text("القيام بعد صلاة العشاء (" + formatMinute(night.isha) + ") إلى فجر الغد (" + formatMinute(night.dawn) + ")")
            Text("بداية الثلث الأخير  " + formatMinute(night.lastThird), color = MaterialTheme.colorScheme.primary)
        } else {
            Text("توقيت القيام غير متاح.")
        }
    }
}

@Composable
private fun TimesCard(row: PrayerTimeEntity?, viewModel: PrayerTrackerViewModel) {
    WaCard {
        SectionHeader("مواقيت اليوم")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        PrayerName.entries.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            val minute = row?.minuteOf(p)
            val done = row?.isDone(p) == true
            Row(
                Modifier.fillMaxWidth().clickable { viewModel.setDone(p, !done) }.padding(vertical = WaTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (done) "تمت" else "لم تتم",
                    tint = if (done) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.size(WaTheme.spacing.sm))
                Text(p.labelAr, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), color = WaTheme.colors.textPrimary)
                Text(formatMinute(minute), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun MethodCard(location: PrayerLocation, viewModel: PrayerTrackerViewModel) {
    WaCard {
        SectionHeader("طريقة الحساب")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        CalculationMethod.entries.filter { it != CalculationMethod.CUSTOM }.forEach { m ->
            Row(
                Modifier.fillMaxWidth().clickable { viewModel.setMethod(m) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (location.calcMethod == m) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (location.calcMethod == m) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.size(WaTheme.spacing.sm))
                Text(methodLabel(m), style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            }
        }
        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("مذهب العصر: الحنفي", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), color = WaTheme.colors.textPrimary)
            Switch(checked = location.asrHanafi, onCheckedChange = { viewModel.setAsrHanafi(it) })
        }
    }
}

@Composable
private fun RemindersCard(location: PrayerLocation, viewModel: PrayerTrackerViewModel) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionHeader("تذكيرات الصلاة")
                Text(
                    "نية قبل الصلاة، وأذكار بعد دخول الوقت بعشرين دقيقة، وورد بعد الفجر.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
            }
            Switch(checked = location.remindersEnabled, onCheckedChange = { viewModel.setRemindersEnabled(it) })
        }
        if (location.remindersEnabled) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text("قبل الوقت بـ ${WaDates.formatNumber(location.advanceMinutes.toLong())} دقيقة", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(WaTheme.spacing.sm)) {
                com.wadhakkir.feature.worship.domain.WorshipTimes.PREPARATION_OPTIONS.forEach { option ->
                    androidx.compose.material3.FilterChip(
                        selected = location.advanceMinutes == option,
                        onClick = { viewModel.setAdvanceMinutes(option) },
                        label = { Text("${WaDates.formatNumber(option.toLong())} د") },
                    )
                }
            }
            Text(
                "قد يؤخّر Android/المصنّع التنبيه قليلًا بسبب وضع توفير الطاقة.",
                style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun CityPickerDialog(cities: List<City>, onPick: (City) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) { if (query.isBlank()) cities else cities.filter { it.nameAr.contains(query) || it.countryAr.contains(query) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
        title = { Text("اختر المدينة") },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("بحث") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(WaTheme.spacing.sm))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(filtered, key = { it.displayAr }) { c ->
                        Text(
                            c.displayAr,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = WaTheme.spacing.sm),
                            style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
                        )
                        HorizontalDivider(color = WaTheme.colors.border)
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

private fun methodLabel(m: CalculationMethod): String = when (m) {
    CalculationMethod.MWL -> "رابطة العالم الإسلامي"
    CalculationMethod.ISNA -> "أمريكا الشمالية (ISNA)"
    CalculationMethod.EGYPT -> "الهيئة المصرية"
    CalculationMethod.MAKKAH -> "أم القرى (مكة)"
    CalculationMethod.KARACHI -> "كراتشي"
    CalculationMethod.TEHRAN -> "طهران"
    CalculationMethod.JAFARI -> "الجعفري"
    CalculationMethod.CUSTOM -> "مخصّص"
}
