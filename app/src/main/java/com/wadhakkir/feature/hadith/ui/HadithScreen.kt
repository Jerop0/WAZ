package com.wadhakkir.feature.hadith.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaQuietButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.theme.WaFocusReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.hadith.domain.HadithSet
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.TextSharing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HadithViewModel(repository: HadithRepository) : ViewModel() {
    /** Null until the library has been read. */
    val sets: StateFlow<Map<HadithSet, List<HadithEntity>>?> = repository.observeAll()
        .map { all -> all.groupBy { HadithSet.of(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** الأحاديث: one hadith on the page, in four parts. [openAt] is the hadith a link asked for, for example «حديث اليوم». */
@Composable
fun HadithScreen(viewModel: HadithViewModel, openAt: Long?, onBack: () -> Unit, onSearch: () -> Unit, onTypes: () -> Unit) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    HadithContent(sets, openAt, onBack, onSearch, onTypes)
}

@Composable
fun HadithContent(sets: Map<HadithSet, List<HadithEntity>>?, openAt: Long? = null, onBack: () -> Unit = {}, onSearch: () -> Unit = {}, onTypes: () -> Unit = {}) {
    // The place in each part is kept while the page is open, so changing the part loses nothing.
    var set by rememberSaveable { mutableStateOf(HadithSet.BUKHARI) }
    var places by rememberSaveable { mutableStateOf(List(HadithSet.entries.size) { 0 }) }
    var linkUsed by rememberSaveable { mutableStateOf(openAt == null) }
    if (!linkUsed && sets != null) {
        val found = sets.entries.firstOrNull { (_, list) -> list.any { it.id == openAt } }
        if (found != null) {
            set = found.key
            places = places.toMutableList().also { it[found.key.ordinal] = found.value.indexOfFirst { h -> h.id == openAt } }
        }
        linkUsed = true
    }
    WaScreen(
        title = "الأحاديث", onBack = onBack,
        actions = { IconButton(onClick = onSearch, modifier = Modifier.testTag("open_search")) { Icon(WaIcons.Search, contentDescription = "ابحث في الأحاديث", tint = WaTheme.colors.textSecondary) } },
    ) { padding ->
        val all = sets ?: return@WaScreen
        val list = all[set].orEmpty()
        val index = places[set.ordinal].coerceIn(0, (list.size - 1).coerceAtLeast(0))
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaTabs(HadithSet.entries.map { it.labelAr }, set.ordinal, Modifier.testTag("hadith_sets")) { set = HadithSet.entries[it] }
            val hadith = list.getOrNull(index)
            if (hadith == null) {
                Text("لا أحاديث في هذا القسم الآن.", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 24.dp))
                return@Column
            }
            key(hadith.id) { OneHadith(hadith, "الحديث ${WaDates.formatNumber(index + 1L)} من ${WaDates.formatNumber(list.size.toLong())}", onTypes, Modifier.weight(1f)) }
            Buttons(hadith) { places = places.toMutableList().also { it[set.ordinal] = (index + 1) % list.size } }
        }
    }
}

@Composable
private fun OneHadith(h: HadithEntity, place: String, onTypes: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("hadith_text")) {
        Text(place, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
        // A long narration is read, not looked at: it has the size of long text.
        WaReadingText(h.textAr, style = if (h.textAr.length <= LONG) WaFocusReadingStyle else WaReadingStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize))
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            h.narratorAr?.takeIf { it.isNotBlank() }?.let { Text("عن $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary) }
            Text(remember(h) { ShareText.referenceOf(h) }, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            HadithLibrary.gradeOf(h)?.let { grade ->
                val sahih = HadithLibrary.isSahih(h.collectionAr)
                if (sahih) Icon(WaIcons.CheckCircle, contentDescription = null, tint = WaTheme.colors.next, modifier = Modifier.padding(end = 10.dp).size(22.dp))
                Text(grade, style = MaterialTheme.typography.bodyMedium, color = if (sahih) WaTheme.colors.next else WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            } ?: Spacer(Modifier.weight(1f))
            TextButton(onClick = onTypes, modifier = Modifier.testTag("hadith_types")) {
                Text("ما أنواع الحديث؟", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.accent, textDecoration = TextDecoration.Underline)
            }
        }
        h.explanationAr?.takeIf { it.isNotBlank() }?.let {
            Text("الشرح", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.accent, modifier = Modifier.padding(top = 12.dp))
            WaReadingText(it)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Buttons(h: HadithEntity, onNext: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WaQuietButton(TextSharing.COPY, onClick = { TextSharing.copy(context, ShareText.hadith(h)) }, modifier = Modifier.weight(1f).testTag("copy_text"))
            WaQuietButton(TextSharing.SHARE, onClick = { context.startActivity(TextSharing.chooser(ShareText.hadith(h))) }, modifier = Modifier.weight(1f).testTag("share_text"))
        }
        WaPrimaryButton("الحديث التالي", onClick = onNext, modifier = Modifier.fillMaxWidth().testTag("next_hadith"))
    }
}

/** Letters with their vowel marks; about eight lines at the large size. */
private const val LONG = 420
