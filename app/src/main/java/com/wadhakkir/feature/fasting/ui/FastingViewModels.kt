package com.wadhakkir.feature.fasting.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.HijriMonth
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.data.FastingReminderScheduler
import com.wadhakkir.feature.fasting.data.FastingRepository
import com.wadhakkir.feature.fasting.data.FastingSource
import com.wadhakkir.feature.fasting.domain.FastingAnswers
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.FastingDay
import com.wadhakkir.feature.fasting.domain.FastingMessages
import com.wadhakkir.feature.fasting.domain.FastingSettings
import com.wadhakkir.feature.fasting.domain.OccasionGroup
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import com.wadhakkir.feature.today.localDay
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Today card says. [askFor] is the day the user may answer about; null for a Ramadan nudge. */
data class FastingCard(val message: String, val askFor: LocalDate?, val fastingToday: Boolean, val requested: Boolean = false)

/** Picks the one fasting message of the day for Today, or none. Pure, so every case is tested. */
object FastingCardRule {
    fun card(today: FastingDay, tomorrow: FastingDay, settings: FastingSettings, answers: FastingAnswers, daysToRamadan: Long?): FastingCard? {
        val t = today.date.toEpochDay()
        val m = tomorrow.date.toEpochDay()
        return when {
            t in answers.intended && today.noFast == null ->
                FastingCard("أنت صائم اليوم إن شاء الله. ${FastingMessages.tip(t)}", null, fastingToday = true)
            answers.askDay != m && FastingCalendar.wanted(tomorrow, settings.groups).isNotEmpty() && m !in answers.intended && m !in answers.declined ->
                FastingCard(FastingMessages.eve(FastingCalendar.wanted(tomorrow, settings.groups), tomorrow.inShaban), tomorrow.date, fastingToday = false)
            answers.askDay == m && answers.askAt != null && m !in answers.declined && m !in answers.intended &&
                FastingCalendar.wanted(tomorrow, settings.groups).isNotEmpty() ->
                FastingCard("طلبت تذكيرًا بصيام الغد عند " + WaDates.digits(java.time.Instant.ofEpochMilli(answers.askAt)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0).toString()), tomorrow.date, false, true)
            m in answers.intended -> FastingCard("نويت صيام الغد. ${FastingMessages.intention(m)}", null, fastingToday = false)
            daysToRamadan != null && daysToRamadan in 1..30 && t !in answers.declined ->
                FastingCard("رمضان قرب، إيه رأيك تبدأ تدرّب نفسك من دلوقتي؟", null, fastingToday = false)
            else -> null
        }
    }
}

class FastingCardViewModel(
    private val repository: FastingRepository,
    private val scheduler: FastingReminderScheduler,
    ramadan: RamadanRepository,
) : ViewModel() {
    val card: StateFlow<FastingCard?> = combine(
        repository.prefs.settings, repository.prefs.answers, ramadan.dates, com.wadhakkir.feature.today.localDay(),
    ) { settings, answers, dates, day ->
        if (!settings.enabled && day.let { it !in answers.intended }) return@combine null
        val today = LocalDate.ofEpochDay(day)
        val start = dates.region(ramadan.regionId.value)?.seasons?.map { it.start }?.filter { !it.isBefore(today) }?.minOrNull()
        FastingCardRule.card(
            repository.dayOf(today), repository.dayOf(today.plusDays(1)), settings, answers,
            start?.let { ChronoUnit.DAYS.between(today, it) },
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun answer(date: LocalDate, intend: Boolean) = update { repository.prefs.answer(date.toEpochDay(), intend, WaDates.todayEpochDay()) }

    /** «ليس الآن» on a nudge without a day hides it for today only. */
    fun notToday() = update { repository.prefs.answer(WaDates.todayEpochDay(), false, WaDates.todayEpochDay()) }

    fun remindMe() = update {
        val date = card.value?.askFor ?: return@update
        val zone = java.time.ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val due = minOf(now + 30 * 60_000L, date.atStartOfDay(zone).toInstant().toEpochMilli() - 5_000L)
        if (due > now + 1_000L) repository.prefs.remind(date.toEpochDay(), due)
    }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            block()
            scheduler.scheduleNext()
        }
    }
}

/** One Hijri month of the fasting page. [days] stand beside the days of [month]. */
data class FastingMonthState(val month: HijriMonth, val days: List<FastingDay>, val answers: FastingAnswers, val chosen: FastingDay?, val today: Long)

class FastingGuideViewModel(
    private val repository: FastingRepository,
    private val scheduler: FastingReminderScheduler,
) : ViewModel() {
    val settings: StateFlow<FastingSettings> =
        repository.prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FastingSettings())

    val sources: List<FastingSource> get() = repository.sources
    val guide: com.wadhakkir.feature.fasting.data.FastingGuide get() = repository.guide

    /** Null until the month of today is known. */
    private val viewed = MutableStateFlow<Pair<Int, Int>?>(null)
    private val chosen = MutableStateFlow<LocalDate?>(null)

    val month: StateFlow<FastingMonthState?> = combine(viewed, chosen, repository.prefs.answers, localDay()) { v, c, answers, day ->
        val (year, month) = v ?: repository.hijriToday().let { it.year to it.month }
        val (grid, days) = repository.month(year, month)
        // Without a touch: today, or the next day of this month that is recommended.
        val at = days.firstOrNull { it.date == c } ?: days.filter { it.date.toEpochDay() >= day }.let { left -> left.firstOrNull { it.suggested } ?: left.firstOrNull() }
        FastingMonthState(grid, days, answers, at, day)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun step(by: Int) {
        val m = month.value?.month ?: return
        viewed.value = if (by > 0) HijriDates.nextMonth(m.year, m.month) else HijriDates.previousMonth(m.year, m.month)
        chosen.value = null
    }

    fun choose(date: LocalDate) { chosen.value = date }
    fun intend(date: LocalDate, on: Boolean) = update { if (on) repository.prefs.answer(date.toEpochDay(), true, WaDates.todayEpochDay()) else repository.prefs.forget(date.toEpochDay()) }
    fun remindEve(date: LocalDate, on: Boolean) = update { repository.prefs.remindEve(date.toEpochDay(), on, WaDates.todayEpochDay()) }

    fun setEnabled(on: Boolean) = update { repository.prefs.setEnabled(on) }
    fun setBeforeFajr(on: Boolean) = update { repository.prefs.setBeforeFajr(on) }
    fun setGroup(group: OccasionGroup, on: Boolean) = update { repository.prefs.setGroup(group, on) }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            block()
            scheduler.scheduleNext()
        }
    }
}
