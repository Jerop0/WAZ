package com.wadhakkir.feature.fasting.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.data.FastingSource
import com.wadhakkir.feature.fasting.domain.FastingMark
import com.wadhakkir.feature.fasting.domain.whyAr
import java.time.DayOfWeek
import java.time.LocalDate

private val WEEK = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
private fun n(v: Int) = WaDates.formatNumber(v.toLong())

/** The ground, the ring and the letters of a day. */
private data class Look(val ground: Color, val ring: Color, val text: Color)

@Composable
private fun lookOf(mark: FastingMark): Look {
    val c = WaTheme.colors
    return when (mark) {
        FastingMark.WHITE, FastingMark.SEASON -> Look(c.accent, Color.Transparent, c.onAccent)
        FastingMark.WEEKLY -> Look(c.soft, Color.Transparent, c.accent)
        FastingMark.SHAWWAL -> Look(Color.Transparent, c.accent, c.textPrimary)
        FastingMark.RAMADAN -> Look(c.soft, c.accent, c.accent)
        FastingMark.FORBIDDEN -> Look(Color.Transparent, c.error, c.error)
        FastingMark.NONE -> Look(Color.Transparent, Color.Transparent, c.textPrimary)
    }
}

/** A Hijri month with the small day of ours below each, and the days of fasting marked by themselves. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingMonthCard(state: FastingMonthState, onStep: (Int) -> Unit, onChoose: (LocalDate) -> Unit) = WaCard(Modifier.testTag("fasting_month")) {
    val month = state.month
    Row(verticalAlignment = Alignment.CenterVertically) {
        // In a right-to-left month the previous one is on the right.
        IconButton(onClick = { onStep(-1) }) { Icon(WaIcons.Back, "الشهر السابق", tint = WaTheme.colors.textSecondary, modifier = Modifier.size(23.dp)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${month.monthNameAr} ${WaDates.formatYear(month.year)}", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.testTag("fasting_month_name"))
            Text(
                listOf(month.days.first(), month.days.last()).map { "${WaDates.formatMonthYear(it.gregorian)}" }.distinct().joinToString(" – "),
                style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
            )
        }
        IconButton(onClick = { onStep(1) }) { Icon(WaIcons.Forward, "الشهر التالي", tint = WaTheme.colors.textSecondary, modifier = Modifier.size(23.dp)) }
    }
    LimitedTextSize(1.1f) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                WEEK.forEach { Text(WaDates.weekdayShortAr(it), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
            }
            val lead = WEEK.indexOf(month.firstWeekday)
            val cells = List<Int?>(lead) { null } + month.days.indices
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { i -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { week.getOrNull(i)?.let { DayOfMonth(state, it, onChoose) } } }
                }
            }
        }
    }
    val marks = state.days.map { FastingMark.of(it) }.distinct().filter { it != FastingMark.NONE }.sorted()
    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = WaTheme.colors.border)
    FlowRow(Modifier.testTag("fasting_legend"), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        marks.forEach { m -> lookOf(m).let { Legend(it.ground, if (it.ring == Color.Transparent) WaTheme.colors.accent else it.ring, m.labelAr) } }
        if (month.days.any { it.isToday }) Legend(Color.Transparent, WaTheme.colors.sun, "اليوم")
    }
}

@Composable
private fun Legend(ground: Color, ring: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(16.dp).clip(CircleShape).background(ground).border(1.5.dp, ring, CircleShape))
    Text(label, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textPrimary)
}

@Composable
private fun DayOfMonth(state: FastingMonthState, i: Int, onChoose: (LocalDate) -> Unit) {
    val cell = state.month.days[i]
    val day = state.days[i]
    val mark = FastingMark.of(day)
    val look = lookOf(mark)
    val isChosen = state.chosen?.date == day.date
    val intended = day.date.toEpochDay() in state.answers.intended
    val ring = if (cell.isToday) WaTheme.colors.sun else if (isChosen) WaTheme.colors.textPrimary else look.ring
    val words = "${n(cell.hijriDay)} ${state.month.monthNameAr}، ${WaDates.weekdayFullAr(day.date.dayOfWeek)}. ${day.whyAr()}" + (if (cell.isToday) " اليوم." else "") + if (intended) " نويت صيامه." else ""
    val choose = { onChoose(day.date) }
    Column(
        Modifier.size(width = 44.dp, height = 48.dp).clip(CircleShape).background(look.ground).border(if (cell.isToday || isChosen) 2.dp else 1.dp, ring, CircleShape).clickable(onClick = choose)
            .testTag("fasting_day_${cell.hijriDay}").clearAndSetSemantics { contentDescription = words; role = Role.Button; selected = isChosen; onClick { choose(); true } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        // Not by colour alone: a day that is not fasted is struck through, and a day that was intended has a tick.
        Text(n(cell.hijriDay), style = MaterialTheme.typography.bodyLarge, color = look.text, textDecoration = if (mark == FastingMark.FORBIDDEN) TextDecoration.LineThrough else null, maxLines = 1)
        Text((if (intended) "✓ " else "") + n(day.date.dayOfMonth), style = MaterialTheme.typography.labelSmall, color = if (mark == FastingMark.NONE) WaTheme.colors.textSecondary else look.text, maxLines = 1, softWrap = false)
    }
}

/** Why the chosen day is marked, with its narration, and what can be done for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingDayCard(state: FastingMonthState, source: FastingSource?, onIntend: (LocalDate, Boolean) -> Unit, onRemind: (LocalDate, Boolean) -> Unit) {
    val day = state.chosen ?: return
    val at = day.date.toEpochDay()
    val hijri = state.month.days.first { it.gregorian == day.date }.hijriDay
    WaCard(Modifier.testTag("fasting_chosen"), label = "${WaDates.weekdayFullAr(day.date.dayOfWeek)} ${n(hijri)} ${state.month.monthNameAr}", aside = WaDates.relativeEpochDayLabel(at, state.today)) {
        Text(day.whyAr(), style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp).testTag("fasting_why"))
        source?.let { WaHint("«${it.quoteAr}» ${WaDates.textDigits(it.citationAr)}", Modifier.padding(top = 6.dp)) }
        if (day.noFast != null || at < state.today) return@WaCard
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val intended = at in state.answers.intended
            if (intended) WaSecondaryButton("✓ نويت صيامه", { onIntend(day.date, false) }, Modifier.heightIn(min = 48.dp).testTag("fasting_intend"))
            else WaPrimaryButton("ناوي أصوم", { onIntend(day.date, true) }, Modifier.heightIn(min = 48.dp).testTag("fasting_intend"))
            if (day.suggested && at > state.today && !intended) {
                val on = at in state.answers.reminded
                WaSecondaryButton(if (on) "✓ سنذكّرك مساء قبلها" else "ذكّرني مساء قبلها", { onRemind(day.date, !on) }, Modifier.heightIn(min = 48.dp).testTag("fasting_remind"))
            }
        }
    }
}
