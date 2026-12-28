package com.wadhakkir.feature.hadith.ui

import com.wadhakkir.feature.hadith.data.savedKey
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.component.waCard
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaNaskhFocusStyle
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.hadith.domain.HadithSet
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HadithViewModel(repository: HadithRepository, private val content: ContentLibraryRepository) : ViewModel() {
    /** Null until the library has been read. */
    val sets: StateFlow<Map<HadithSet, List<HadithEntity>>?> = repository.observeAll()
        .map { all -> all.groupBy { HadithSet.of(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The keys of what the user kept, those of the posts among them. */
    val saved: StateFlow<Set<String>> = content.favoriteKeys().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun save(h: HadithEntity) { viewModelScope.launch { content.toggleFavorite(h.savedKey) } }
}

data class HadithActions(
    val onBack: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onTypes: () -> Unit = {},
    /** «هل يصح هذا الحديث؟» with the words of the hadith on the page. */
    val onCheck: (String) -> Unit = {},
    val onSave: (HadithEntity) -> Unit = {},
)

/** الأحاديث: one hadith on the page, in four parts. [openAt] is the hadith a link asked for, for example «حديث اليوم». */
@Composable
fun HadithScreen(viewModel: HadithViewModel, openAt: Long?, onBack: () -> Unit, onSearch: () -> Unit, onTypes: () -> Unit, onCheck: (String) -> Unit) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    HadithContent(sets, openAt, saved, HadithActions(onBack, onSearch, onTypes, onCheck, viewModel::save))
}

@Composable
fun HadithContent(sets: Map<HadithSet, List<HadithEntity>>?, openAt: Long? = null, saved: Set<String> = emptySet(), actions: HadithActions = HadithActions()) {
    // The place in each part is kept while the page is open, so changing the part loses nothing. The last part is what the user kept.
    var set by rememberSaveable { mutableStateOf(0) }
    var places by rememberSaveable { mutableStateOf(List(HadithSet.entries.size + 1) { 0 }) }
    var linkUsed by rememberSaveable { mutableStateOf(openAt == null) }
    if (!linkUsed && sets != null) {
        val found = sets.entries.firstOrNull { (_, list) -> list.any { it.id == openAt } }
        if (found != null) {
            set = found.key.ordinal
            places = places.toMutableList().also { it[found.key.ordinal] = found.value.indexOfFirst { h -> h.id == openAt } }
        }
        linkUsed = true
    }
    WaScreen(title = "الأحاديث", onBack = actions.onBack) { padding ->
        val all = sets ?: return@WaScreen
        val kept = remember(all, saved) { all.values.flatten().filter { it.savedKey in saved } }
        val part = if (set == KEPT && kept.isEmpty()) 0 else set
        val list = if (part == KEPT) kept else all[HadithSet.entries[part]].orEmpty()
        val index = places[part].coerceIn(0, (list.size - 1).coerceAtLeast(0))
        val scroll = rememberScrollState()
        LaunchedEffect(part, index) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 6.dp, bottom = 12.dp).testTag("hadith_text"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchDoor(actions.onSearch)
                WaTabs(HadithSet.entries.map { it.labelAr } + listOfNotNull("المحفوظة".takeIf { kept.isNotEmpty() }), part, Modifier.testTag("hadith_sets")) { set = it }
                val hadith = list.getOrNull(index)
                if (hadith == null) {
                    WaHint("لا أحاديث في هذا القسم الآن.", Modifier.padding(top = 16.dp))
                } else {
                    val place = "الحديث ${WaDates.formatNumber(index + 1L)} من ${WaDates.formatNumber(list.size.toLong())}"
                    key(hadith.id) { OneHadith(hadith, place, hadith.savedKey in saved, actions) }
                }
            }
            if (list.isNotEmpty()) {
                WaPrimaryButton(
                    "الحديث التالي", onClick = { places = places.toMutableList().also { it[part] = (index + 1) % list.size } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 6.dp, bottom = 12.dp).heightIn(min = 50.dp).testTag("next_hadith"),
                )
            }
        }
    }
}

/** The part after the four of the library: what the user kept. */
private val KEPT = HadithSet.entries.size

/** It looks like the field of the search page, and opens it. */
@Composable
private fun SearchDoor(onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().waCard(FieldShape).clickable(role = Role.Button, onClick = onSearch).heightIn(min = 48.dp).padding(horizontal = 15.dp).testTag("open_search"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(WaIcons.Search, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(21.dp))
        Text("ابحث في الأحاديث", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
    }
}

@Composable
private fun OneHadith(h: HadithEntity, place: String, saved: Boolean, actions: HadithActions) {
    var explained by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
        WaCard(label = place, padding = CardPaddingWithActions) {
            // A long narration is read, not looked at: it has the size of long text.
            WaReadingText(h.textAr, Modifier.fillMaxWidth().padding(top = 4.dp), style = if (h.textAr.length <= LONG) WaNaskhFocusStyle else WaNaskhStyle)
            Column(Modifier.padding(top = 4.dp)) {
                h.narratorAr?.takeIf { it.isNotBlank() }?.let { Text("عن $it", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary) }
                Text(
                    listOfNotNull(remember(h) { ShareText.referenceOf(h) }, HadithLibrary.gradeOf(h)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.testTag("hadith_grade"),
                )
            }
            CopyShareRow("هذا الحديث", saved = saved, onSave = { actions.onSave(h) }) { ShareText.hadith(h) }
        }
        val explanation = h.explanationAr?.takeIf { it.isNotBlank() }
        WaRows {
            if (explanation != null) {
                Column {
                    WaLinkRow("الشرح", Modifier.testTag("hadith_explanation")) { explained = !explained }
                    if (explained) WaReadingText(explanation, Modifier.padding(bottom = 12.dp))
                }
            }
            WaLinkRow("ما أنواع الحديث؟", Modifier.testTag("hadith_types"), onClick = actions.onTypes)
            WaLinkRow("هل يصح هذا الحديث؟", Modifier.testTag("hadith_check")) { actions.onCheck(HadithCheckWords.of(h.textAr)) }
        }
    }
}

/** The opening of a hadith without its vowel marks, as a person would write it in the search. */
object HadithCheckWords {
    private val MARKS = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NOT_WORDS = Regex("[^\u0621-\u064A\u0671 ]+")

    fun of(text: String): String =
        NOT_WORDS.replace(MARKS.replace(text, "").replace('\n', ' '), " ").split(' ').filter { it.isNotBlank() }.take(WORDS).joinToString(" ")

    private const val WORDS = 8
}

/** Letters with their vowel marks; about eight lines at the large size. */
private const val LONG = 420
