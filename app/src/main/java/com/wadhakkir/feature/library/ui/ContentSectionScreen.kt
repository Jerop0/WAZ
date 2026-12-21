package com.wadhakkir.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.ui.draw.clip
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.content.data.TopicCount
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
    val videosOnDevice: Map<String, String> = emptyMap(),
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

    private val library = combine(repo.topicsIn(sections), repo.itemsIn(sections), repo.favoriteKeys()) { t, i, f -> Triple(t, i, f) }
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
            videosOnDevice = media.filter { it.kind == "VIDEO" }.mapNotNull { video ->
                localFileOf(video)?.let { video.postId to it }
            }.toMap(),
            selectedTopicId = f.topic, items = shown, total = PostFeed.filter(items).size,
            favorites = favs, favoritesOnly = f.favoritesOnly, query = f.query, media = cards, loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSectionState())

    fun format(videos: Boolean?) { filters.value = filters.value.copy(videos = videos) }
    fun selectTopic(id: String?) { filters.value = filters.value.copy(topic = id) }
    fun showFavorites(on: Boolean) { filters.value = filters.value.copy(favoritesOnly = on) }
    fun search(q: String) { filters.value = filters.value.copy(query = q) }
    fun clearFilters() { filters.value = Filters(null, false, "") }
    fun toggleFavorite(item: ContentItemEntity) { viewModelScope.launch { repo.toggleFavorite(item.stablePostId) } }
}

/** «كل المنشورات»: one feed, topic filters on the same page, never a separate screen per topic. */
@Composable
fun ContentSectionScreen(
    title: String,
    viewModel: ContentSectionViewModel,
    onOpenItem: (Long) -> Unit,
    onOpenMore: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val inlinePost = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }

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
            item(key = "search") {
                androidx.compose.material3.OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::search,
                    singleLine = true,
                    label = { Text("ابحث في العناوين والنصوص") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "format") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                    TopicChip("الكل", state.videos == null) { viewModel.format(null) }
                    TopicChip("فيديو", state.videos == true) { viewModel.format(true) }
                    TopicChip("مقال", state.videos == false) { viewModel.format(false) }
                }
            }
            item(key = "filters") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs),
                ) {
                    TopicChip("كل المنشورات (${WaDates.formatNumber(state.total.toLong())})", state.selectedTopicId == null && !state.favoritesOnly) {
                        viewModel.selectTopic(null); viewModel.showFavorites(false)
                    }
                    TopicChip("★ المفضلة", state.favoritesOnly) { viewModel.showFavorites(!state.favoritesOnly) }
                    state.topics.forEach { tc ->
                        TopicChip("${tc.topic.titleAr} (${WaDates.formatNumber(tc.count.toLong())})", state.selectedTopicId == tc.topic.id) {
                            viewModel.selectTopic(if (state.selectedTopicId == tc.topic.id) null else tc.topic.id)
                        }
                    }
                }
            }
            if (state.filtered && !state.loading) {
                item(key = "active") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val topicName = state.topics.firstOrNull { it.topic.id == state.selectedTopicId }?.topic?.titleAr
                        Text(
                            listOfNotNull(
                                topicName?.let { "الموضوع: $it" },
                                "المفضلة".takeIf { state.favoritesOnly },
                                state.query.takeIf { it.isNotBlank() }?.let { "بحث: «$it»" },
                            ).joinToString(" · ") + " — " + WaDates.formatNumber(state.items.size.toLong()) + " منشور",
                            style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = viewModel::clearFilters) { Text("مسح الفلاتر") }
                    }
                }
            }
            when {
                state.loading -> item(key = "loading") { WaLoading(Modifier.fillMaxWidth().height(220.dp)) }
                state.items.isEmpty() && state.favoritesOnly && state.query.isBlank() -> item(key = "fav_empty") {
                    Text(
                        "لا توجد منشورات مفضلة بعد. اضغط ☆ على أي منشور لإضافته.",
                        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                    )
                }
                state.items.isEmpty() && state.filtered -> item(key = "no_match") {
                    Text("لا توجد منشورات مطابقة.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                }
                state.items.isEmpty() -> item(key = "empty") { EmptyContent() }
                else -> items(state.items, key = { it.stablePostId }, contentType = { "post" }) { item ->
                    ContentItemCard(
                        item, onClick = { onOpenItem(item.id) },
                        favorite = item.stablePostId in state.favorites,
                        onToggleFavorite = { viewModel.toggleFavorite(item) },
                        media = state.media[item.id],
                        inlineVideo = item.remoteId?.let { state.videosOnDevice[it] },
                        expanded = inlinePost.value == item.id,
                        onExpand = { inlinePost.value = if (inlinePost.value == item.id) null else item.id },
                        hasVideo = item.id in state.videoIds,
                        showFullText = true,
                    )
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
    media: CardMedia? = null,
    hasVideo: Boolean = PostFeed.isVideo(item, media?.kind == "VIDEO"),
    inlineVideo: String? = null,
    expanded: Boolean = false,
    onExpand: (() -> Unit)? = null,
    showFullText: Boolean = false,
) {
    WaCard(modifier = Modifier.clickable(onClick = onClick)) {
        if (onExpand != null && (inlineVideo != null || !item.videoAssetPath.isNullOrBlank())) {
            androidx.compose.material3.TextButton(onClick = onExpand) {
                Text(if (expanded) "إغلاق الفيديو" else "عرض الفيديو هنا")
            }
            if (expanded) com.wadhakkir.core.media.VideoPlayer(assetPath = item.videoAssetPath, filePath = inlineVideo)
        }
        // One optional cover: an image preview, or an audio/video marker. Never autoplays.
        if (media != null && media.kind == "IMAGE") {
            LocalImage(
                media.imagePath, contentDescription = null, maxPx = 720,
                modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.height(WaTheme.spacing.sm))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasVideo) {
                Icon(Icons.Outlined.PlayCircle, contentDescription = "فيديو", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.size(WaTheme.spacing.sm))
            } else if (media?.kind == "AUDIO") {
                Icon(Icons.Outlined.Headphones, contentDescription = "مقطع صوتي", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.size(WaTheme.spacing.sm))
            }
            Column(Modifier.weight(1f)) {
                Text(item.titleAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                val meta = listOfNotNull(item.authorAr, item.sourceAr, item.referenceAr)
                    .filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { null }
                if (meta != null) {
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
                val audioSec = if (media != null && media.kind == "AUDIO") media.durationSec else null
                val extra = listOfNotNull(
                    audioSec?.let { "صوت " + formatDuration(it.toLong()) },
                    media?.attachmentCount?.takeIf { it > 1 }?.let { WaDates.formatNumber(it.toLong()) + " مرفقات" },
                )
                Text((listOf(if (hasVideo) "فيديو" else itemKindLabel(item)) + extra).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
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
        if (showFullText) {
            item.bodyAr?.takeIf { it.isNotBlank() && it != item.titleAr }?.let { body ->
                Spacer(Modifier.height(WaTheme.spacing.sm))
                Text(body, style = com.wadhakkir.core.designsystem.theme.WaReadingStyle, color = WaTheme.colors.textPrimary)
            }
            val published by com.wadhakkir.feature.worship.data.WorshipCatalog.state.collectAsStateWithLifecycle()
            published?.intentions?.firstOrNull { item.remoteId != null && item.remoteId in it.posts }?.let {
                Spacer(Modifier.height(WaTheme.spacing.sm))
                Text(it.label + " · " + it.detail, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            }
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                com.wadhakkir.core.notifications.DivineNames.line(
                    item.titleAr + " " + item.bodyAr.orEmpty(), item.id, item.remoteId,
                ),
                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.accent,
            )
        }
    }
}

fun itemKindLabel(item: ContentItemEntity): String =
    if (PostFeed.isVideo(item, false)) "فيديو" else typeLabel(item.typeEnum)

fun typeLabel(type: ContentType): String = when (type) {
    ContentType.ARTICLE -> "مقال"
    ContentType.QURAN_EXPLANATION -> "تفسير آية"
    ContentType.HADITH_EXPLANATION -> "شرح حديث"
    ContentType.VIDEO -> "فيديو"
}
