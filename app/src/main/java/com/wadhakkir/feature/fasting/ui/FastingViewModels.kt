package com.wadhakkir.feature.fasting.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

data class UpcomingFast(val date: LocalDate, val labels: List<String>)

class FastingGuideViewModel(
    private val repository: FastingRepository,
    private val scheduler: FastingReminderScheduler,
) : ViewModel() {
    val settings: StateFlow<FastingSettings> =
        repository.prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FastingSettings())

    val sources: List<FastingSource> get() = repository.sources
    val guide: com.wadhakkir.feature.fasting.data.FastingGuide get() = repository.guide

    val upcoming: StateFlow<List<UpcomingFast>> = combine(repository.prefs.settings, com.wadhakkir.feature.today.localDay()) { s, day ->
        (0L until 30L).mapNotNull { offset ->
            val d = repository.dayOf(LocalDate.ofEpochDay(day + offset))
            FastingCalendar.wanted(d, s.groups).takeIf { it.isNotEmpty() }?.let { UpcomingFast(d.date, it.map { o -> o.labelAr }.distinct()) }
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
