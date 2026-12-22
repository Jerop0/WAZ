package com.wadhakkir.feature.prayer.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.PrayerLocation

private const val COARSE = Manifest.permission.ACCESS_COARSE_LOCATION

private fun allowed(context: Context) = context.checkSelfPermission(COARSE) == PackageManager.PERMISSION_GRANTED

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
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(Unit) { onDispose { request?.cancel() } }

    fun locate() {
        problem = false
        val manager = context.getSystemService(LocationManager::class.java)
        if (manager == null || !allowed(context)) {
            problem = true
            return
        }
        val signal = CancellationSignal()
        request = signal
        busy = true
        runCatching {
            val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).first { manager.isProviderEnabled(it) }
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) { point ->
                if (!signal.isCanceled) {
                    busy = false
                    problem = point == null
                    if (point != null) onDevice(Cities.fromFix(cities, point.latitude, point.longitude))
                }
            }
        }.onFailure { busy = false; problem = true }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else problem = true
    }
    WaPrimaryButton(
        text = when {
            busy -> "جارٍ تحديد الموقع…"
            location.fromDevice -> "تحديث موقعي"
            else -> "تحديد موقعي تلقائيًا"
        },
        onClick = { if (!busy) { if (allowed(context)) locate() else launcher.launch(COARSE) } },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(WaTheme.spacing.xs))
    Text(
        "يُقرأ موقعك التقريبي مرة واحدة عند الضغط، ويبقى على جهازك ولا يُرسل إلى أي خادم. حدّثه عند السفر.",
        style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
    )
    if (problem) {
        Text("تعذّر تحديد الموقع. فعّل الموقع في هاتفك وحاول مجددًا، أو اختر «يدوي».",
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.warning)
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
