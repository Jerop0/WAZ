package com.wadhakkir.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ContentSectionState(
    val topics: List<ContentTopicEntity> = emptyList(),
    val selectedTopicId: String? = null, // null = الكل
    val items: List<ContentItemEntity> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ContentSectionViewModel(
    private val repo: ContentLibraryRepository,
    private val section: ContentSection,
) : ViewModel() {

    private val selectedTopic = MutableStateFlow<String?>(null)

    val state: StateFlow<ContentSectionState> = combine(
        repo.topics(section),
        selectedTopic,
    ) { topics, sel -> topics to sel }
        .flatMapLatest { (topics, sel) ->
            val itemsFlow = if (sel == null) repo.items(section) else repo.itemsByTopic(section, sel)
            itemsFlow.map { items -> ContentSectionState(topics, sel, items) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSectionState())

    fun selectTopic(id: String?) { selectedTopic.value = id }
}

/**
 * Generic section screen used by المنشورات / حسن الخلق / النية. Topic chip row + content list
 * of mixed types. [header] lets a section (e.g. النية) prepend a static concept card. Content
 * is owner-supplied; empty states are honest.
 */
@Composable
fun ContentSectionScreen(
    title: String,
    viewModel: ContentSectionViewModel,
    onOpenItem: (Long) -> Unit,
    onOpenMore: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WaScreen(
        title = title,
        actions = {
            if (onOpenMore != null) {
                androidx.compose.material3.IconButton(onClick = onOpenMore) {
                    Icon(Icons.Outlined.GridView, contentDescription = "المزيد")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (header != null) item(key = "header") { header() }

            item(key = "topics") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs),
                ) {
                    TopicChip("الكل", state.selectedTopicId == null) { viewModel.selectTopic(null) }
                    state.topics.forEach { t ->
                        TopicChip(t.titleAr, state.selectedTopicId == t.id) { viewModel.selectTopic(t.id) }
                    }
                }
            }

            if (state.items.isEmpty()) {
                item(key = "empty") {
                    WaEmptyState(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        title = "لا يوجد محتوى بعد",
                        body = "سيضيف المشرف المقالات والفيديوهات هنا قريبًا بإذن الله.",
                    )
                }
            } else {
                items(state.items, key = { it.id }) { item -> ContentItemCard(item, onClick = { onOpenItem(item.id) }) }
            }
        }
    }
}

@Composable
private fun TopicChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = WaTheme.colors.surfaceSecondary,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
fun ContentItemCard(item: ContentItemEntity, onClick: () -> Unit) {
    WaCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.typeEnum == ContentType.VIDEO) {
                Icon(Icons.Outlined.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.size(WaTheme.spacing.sm))
            }
            Column(Modifier.weight(1f)) {
                Text(item.titleAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                val meta = listOfNotNull(item.authorAr, item.sourceAr, item.referenceAr).firstOrNull()
                if (meta != null) {
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
                Text(typeLabel(item.typeEnum), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
            }
        }
    }
}

fun typeLabel(type: ContentType): String = when (type) {
    ContentType.ARTICLE -> "مقال"
    ContentType.QURAN_EXPLANATION -> "تفسير آية"
    ContentType.HADITH_EXPLANATION -> "شرح حديث"
    ContentType.VIDEO -> "فيديو"
}
