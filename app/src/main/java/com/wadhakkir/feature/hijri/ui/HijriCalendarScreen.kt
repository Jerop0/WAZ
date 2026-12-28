package com.wadhakkir.feature.hijri.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.HijriDate
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.HijriDay
import com.wadhakkir.core.time.HijriMonth
import com.wadhakkir.core.time.WaDates
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Column order for the week — Arabic calendars start on Saturday; Friday is last. */
private val weekOrder = listOf(
    DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
)

/** Index of a weekday within [weekOrder] (Saturday = 0 … Friday = 6). */
private fun DayOfWeek.columnIndex(): Int = (value + 1) % 7

data class HijriCalendarState(
    val month: HijriMonth,
    val today: HijriDate,
    val adjustment: Int,
)

class HijriCalendarViewModel(
    settings: Flow<AppSettings>,
) : ViewModel() {

    private val initial = HijriDates.from(LocalDate.now(), 0)
    private val viewed = MutableStateFlow(initial.year to initial.month)

    val state: StateFlow<HijriCalendarState> = combine(viewed, settings) { (year, month), s ->
        HijriCalendarState(
            month = HijriDates.month(year, month, s.hijriAdjustment),
            today = HijriDates.from(LocalDate.now(), s.hijriAdjustment),
            adjustment = s.hijriAdjustment,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        HijriCalendarState(
            month = HijriDates.month(initial.year, initial.month, 0),
            today = initial,
            adjustment = 0,
        ),
    )

    fun nextMonth() {
        viewed.value = HijriDates.nextMonth(viewed.value.first, viewed.value.second)
    }

    fun previousMonth() {
        viewed.value = HijriDates.previousMonth(viewed.value.first, viewed.value.second)
    }

    fun goToToday() {
        val t = HijriDates.from(LocalDate.now(), 0)
        viewed.value = t.year to t.month
    }
}

@Composable
fun HijriCalendarScreen(viewModel: HijriCalendarViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WaScreen(
        title = "التقويم الهجري",
        onBack = onBack,
        actions = {
            WaTextAction("اليوم", viewModel::goToToday, Modifier.padding(horizontal = 12.dp))
        },
    ) { padding ->
        WaCards(padding) {
            TodayBanner(state.today)
            WaCard {
                MonthHeader(month = state.month, onPrevious = viewModel::previousMonth, onNext = viewModel::nextMonth)
                MonthGrid(state.month)
            }
            ConventionNote(state.adjustment)
        }
    }
}

@Composable
private fun TodayBanner(today: HijriDate) {
    WaCard(label = "اليوم") {
        Text(
            today.formattedAr,
            style = MaterialTheme.typography.headlineSmall,
            color = WaTheme.colors.textPrimary,
        )
        Text(
            WaDates.formatFullDate(
                today.gregorian.atStartOfDay(WaDates.systemZone()).toInstant().toEpochMilli(),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun MonthHeader(month: HijriMonth, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // In a right-to-left month the previous one is on the right.
        IconButton(onClick = onPrevious) {
            Icon(WaIcons.Back, contentDescription = "الشهر السابق", tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(month.monthNameAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
            Text(
                "${WaDates.formatYear(month.year)} هـ",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textSecondary,
            )
        }
        IconButton(onClick = onNext) {
            Icon(WaIcons.Forward, contentDescription = "الشهر التالي", tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
        }
    }
}

@Composable
private fun MonthGrid(month: HijriMonth) {
    LimitedTextSize(1.15f) { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Weekday headers.
        Row(Modifier.fillMaxWidth()) {
            weekOrder.forEach { dow ->
                Text(
                    WaDates.weekdayShortAr(dow),
                    modifier = Modifier.weight(1f).padding(vertical = WaTheme.spacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dow == DayOfWeek.FRIDAY) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Pad the month into aligned weeks of 7.
        val leading = month.firstWeekday.columnIndex()
        val cells = buildList<HijriDay?> {
            repeat(leading) { add(null) }
            addAll(month.days)
            while (size % 7 != 0) add(null)
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day -> Box(Modifier.weight(1f)) { if (day != null) DayCell(day) } }
            }
        }
    } }
}

@Composable
private fun DayCell(day: HijriDay) {
    val bg = if (day.isToday) MaterialTheme.colorScheme.primary else Color.Transparent
    val hijriColor = when {
        day.isToday -> MaterialTheme.colorScheme.onPrimary
        day.isFriday -> WaTheme.colors.accent
        else -> WaTheme.colors.textPrimary
    }
    val gregColor = if (day.isToday) MaterialTheme.colorScheme.onPrimary else WaTheme.colors.textSecondary
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).padding(2.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                WaDates.formatNumber(day.hijriDay.toLong()),
                style = MaterialTheme.typography.bodyLarge,
                color = hijriColor,
            )
            Text(
                WaDates.formatNumber(day.gregorian.dayOfMonth.toLong()),
                style = MaterialTheme.typography.labelSmall,
                color = gregColor,
            )
        }
    }
}

@Composable
private fun ConventionNote(adjustment: Int) {
    val adjText = when {
        adjustment > 0 -> "التعديل الحالي: زيادة ${WaDates.daysPhrase(adjustment.toLong())}."
        adjustment < 0 -> "التعديل الحالي: نقص ${WaDates.daysPhrase((-adjustment).toLong())}."
        else -> "لا يوجد تعديل."
    }
    WaCard(label = "عن الحساب") {
        Text(
            "يُحسب التاريخ وفق تقويم أم القرى محليًّا على جهازك دون إنترنت. " +
                "قد يختلف إعلان رؤية الهلال محليًّا بيوم؛ يمكنك ضبط ذلك من الإعدادات. $adjText",
            style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp),
        )
    }
}
