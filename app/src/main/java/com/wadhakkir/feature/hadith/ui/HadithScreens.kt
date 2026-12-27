package com.wadhakkir.feature.hadith.ui

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.hadith.domain.HadithProvenance
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class HadithListState(val count: Int = 0, val items: List<HadithEntity> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
class HadithListViewModel(private val repo: HadithRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    fun setQuery(q: String) { query.value = q }

    val state: StateFlow<HadithListState> = query
        .flatMapLatest { q -> combine(repo.observeCount(), repo.search(q)) { c, items -> HadithListState(c, items) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HadithListState())
}

@Composable
fun HadithListScreen(viewModel: HadithListViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    WaScreen(title = "الأحاديث", onBack = onBack) { padding ->
        if (state.count == 0) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "مكتبة الأحاديث فارغة",
                body = "ستُضاف مجموعة الأحاديث الموثّقة لاحقًا بإذن الله.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "count") {
                Text(
                    "${WaDates.formatNumber(state.count.toLong())} حديثًا",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "search") {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it; viewModel.setQuery(it) },
                    label = { Text("بحث") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            items(state.items, key = { it.id }) { h ->
                WaCard(modifier = Modifier.clickable { onOpen(h.id) }) {
                    Text(h.textAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    val grade = if (HadithProvenance.isGradeVerified(h)) h.gradeAr else HadithProvenance.referenceLabel(h) ?: HadithProvenance.GRADE_UNVERIFIED
                    val meta = listOfNotNull(h.collectionAr, h.numberAr, grade).joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                    CopyShareRow("هذا الحديث") { ShareText.hadith(h) }
                }
            }
        }
    }
}

class HadithDetailViewModel(repo: HadithRepository, id: Long) : ViewModel() {
    val hadith: StateFlow<HadithEntity?> =
        repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HadithDetailScreen(viewModel: HadithDetailViewModel, onBack: () -> Unit) {
    val h by viewModel.hadith.collectAsStateWithLifecycle()
    WaScreen(title = h?.collectionAr ?: "الحديث", onBack = onBack) { padding ->
        val hadith = h
        if (hadith == null) {
            Text("هذا الحديث غير متاح حاليًا.", modifier = Modifier.padding(padding).padding(WaTheme.spacing.md))
            return@WaScreen
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            // Long-form narration reads as regular body text (not semibold) for comfort.
            WaCard {
                Text(hadith.textAr, style = com.wadhakkir.core.designsystem.theme.WaReadingStyle, color = WaTheme.colors.textPrimary)
                CopyShareRow("هذا الحديث") { ShareText.hadith(hadith) }
            }
            // Provenance: source, narrator, isnad, takhrij and grade — each stated or marked unavailable.
            WaCard {
                Text("التوثيق", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                HadithProvenance.lines(hadith).forEach { line ->
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(line.label, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                    Text(line.value, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textPrimary)
                }
            }
            if (!hadith.explanationAr.isNullOrBlank()) {
                WaCard {
                    Text("الشرح", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(hadith.explanationAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                }
            }
        }
    }
}
