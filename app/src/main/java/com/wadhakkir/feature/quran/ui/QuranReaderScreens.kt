package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranAyahEntity
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class QuranSurahListViewModel(repo: QuranTextRepository) : ViewModel() {
    val surahs: StateFlow<List<QuranSurahEntity>> =
        repo.surahs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun QuranSurahListScreen(viewModel: QuranSurahListViewModel, onBack: () -> Unit, onOpenSurah: (Int) -> Unit) {
    val surahs by viewModel.surahs.collectAsStateWithLifecycle()
    WaScreen(title = "القرآن الكريم", onBack = onBack) { padding ->
        if (surahs.isEmpty()) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "لم يُحمَّل نص المصحف بعد",
                body = "سيُضاف نص المصحف كاملًا (رواية حفص) لاحقًا، ويعمل بعدها دون إنترنت.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
        ) {
            items(surahs, key = { it.number }) { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenSurah(s.number) }.padding(vertical = WaTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(WaDates.formatNumber(s.number.toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = WaTheme.spacing.md)) {
                        Text(s.nameAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                        Text(
                            "${s.revelationPlaceAr ?: ""} · ${WaDates.formatNumber(s.ayahCount.toLong())} آية",
                            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                        )
                    }
                }
                HorizontalDivider(color = WaTheme.colors.border)
            }
        }
    }
}

data class QuranReaderState(val surah: QuranSurahEntity? = null, val ayat: List<QuranAyahEntity> = emptyList(), val focusAyah: Int? = null)

class QuranReaderViewModel(repo: QuranTextRepository, surah: Int, val focusAyah: Int?) : ViewModel() {
    val state: StateFlow<QuranReaderState> = combine(repo.surah(surah), repo.ayat(surah)) { s, ayat ->
        QuranReaderState(s, ayat, focusAyah)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranReaderState())
}

@Composable
fun QuranReaderScreen(viewModel: QuranReaderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WaScreen(title = state.surah?.nameAr ?: "القرآن", onBack = onBack) { padding ->
        if (state.ayat.isEmpty()) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "لم يُحمَّل نص المصحف بعد",
                body = "سيُضاف نص المصحف كاملًا لاحقًا ويُقرأ هنا في السياق.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(state.ayat, state.focusAyah) {
            val target = state.focusAyah
            if (target != null && state.ayat.isNotEmpty()) {
                val idx = state.ayat.indexOfFirst { it.ayah == target }
                if (idx >= 0) runCatching { listState.scrollToItem(idx) }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            items(state.ayat, key = { it.ref }) { a ->
                val highlight = state.focusAyah == a.ayah
                WaCard {
                    Text(
                        "${a.textAr}  ﴿${WaDates.formatNumber(a.ayah.toLong())}﴾",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (highlight) MaterialTheme.colorScheme.primary else WaTheme.colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
