package com.wadhakkir.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.media.VideoPlayer
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.content.data.TopicCount
import com.wadhakkir.feature.content.data.UnifiedFeed
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareIcons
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
    /** «مقال»، «تفسير آية»، «شرح حديث»، «فيديو»; null: every kind. */
    val kind: ContentType? = null,
    /** The kinds that hold published posts. */
    val kinds: List<ContentType> = emptyList(),
    val videoIds: Set<Long> = emptySet(),
    /** Stable server id of a post -> its video on this phone. */
    val videosOnDevice: Map<String, String> = emptyMap(),
    /** Item id -> cover media for its card. */
    val media: Map<Long, CardMedia> = emptyMap(),
    /** True until the first database emission arrives (never a false "no content" during the seed). */
    val loading: Boolean = true,
) {
    val filtered: Boolean get() = kind != null || selectedTopicId != null || favoritesOnly || query.isNotBlank()
}

private data class Filters(val topic: String?, val favoritesOnly: Boolean, val query: String, val kind: ContentType? = null)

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
        fun kindOf(item: ContentItemEntity) = if (item.id in ids) ContentType.VIDEO else item.typeEnum
        val published = PostFeed.filter(items)
        val shown = PostFeed.filter(items, f.topic, f.favoritesOnly, favs, f.query).filter { f.kind == null || kindOf(it) == f.kind }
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
            videoIds = ids, kind = f.kind, kinds = ContentType.entries.filter { k -> published.any { kindOf(it) == k } },
            videosOnDevice = media.filter { it.kind == "VIDEO" }.mapNotNull { video -> localFileOf(video)?.let { video.postId to it } }.toMap(),
            selectedTopicId = f.topic, items = shown, total = published.size,
            favorites = favs, favoritesOnly = f.favoritesOnly, query = f.query, media = cards, loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSectionState())

    fun showKind(kind: ContentType?) { filters.value = filters.value.copy(kind = kind) }
    fun selectTopic(id: String?) { filters.value = filters.value.copy(topic = id) }
    fun showFavorites(on: Boolean) { filters.value = filters.value.copy(favoritesOnly = on) }
    fun search(q: String) { filters.value = filters.value.copy(query = q) }
    fun clearFilters() { filters.value = Filters(null, false, "") }
    fun toggleFavorite(item: ContentItemEntity) { viewModelScope.launch { repo.toggleFavorite(item.stablePostId) } }
}

/** «المنشورات»: one feed; the topics, the search, the kinds and the saved posts filter it on the same page. */
@Composable
fun ContentSectionScreen(title: String, viewModel: ContentSectionViewModel, onOpenItem: (Long) -> Unit, onOpenSettings: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var playing by rememberSaveable { mutableStateOf<Long?>(null) }
    WaScreen(
        title = title,
        actions = {
            WaTopAction(
                if (state.favoritesOnly) WaIcons.BookmarkFilled else WaIcons.Bookmark, if (state.favoritesOnly) "كل المنشورات" else "المفضلة", Modifier.testTag("posts_saved"),
                tint = if (state.favoritesOnly) WaTheme.colors.accent else WaTheme.colors.textSecondary,
            ) { viewModel.showFavorites(!state.favoritesOnly) }
            WaTopAction(WaIcons.Search, "البحث ونوع المنشور", Modifier.testTag("posts_search")) { searching = !searching }
            if (onOpenSettings != null) WaTopAction(WaIcons.Gear, "الإعدادات", Modifier.testTag("open_settings"), onClick = onOpenSettings)
        },
    ) { padding ->
        val gutter = Modifier.padding(horizontal = WaTheme.spacing.screenGutter)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("posts"), contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (searching || state.query.isNotBlank() || state.kind != null) {
                        WaSearchField(state.query, "ابحث في العناوين والنصوص", viewModel::search, gutter.padding(bottom = 4.dp))
                        Chips {
                            state.kinds.forEach { kind -> WaChip(typeLabel(kind), state.kind == kind) { viewModel.showKind(if (state.kind == kind) null else kind) } }
                        }
                    }
                    Chips {
                        WaChip("الكل", state.selectedTopicId == null, onClick = { viewModel.selectTopic(null) })
                        state.topics.forEach { tc ->
                            WaChip(tc.topic.titleAr, state.selectedTopicId == tc.topic.id) { viewModel.selectTopic(if (state.selectedTopicId == tc.topic.id) null else tc.topic.id) }
                        }
                    }
                    if (searching && !state.filtered && !state.loading) WaHint("كل المنشورات — " + WaDates.formatNumber(state.total.toLong()), gutter)
                    if (state.filtered && !state.loading) {
                        val asked = listOfNotNull(
                            state.topics.firstOrNull { it.topic.id == state.selectedTopicId }?.topic?.titleAr, state.kind?.let(::typeLabel), "المفضلة".takeIf { state.favoritesOnly },
                            state.query.takeIf { it.isNotBlank() }?.let { "بحث: «$it»" },
                        ).joinToString(" · ")
                        Row(gutter.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            WaHint("$asked — ${WaDates.formatNumber(state.items.size.toLong())} منشور", Modifier.weight(1f).testTag("posts_found"))
                            WaTextAction("مسح الفلاتر", onClick = { searching = false; viewModel.clearFilters() }, modifier = Modifier.testTag("posts_clear"))
                        }
                    }
                }
            }
            when {
                state.loading -> item(key = "loading") { WaLoading(Modifier.fillMaxWidth().height(220.dp)) }
                state.items.isEmpty() -> item(key = "none") {
                    WaEmptyState(
                        title = if (state.filtered) "لا منشورات مطابقة" else "لا يوجد محتوى بعد", icon = WaIcons.Posts,
                        body = when {
                            state.favoritesOnly && state.query.isBlank() -> "لا مفضلة بعد. اضغط علامة الحفظ عند أي منشور لتجده هنا."
                            state.filtered -> "جرّب كلمات أخرى، أو امسح الفلاتر."
                            else -> "تظهر المنشورات هنا حين تُنشر، بإذن الله."
                        },
                    )
                }
                else -> items(state.items, key = { it.stablePostId }, contentType = { "post" }) { item ->
                    ContentItemCard(
                        item, onClick = { onOpenItem(item.id) }, modifier = gutter,
                        favorite = item.stablePostId in state.favorites, onToggleFavorite = { viewModel.toggleFavorite(item) },
                        media = state.media[item.id], hasVideo = item.id in state.videoIds, showFullText = true,
                        topic = state.topics.firstOrNull { it.topic.id == item.topicId }?.topic?.titleAr,
                        inlineVideo = item.remoteId?.let { state.videosOnDevice[it] }, playing = playing == item.id,
                        onPlay = { playing = if (playing == item.id) null else item.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter),
    horizontalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

/** One post of a list: its topic and kind, its title, its words when [showFullText], where it comes from, and what can be done with it. */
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
    topic: String? = null,
    /** The post's video, when it is on this phone; it plays inside the list. */
    inlineVideo: String? = null,
    playing: Boolean = false,
    onPlay: (() -> Unit)? = null,
) {
    val kind = if (hasVideo) typeLabel(ContentType.VIDEO) else itemKindLabel(item)
    val share = { ShareText.post(item, WorshipLibraryStore.library.value) }
    // Nothing but a title: the two signs stand beside it, and the card is much lower.
    if (media == null && inlineVideo == null && (!showFullText || item.bodyAr.isNullOrBlank() || item.bodyAr == item.titleAr)) {
        WaCard(modifier.clip(CardShape).clickable(onClickLabel = "فتح المنشور", onClick = onClick).testTag("post_title_card"), padding = PaddingValues(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (topic == null) kind else "$topic · $kind", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.label)
                    Text(item.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                }
                CopyShareIcons(item.titleAr, saved = favorite, onSave = onToggleFavorite, text = share)
            }
        }
        return
    }
    WaCard(
        modifier.clip(CardShape).clickable(onClickLabel = "فتح المنشور", onClick = onClick), label = topic ?: kind, aside = kind.takeIf { topic != null },
        padding = CardPaddingWithActions,
    ) {
        Text(item.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp).semantics { heading() })
        if (media?.kind == "IMAGE") {
            LocalImage(
                media.imagePath, contentDescription = null, maxPx = 720,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(160.dp).clip(FieldShape),
            )
        }
        if (onPlay != null && inlineVideo != null) {
            WaTextAction(if (playing) "إغلاق الفيديو" else "عرض الفيديو هنا", onClick = onPlay, icon = if (playing) WaIcons.Close else WaIcons.Play)
            if (playing) VideoPlayer(filePath = inlineVideo, modifier = Modifier.clip(FieldShape))
        }
        if (showFullText) {
            item.bodyAr?.takeIf { it.isNotBlank() && it != item.titleAr }?.let { PostText(it, Modifier.padding(top = 6.dp)) }
            val published by WorshipCatalog.state.collectAsStateWithLifecycle()
            published?.intentions?.firstOrNull { item.remoteId != null && item.remoteId in it.posts }?.let {
                Text(it.label + " · " + it.detail, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
            }
        }
        val audio = if (media?.kind == "AUDIO") media.durationSec?.let { "صوت " + formatDuration(it.toLong()) } ?: "صوت" else null
        val attached = media?.attachmentCount?.takeIf { it > 1 }?.let { WaDates.formatNumber(it.toLong()) + " مرفقات" }
        val meta = listOfNotNull(audio, attached, item.authorAr, item.sourceAr, item.referenceAr.takeUnless { showFullText && saysReference(item.bodyAr, it) }).filter { it.isNotBlank() }.distinct()
        if (meta.isNotEmpty()) WaHint(WaDates.textDigits(meta.joinToString(" · ")), Modifier.padding(top = 4.dp))
        CopyShareRow(item.titleAr, Modifier.padding(top = 4.dp), saved = favorite, onSave = onToggleFavorite, text = share)
    }
}

fun itemKindLabel(item: ContentItemEntity): String = if (PostFeed.isVideo(item, false)) typeLabel(ContentType.VIDEO) else typeLabel(item.typeEnum)

fun typeLabel(type: ContentType): String = when (type) {
    ContentType.ARTICLE -> "مقال"
    ContentType.QURAN_EXPLANATION -> "تفسير آية"
    ContentType.HADITH_EXPLANATION -> "شرح حديث"
    ContentType.VIDEO -> "فيديو"
}

/** The state is said in words and in the shape of the star, not by its colour alone. */
@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) = WaTopAction(
    if (favorite) WaIcons.StarFilled else WaIcons.Star, if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة", Modifier.testTag("favorite"),
    tint = if (favorite) WaTheme.colors.accent else WaTheme.colors.textSecondary, onClick = onClick,
)
