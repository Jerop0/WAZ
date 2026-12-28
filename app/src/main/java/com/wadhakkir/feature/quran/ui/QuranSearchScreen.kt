package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.QuranQuotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

data class QuranFound(val surah: Int, val surahAr: String, val ayah: Int, val text: String)

/** [found] is null until something was asked for. */
data class QuranSearchState(val words: String = "", val found: List<QuranFound>? = null)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class QuranSearchViewModel(repo: QuranTextRepository, quotes: suspend () -> QuranQuotes) : ViewModel() {
    private val words = MutableStateFlow("")
    fun setWords(text: String) { words.value = text }

    private val found = words.debounce(250).mapLatest { asked ->
        if (asked.isBlank()) return@mapLatest null
        val quran = quotes()
        val names = repo.surahs().first().associate { it.number to it.nameAr }
        withContext(Dispatchers.Default) {
            quran.search(asked).map { p -> QuranFound(p.surah, names[p.surah].orEmpty(), p.ayah, quran.ayah(p.surah, p.ayah).orEmpty()) }
        }
    }

    val state: StateFlow<QuranSearchState> =
        combine(words, found.onStart { emit(null) }, ::QuranSearchState).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranSearchState())
}

/** «ابحث» in the Quran: offline, in the app's own text, whatever spelling the words have. */
@Composable
fun QuranSearchScreen(viewModel: QuranSearchViewModel, onBack: () -> Unit, onOpenAt: (surah: Int, ayah: Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var words by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    WaScreen(title = "ابحث في القرآن", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding().testTag("quran_results"),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = WaTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "field") { WaSearchField(words, "كلمة أو جزء من آية", { words = it; viewModel.setWords(it) }, onSearch = { keyboard?.hide() }) }
            val found = state.found
            item(key = "count") {
                WaHint(
                    when {
                        words.isBlank() || found == null -> "اكتب كلمة أو جزءًا من آية، بالتشكيل أو من غيره."
                        found.isEmpty() -> "لا توجد آية فيها هذه الكلمات. جرّب كلمات أقل."
                        else -> "وردت في " + ayatCount(found.size)
                    },
                )
            }
            if (words.isNotBlank()) items(found.orEmpty(), key = { "${it.surah}:${it.ayah}" }) { f ->
                WaCard(
                    Modifier.clip(CardShape).clickable(onClickLabel = "فتح في المصحف") { onOpenAt(f.surah, f.ayah) },
                    label = "سورة ${f.surahAr}، الآية ${WaDates.formatNumber(f.ayah.toLong())}",
                ) { WaAyah(f.text, f.ayah, Modifier.padding(top = 4.dp)) }
            }
        }
    }
}
