package com.wadhakkir.feature.prayer.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.SettingsLauncher
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.DeviceLocation
import com.wadhakkir.feature.prayer.data.LocationProblem
import com.wadhakkir.feature.prayer.data.PrayerLocation
import kotlinx.coroutines.launch

/**
 * The place prayer times are calculated for: automatic (one approximate device fix, only when the user
 * asks) or manual (search the bundled cities, no permission). Used by the setup and by the prayer screen.
 */
@Composable
fun LocationChooser(location: PrayerLocation, cities: List<City>, onPick: (City) -> Unit, onDevice: (City) -> Unit) {
    var automatic by rememberSaveable(location.fromDevice) { mutableStateOf(location.fromDevice || !location.isConfigured) }
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(WaTheme.spacing.sm))
            Column(Modifier.weight(1f)) {
                SectionHeader("الموقع")
                Text(
                    if (location.isConfigured) "${location.cityAr}، ${location.countryAr}" + (if (location.fromDevice) " (تلقائي)" else "")
                    else "حدّد موقعك لحساب مواقيت الصلاة.",
                    style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            FilterChip(selected = automatic, onClick = { automatic = true }, label = { Text("تلقائي") }, modifier = Modifier.testTag("location_auto"))
            FilterChip(selected = !automatic, onClick = { automatic = false }, label = { Text("يدوي") }, modifier = Modifier.testTag("location_manual"))
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        if (automatic) DeviceFix(location, cities, onDevice) else CitySearch(cities, onPick)
    }
}

@Composable
private fun DeviceFix(location: PrayerLocation, cities: List<City>, onDevice: (City) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<LocationProblem?>(null) }

    fun locate() {
        if (busy) return
        problem = when {
            !DeviceLocation.allowed(context) -> LocationProblem.DENIED
            !DeviceLocation.isOn(context) -> LocationProblem.OFF
            else -> null
        }
        if (problem != null) return
        busy = true
        scope.launch {
            try {
                val fix = DeviceLocation.read(context)
                if (fix == null) problem = LocationProblem.NO_FIX else onDevice(Cities.fromFix(cities, fix.lat, fix.lon))
            } finally {
                busy = false
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { locate() }
    // Back from the phone's settings with the missing step done: go on without a second tap.
    LifecycleResumeEffect(problem) {
        val solved = when (problem) {
            LocationProblem.DENIED -> DeviceLocation.allowed(context)
            LocationProblem.OFF -> DeviceLocation.isOn(context)
            else -> false
        }
        if (solved) locate()
        onPauseOrDispose { }
    }
    WaPrimaryButton(
        text = when {
            busy -> "جارٍ تحديد الموقع…"
            location.fromDevice -> "تحديث موقعي"
            else -> "تحديد موقعي تلقائيًا"
        },
        onClick = { if (DeviceLocation.allowed(context)) locate() else launcher.launch(DeviceLocation.PERMISSION) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(WaTheme.spacing.xs))
    Text(
        "تُحسب المواقيت تلقائيًا من موقعك التقريبي، ونحدّثه عند فتح التطبيق. يبقى على جهازك ولا يُرسل إلى أي خادم.",
        style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
    )
    problem?.let { why ->
        Text(
            when (why) {
                LocationProblem.DENIED -> "لم يُسمح بالموقع. اسمح به من إعدادات التطبيق، أو اختر «يدوي»."
                LocationProblem.OFF -> "الموقع متوقف في هاتفك. شغّل الموقع و«دقة الموقع»، ثم ارجع إلى هنا."
                LocationProblem.NO_FIX -> "لم يصل الموقع بعد. تأكد من الإنترنت أو اقترب من نافذة وحاول مجددًا، أو اختر «يدوي»."
            },
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.warning,
        )
        if (why == LocationProblem.DENIED) {
            TextButton(onClick = { BackgroundRestrictions.openAppDetailsSettings(context) }) { Text("فتح إعدادات التطبيق") }
        } else {
            TextButton(onClick = { SettingsLauncher.start(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("فتح إعدادات الموقع") }
        }
    }
}

@Composable
private fun CitySearch(cities: List<City>, onPick: (City) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(query, cities) { Cities.search(cities, query).take(60) }
    OutlinedTextField(
        value = query, onValueChange = { query = it }, label = { Text("ابحث عن مدينتك") },
        singleLine = true, modifier = Modifier.fillMaxWidth().testTag("city_search"),
    )
    Spacer(Modifier.height(WaTheme.spacing.sm))
    if (found.isEmpty()) {
        Text("لم نجد هذه المدينة. اختر أقرب مدينة إليك أو استخدم «تلقائي».",
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
        items(found, key = { it.displayAr }) { city ->
            Text(
                city.displayAr,
                modifier = Modifier.fillMaxWidth().clickable { onPick(city) }.padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
            )
            HorizontalDivider(color = WaTheme.colors.border)
        }
    }
}
