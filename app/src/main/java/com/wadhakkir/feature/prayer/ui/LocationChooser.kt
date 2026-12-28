package com.wadhakkir.feature.prayer.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.ButtonShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.SettingsLauncher
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.DeviceLocation
import com.wadhakkir.feature.prayer.data.LocationProblem
import com.wadhakkir.feature.prayer.data.PrayerLocation
import kotlinx.coroutines.launch

/** Shown before the user types, so the most common choice is one tap away. */
private val FIRST_CITIES = listOf("القاهرة", "الإسكندرية", "الجيزة", "المنصورة")
private const val EGYPT = "مصر"

/**
 * The place prayer times are calculated for: one approximate fix of the phone, only when the user asks, or a search in the
 * bundled cities without any permission. Used by the first opening and by the prayer page.
 */
@Composable
fun LocationChooser(location: PrayerLocation, cities: List<City>, onPick: (City) -> Unit, onDevice: (City) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        DeviceFix(location, cities, onDevice)
        Spacer(Modifier.height(12.dp))
        CitySearch(location, cities, onPick)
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
    OutlinedButton(
        onClick = { if (DeviceLocation.allowed(context)) locate() else launcher.launch(DeviceLocation.PERMISSION) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("location_auto"),
        shape = ButtonShape, border = BorderStroke(1.dp, WaTheme.colors.accent),
    ) {
        Icon(WaIcons.Pin, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            when {
                busy -> "جارٍ تحديد الموقع…"
                location.fromDevice -> "حدّث موقعي"
                else -> "حدّد مدينتي تلقائيًا"
            },
            style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent,
        )
    }
    problem?.let { why ->
        Text(
            when (why) {
                LocationProblem.DENIED -> "لم يُسمح بالموقع. اسمح به من إعدادات التطبيق، أو اختر مدينتك من القائمة."
                LocationProblem.OFF -> "الموقع متوقف في هاتفك. شغّل الموقع و«دقة الموقع»، ثم ارجع إلى هنا."
                LocationProblem.NO_FIX -> "لم يصل الموقع بعد. تأكد من الإنترنت أو اقترب من نافذة وحاول مجددًا، أو اختر مدينتك من القائمة."
            },
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.error, modifier = Modifier.padding(top = 8.dp),
        )
        if (why == LocationProblem.DENIED) {
            WaTextAction("فتح إعدادات التطبيق", { BackgroundRestrictions.openAppDetailsSettings(context) })
        } else {
            WaTextAction("فتح إعدادات الموقع", { SettingsLauncher.start(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
        }
    }
}

@Composable
private fun CitySearch(location: PrayerLocation, cities: List<City>, onPick: (City) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(query, cities, location.cityAr) {
        if (query.isNotBlank()) Cities.search(cities, query).take(20)
        else {
            val chosen = cities.firstOrNull { it.nameAr == location.cityAr && it.countryAr == location.countryAr }
            val first = FIRST_CITIES.mapNotNull { name -> cities.firstOrNull { it.nameAr == name && it.countryAr == EGYPT } }
            (listOfNotNull(chosen) + first).distinct()
        }
    }
    WaSearchField(query, "ابحث عن مدينتك", { query = it }, Modifier.testTag("city_search_box"))
    if (found.isEmpty() && query.isNotBlank()) {
        WaHint("لم نجد هذه المدينة. اختر أقرب مدينة إليك.", Modifier.padding(top = 12.dp))
    }
    if (found.isEmpty()) return
    WaRows(Modifier.padding(top = 12.dp).selectableGroup()) {
        found.forEach { city ->
            val on = city.nameAr == location.cityAr && city.countryAr == location.countryAr
            Row(
                Modifier.fillMaxWidth().selectable(selected = on, role = Role.RadioButton) { onPick(city) }.heightIn(min = 52.dp).padding(vertical = 6.dp).testTag("city_${city.nameAr}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(city.nameAr, style = MaterialTheme.typography.bodyLarge, color = if (on) WaTheme.colors.accent else WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                if (query.isNotBlank()) Text(city.countryAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                if (on) Icon(WaIcons.Check, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.padding(start = 12.dp).size(22.dp))
            }
        }
    }
}
