package com.wadhakkir.feature.accountability.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCheckRow
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.accountability.data.AccountabilityEntity
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.reminder.data.SentenceCatalog
import com.wadhakkir.feature.reminder.domain.SentenceCategory
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.today.localDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountabilityState(val day: Long, val marks: AccountabilityEntity?, val prayers: PrayerTimeEntity?, val reminder: String)

/** The user's own marks of today: the five prayers, the adhkar and the Quran. Only a tap changes one. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountabilityViewModel(private val marks: AccountabilityRepository, private val prayers: PrayerRepository) : ViewModel() {
    val state: StateFlow<AccountabilityState?> = localDay().flatMapLatest { day ->
        combine(marks.observeToday(day), prayers.observeToday(day)) { m, p ->
            AccountabilityState(day, m, p, HEREAFTER[Math.floorMod(day, HEREAFTER.size.toLong()).toInt()].text)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun set(item: AccountabilityItem, done: Boolean) { state.value?.let { s -> viewModelScope.launch { marks.setDone(s.day, item, done) } } }
    fun set(prayer: PrayerName, done: Boolean) { state.value?.let { s -> viewModelScope.launch { prayers.setDone(s.day, prayer, done) } } }

    private companion object {
        val HEREAFTER = SentenceCatalog.all.filter { it.category == SentenceCategory.HEREAFTER }
    }
}

private const val PURPOSE = "غايتنا كلنا الاستعداد للآخرة والسعي لدخول الجنة."
private const val EDITORIAL = "تذكير تحريري، ليس قرآنًا ولا حديثًا."

/** «حاسب نفسك»: private, kept on the phone, and without any score. */
@Composable
fun AccountabilityScreen(viewModel: AccountabilityViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WaScreen(title = "حاسب نفسك", onBack = onBack) { padding ->
        val s = state ?: return@WaScreen
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaHint("علامات لك وحدك، تبقى على هاتفك وتبدأ من جديد كل يوم.", Modifier.padding(vertical = 8.dp))
            SectionHeader("الصلوات")
            PrayerName.entries.forEach { p -> WaCheckRow(p.labelAr, s.prayers?.isDone(p) == true) { viewModel.set(p, it) } }
            Spacer(Modifier.height(18.dp))
            SectionHeader("الأذكار والقرآن")
            AccountabilityItem.entries.forEach { item -> WaCheckRow(item.labelAr, s.marks?.isDone(item) == true) { viewModel.set(item, it) } }
            Spacer(Modifier.height(18.dp))
            SectionHeader("تذكير اليوم")
            Text(s.reminder, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(EDITORIAL, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            CopyShareRow("تذكير اليوم") { ShareText.of(null, s.reminder, listOf(EDITORIAL)) }
            WaHint(PURPOSE, Modifier.padding(top = 12.dp, bottom = 32.dp))
        }
    }
}
