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
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaLoading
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
    val selectedTopicId: String? = null, // null = الكل (sectioned landing)
    val items: List<ContentItemEntity> = emptyList(),
    /** Stable post ids the user starred. */
    val favorites: Set<String> = emptySet(),
    /** «المفضلة»: show only starred posts. */
    val favoritesOnly: Boolean = false,
    /** True until the first database emission arrives, so we show a loading state instead of a
     *  misleading "no content" message while the one-time offline seed is still running. */
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ContentSectionViewModel(
    private val repo: ContentLibraryRepository,
    /** One section (حسن الخلق, النية) or several merged into one feed (المنشورات). */
    private val sections: List<ContentSection>,
) : ViewModel() {
    constructor(repo: ContentLibraryRepository, section: ContentSection) : this(repo, listOf(section))


    private val selectedTopic = MutableStateFlow<String?>(null)
    private val favoritesOnly = MutableStateFlow(false)

    val state: StateFlow<ContentSectionState> = combine(
        repo.topicsIn(sections),
        selectedTopic,
        favoritesOnly,
    ) { topics, sel, favOnly -> Triple(topics, sel, favOnly) }
        .flatMapLatest { (topics, sel, favOnly) ->
            val itemsFlow = if (sel == null || favOnly) repo.itemsIn(sections) else repo.itemsByTopicIn(sections, sel)
            combine(itemsFlow, repo.favoriteKeys()) { items, favs ->
                val shown = if (favOnly) items.filter { it.stablePostId in favs } else items
                ContentSectionState(topics, if (favOnly) null else sel, shown, favs, favOnly, loading = false)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSectionState())

    fun selectTopic(id: String?) { favoritesOnly.value = false; selectedTopic.value = id }
    fun showFavorites(on: Boolean) { favoritesOnly.value = on }
    fun toggleFavorite(item: ContentItemEntity) { viewModelScope.launch { repo.toggleFavorite(item.stablePostId) } }
}

/**
 * Generic section screen used by المنشورات / حسن الخلق / النية.
 *
 * Discovery is sectioned, not chip-only: when no topic is selected we render each topic as a
 * prominent card with a couple of real previews under it and an "عرض الكل" affordance that opens
 * that category's own feed. The horizontal chip row stays as optional quick navigation. Selecting
 * a topic switches to that category's flat feed. Content is owner-supplied; empty/loading states
 * are honest.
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

            // Optional quick-nav chips. Categories are also discoverable as the section cards below,
            // so the chip row is a shortcut, not the only path.
            if (state.topics.isNotEmpty()) {
                item(key = "topics") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs),
                    ) {
                        TopicChip("الكل", state.selectedTopicId == null && !state.favoritesOnly) { viewModel.selectTopic(null) }
                        TopicChip("★ المفضلة", state.favoritesOnly) { viewModel.showFavorites(!state.favoritesOnly) }
                        state.topics.forEach { t ->
                            TopicChip(t.titleAr, state.selectedTopicId == t.id) { viewModel.selectTopic(t.id) }
                        }
                    }
                }
            }

            when {
                // First emission not in yet: show a real loading state, never a false "empty".
                state.loading -> item(key = "loading") {
                    WaLoading(Modifier.fillMaxWidth().height(220.dp))
                }

                // «المفضلة»: only starred posts.
                state.favoritesOnly -> {
                    if (state.items.isEmpty()) {
                        item(key = "fav_empty") {
                            Text(
                                "لا توجد منشورات مفضلة بعد. اضغط ☆ على أي منشور لإضافته.",
                                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                            )
                        }
                    } else {
                        items(state.items, key = { "fav_${it.id}" }) { item ->
                            ContentItemCard(item, onClick = { onOpenItem(item.id) }, favorite = true, onToggleFavorite = { viewModel.toggleFavorite(item) })
                        }
                    }
                }

                // A category is selected: show its flat feed.
                state.selectedTopicId != null -> {
                    if (state.items.isEmpty()) {
                        item(key = "empty") { EmptyContent() }
                    } else {
                        items(state.items, key = { it.id }) { item ->
                            ContentItemCard(item, onClick = { onOpenItem(item.id) }, favorite = item.stablePostId in state.favorites, onToggleFavorite = { viewModel.toggleFavorite(item) })
                        }
                    }
                }

                // الكل: sectioned landing. Every topic is shown as its own card (even when it has no
                // posts yet) so the categories are always visible; each card previews a few posts.
                state.topics.isNotEmpty() -> {
                    val byTopic = state.items.groupBy { it.topicId }
                    items(state.topics, key = { "section_${it.id}" }) { topic ->
                        TopicSectionCard(
                            topic = topic,
                            previews = byTopic[topic.id].orEmpty(),
                            onOpenAll = { viewModel.selectTopic(topic.id) },
                            onOpenItem = onOpenItem,
                        )
                    }
                    // Any items not attached to a known topic still get shown, never hidden.
                    val knownTopicIds = state.topics.mapTo(HashSet()) { it.id }
                    val orphans = state.items.filter { it.topicId == null || it.topicId !in knownTopicIds }
                    if (orphans.isNotEmpty()) {
                        items(orphans, key = { "orphan_${it.id}" }) { item ->
                            ContentItemCard(item, onClick = { onOpenItem(item.id) }, favorite = item.stablePostId in state.favorites, onToggleFavorite = { viewModel.toggleFavorite(item) })
                        }
                    }
                }

                // No topics at all and no items: honest empty state.
                state.items.isEmpty() -> item(key = "empty") { EmptyContent() }

                else -> items(state.items, key = { it.id }) { item ->
                    ContentItemCard(item, onClick = { onOpenItem(item.id) }, favorite = item.stablePostId in state.favorites, onToggleFavorite = { viewModel.toggleFavorite(item) })
                }
            }
        }
    }
}

@Composable
private fun EmptyContent() {
    WaEmptyState(
        icon = Icons.AutoMirrored.Outlined.MenuBook,
        title = "لا يوجد محتوى بعد",
        body = "سيضيف المشرف المقالات والفيديوهات هنا قريبًا بإذن الله.",
    )
}

/**
 * A prominent category card: title + "عرض الكل" header (opens the category feed), then up to three
 * real post previews. When the category has no posts yet it shows an honest line rather than
 * disappearing, so all categories stay discoverable from the landing page.
 */
@Composable
private fun TopicSectionCard(
    topic: ContentTopicEntity,
    previews: List<ContentItemEntity>,
    onOpenAll: () -> Unit,
    onOpenItem: (Long) -> Unit,
) {
    WaCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpenAll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                topic.titleAr,
                style = MaterialTheme.typography.titleMedium,
                color = WaTheme.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (previews.isNotEmpty()) {
                Text("عرض الكل (${previews.size})", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        if (previews.isEmpty()) {
            Text(
                "لا توجد منشورات في هذا القسم بعد.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.textSecondary,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                previews.take(3).forEach { item -> PreviewRow(item, onClick = { onOpenItem(item.id) }) }
            }
        }
    }
}

@Composable
private fun PreviewRow(item: ContentItemEntity, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.typeEnum == ContentType.VIDEO) {
            Icon(Icons.Outlined.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(WaTheme.spacing.sm))
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.titleAr,
                style = MaterialTheme.typography.bodyLarge,
                color = WaTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(itemKindLabel(item), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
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
fun ContentItemCard(
    item: ContentItemEntity,
    onClick: () -> Unit,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
) {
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
                Text(itemKindLabel(item), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
            }
            if (onToggleFavorite != null) {
                androidx.compose.material3.IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                        tint = if (favorite) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

/**
 * Honest type label. For videos we distinguish a BUNDLED in-app clip (plays offline) from an
 * EXTERNAL link (opens outside the app) so a YouTube reference is never shown as offline.
 */
fun itemKindLabel(item: ContentItemEntity): String = when {
    item.typeEnum == ContentType.VIDEO && item.videoAssetPath != null -> "فيديو داخل التطبيق"
    item.typeEnum == ContentType.VIDEO && !item.videoUrl.isNullOrBlank() -> "فيديو خارجي (يوتيوب)"
    else -> typeLabel(item.typeEnum)
}

fun typeLabel(type: ContentType): String = when (type) {
    ContentType.ARTICLE -> "مقال"
    ContentType.QURAN_EXPLANATION -> "تفسير آية"
    ContentType.HADITH_EXPLANATION -> "شرح حديث"
    ContentType.VIDEO -> "فيديو"
}
