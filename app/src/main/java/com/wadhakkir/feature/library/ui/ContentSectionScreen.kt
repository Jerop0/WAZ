package com.wadhakkir.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.content.data.TopicCount
import com.wadhakkir.feature.content.data.UnifiedFeed
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.worship.data.WorshipCatalog
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Cover media of a feed card (the primary attachment, or the post's video). */
data class CardMedia(val kind: String, val imagePath: String? = null, val durationSec: Int? = null, val attachmentCount: Int = 0)

data class ContentSectionState(
    /** Topics that hold published posts, with live counts (data-driven; empty topics are not listed). */
    val topics: List<TopicCount> = emptyList(),
    val selectedTopicId: String? = null, // null = كل المنشورات
    val items: List<ContentItemEntity> = emptyList(),
    /** Published posts in the whole feed, whatever the filters. */
    val total: Int = 0,
    /** Stable post ids the user starred. */
    val favorites: Set<String> = emptySet(),
    /** «المفضلة»: show only starred posts. */
    val favoritesOnly: Boolean = false,
    val query: String = "",
    val videos: Boolean? = null,
    val videoIds: Set<Long> = emptySet(),
    /** Item id -> cover media for its card. */
    val media: Map<Long, CardMedia> = emptyMap(),
    /** True until the first database emission arrives (never a false "no content" during the seed). */
    val loading: Boolean = true,
) {
    val filtered: Boolean get() = videos != null || selectedTopicId != null || favoritesOnly || query.isNotBlank()
}

private data class Filters(val topic: String?, val favoritesOnly: Boolean, val query: String, val videos: Boolean? = null)

/**
 * The one Posts destination: every published post of every topic in a single feed, with search, topic
 * filters and favorites. A post with several topics is still one card (PostFeed de-duplicates).
 */
class ContentSectionViewModel(
    private val repo: ContentLibraryRepository,
    private val sections: List<ContentSection>,
) : ViewModel() {
    constructor(repo: ContentLibraryRepository, section: ContentSection) : this(repo, listOf(section))

    private val filters = MutableStateFlow(Filters(null, false, ""))

    private val library = combine(repo.topicsIn(sections), repo.itemsIn(sections), repo.favoriteKeys()) { t, i, f ->
        Triple(t, UnifiedFeed.withoutRamadan(i), f)
    }
    private val mediaInfo = combine(repo.observeAttachments(), repo.observeMedia()) { a, m -> a to m }

    val state: StateFlow<ContentSectionState> = combine(library, mediaInfo, filters) { (topics, items, favs), (atts, media), f ->
        val uploads = media.filter { it.kind == "VIDEO" }.mapTo(hashSetOf()) { it.postId }
        val ids = items.filter { PostFeed.isVideo(it, it.remoteId?.let { id -> id in uploads } == true) }
            .mapTo(hashSetOf()) { it.id }
        val shown = PostFeed.filter(items, f.topic, f.favoritesOnly, favs, f.query)
            .filter { f.videos == null || (it.id in ids) == f.videos }
        val byPost = atts.groupBy { it.postId }
        val mediaById = media.associateBy { it.mediaId }
        val cards = HashMap<Long, CardMedia>()
        shown.forEach { item ->
            val rid = item.remoteId
            val list = rid?.let { byPost[it] }.orEmpty()
            val cover = PostFeed.primary(list)
            when {
                cover != null -> cards[item.id] = CardMedia(
                    kind = cover.kind,
                    imagePath = if (cover.kind == "IMAGE") localFileOf(mediaById[cover.mediaId]) else null,
                    durationSec = cover.durationSec, attachmentCount = list.size,
                )
                item.id in ids ->
                    cards[item.id] = CardMedia(kind = "VIDEO")
            }
        }
        ContentSectionState(
            topics = PostFeed.topicCounts(topics, items),
            videoIds = ids, videos = f.videos,
            selectedTopicId = f.topic, items = shown, total = PostFeed.filter(items).size,
            favorites = favs, favoritesOnly = f.favoritesOnly, query = f.query, media = cards, loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSectionState())

    fun format(videos: Boolean?) { filters.value = filters.value.copy(videos = videos) }
    fun selectTopic(id: String?) { filters.value = filters.value.copy(topic = id) }
    fun showFavorites(on: Boolean) { filters.value = filters.value.copy(favoritesOnly = on) }
    fun search(q: String) { filters.value = filters.value.copy(query = q) }
    fun showAll() { filters.value = filters.value.copy(topic = null, favoritesOnly = false, videos = null) }
    fun toggleFavorite(item: ContentItemEntity) { viewModelScope.launch { repo.toggleFavorite(item.stablePostId) } }
}

/** «المنشورات»: one feed, with search and the topics on the same page, never a separate page per topic. */
@Composable
fun ContentSectionScreen(title: String, viewModel: ContentSectionViewModel, onOpenItem: (Long) -> Unit, onOpenMore: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WaScreen(
        title = title,
        actions = {
            if (onOpenMore != null) IconButton(onClick = onOpenMore) { Icon(WaIcons.Menu, contentDescription = "المزيد", tint = WaTheme.colors.textSecondary) }
        },
    ) { padding ->
        val gutter = Modifier.padding(horizontal = WaTheme.spacing.screenGutter)
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("posts"), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "search") { WaSearchField(state.query, "ابحث في المنشورات", viewModel::search, gutter.padding(top = 4.dp)) }
            item(key = "filters") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WaChip("الكل ${WaDates.formatNumber(state.total.toLong())}", state.selectedTopicId == null && !state.favoritesOnly && state.videos == null, onClick = viewModel::showAll)
                    WaChip("المفضلة", state.favoritesOnly) { viewModel.showFavorites(!state.favoritesOnly) }
                    // Only while the dashboard has published a video.
                    if (state.videoIds.isNotEmpty() || state.videos != null) WaChip("فيديو", state.videos == true) { viewModel.format(if (state.videos == true) null else true) }
                    state.topics.forEach { tc ->
                        WaChip("${tc.topic.titleAr} ${WaDates.formatNumber(tc.count.toLong())}", state.selectedTopicId == tc.topic.id) {
                            viewModel.selectTopic(if (state.selectedTopicId == tc.topic.id) null else tc.topic.id)
                        }
                    }
                }
            }
            when {
                state.loading -> item(key = "loading") { WaLoading(Modifier.fillMaxWidth().height(220.dp)) }
                state.items.isEmpty() -> item(key = "none") {
                    WaHint(
                        when {
                            state.favoritesOnly && state.query.isBlank() -> "لا مفضلة بعد. اضغط النجمة عند أي منشور لتجده هنا."
                            state.filtered -> "لا منشورات مطابقة."
                            else -> "لا منشورات بعد. تظهر هنا حين تُنشر، بإذن الله."
                        },
                        gutter.padding(vertical = 24.dp),
                    )
                }
                else -> items(state.items, key = { it.stablePostId }, contentType = { "post" }) { item ->
                    ContentItemCard(
                        item, onClick = { onOpenItem(item.id) }, modifier = gutter,
                        favorite = item.stablePostId in state.favorites, onToggleFavorite = { viewModel.toggleFavorite(item) },
                        media = state.media[item.id], hasVideo = item.id in state.videoIds, showFullText = true,
                    )
                }
            }
        }
    }
}

/** One post of a list: its title, its words when [showFullText], where it comes from, and its star. */
@Composable
fun ContentItemCard(
    item: ContentItemEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    media: CardMedia? = null,
    hasVideo: Boolean = PostFeed.isVideo(item, media?.kind == "VIDEO"),
    showFullText: Boolean = false,
) {
    WaCard(modifier = modifier.clickable(onClick = onClick)) {
        if (media?.kind == "IMAGE") {
            LocalImage(
                media.imagePath, contentDescription = null, maxPx = 720,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).height(160.dp).clip(MaterialTheme.shapes.medium),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            if (onToggleFavorite != null) FavoriteButton(favorite, onToggleFavorite)
        }
        if (showFullText) {
            item.bodyAr?.takeIf { it.isNotBlank() && it != item.titleAr }?.let { WaReadingText(it) }
            val published by WorshipCatalog.state.collectAsStateWithLifecycle()
            published?.intentions?.firstOrNull { item.remoteId != null && item.remoteId in it.posts }?.let {
                Text(it.label + " · " + it.detail, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
            }
        }
        val audio = if (media?.kind == "AUDIO") media.durationSec?.let { "صوت " + formatDuration(it.toLong()) } ?: "صوت" else null
        val meta = listOfNotNull("فيديو".takeIf { hasVideo }, audio, item.authorAr, item.sourceAr, item.referenceAr).filter { it.isNotBlank() }.distinct()
        if (meta.isNotEmpty()) WaHint(meta.joinToString(" · "), Modifier.padding(top = 4.dp))
        if (showFullText) CopyShareRow(item.titleAr) { ShareText.post(item, WorshipLibraryStore.library.value) }
    }
}

/** The state is said in words and in the shape of the star, not by its colour alone. */
@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (favorite) WaIcons.StarFilled else WaIcons.Star, contentDescription = if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
            tint = if (favorite) WaTheme.colors.accent else WaTheme.colors.textSecondary,
        )
    }
}
