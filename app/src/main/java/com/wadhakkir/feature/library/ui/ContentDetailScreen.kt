package com.wadhakkir.feature.library.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.DivineNames
import com.wadhakkir.core.media.VideoPlayer
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.data.GeneralStream
import com.wadhakkir.feature.reminder.domain.PostDeliverySummary
import com.wadhakkir.feature.reminder.domain.RepeatReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ContentDetailViewModel(
    repo: ContentLibraryRepository,
    id: Long,
    private val onDownloadVideo: ((String) -> Unit)? = null,
) : ViewModel() {
    private val repoRef = repo
    val item: StateFlow<ContentItemEntity?> =
        repo.item(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** This post's uploaded video (metadata + local state), observed so a finished download shows at once. */
    val video: StateFlow<ContentMediaEntity?> = combine(item, repo.observeMedia()) { row, media ->
        row?.remoteId?.let { rid -> media.firstOrNull { it.postId == rid && it.kind == "VIDEO" } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val videoPosts = repo.observeMedia().map { media ->
        media.filter { it.kind == "VIDEO" }.map { it.postId }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun downloadVideo(mediaId: String) { onDownloadVideo?.invoke(mediaId) }

    /** Optional image/audio attachments in their order, each with its local media state. */
    val attachments: StateFlow<List<Pair<com.wadhakkir.feature.content.data.ContentAttachmentEntity, ContentMediaEntity?>>> =
        combine(item, repo.observeAttachments(), repo.observeMedia()) { row, atts, media ->
            val rid = row?.remoteId ?: return@combine emptyList<Pair<com.wadhakkir.feature.content.data.ContentAttachmentEntity, ContentMediaEntity?>>()
            val byId = media.associateBy { it.mediaId }
            atts.filter { it.postId == rid }.sortedBy { it.sortOrder }.map { it to byId[it.mediaId] }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Starred by the user (by stable post id). */
    val favorite: StateFlow<Boolean> = combine(item, repoRef.favoriteKeys()) { row, favs -> row != null && row.stablePostId in favs }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Published posts of the same topic (never archived or deleted ones, never this post). */
    val related: StateFlow<List<ContentItemEntity>> = item.filterNotNull()
        .flatMapLatest { row -> if (row.status == ContentStatus.PUBLISHED) repoRef.related(row) else kotlinx.coroutines.flow.flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleFavorite() {
        val row = item.value ?: return
        viewModelScope.launch { repoRef.toggleFavorite(row.stablePostId) }
    }
}

@Composable
fun ContentDetailScreen(viewModel: ContentDetailViewModel, onBack: () -> Unit, onOpenItem: (Long) -> Unit = {}) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    val video by viewModel.video.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()
    val favorite by viewModel.favorite.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val videoPosts by viewModel.videoPosts.collectAsStateWithLifecycle()
    WaScreen(
        title = item?.titleAr ?: "",
        onBack = onBack,
        actions = {
            if (item?.status == ContentStatus.PUBLISHED) {
                androidx.compose.material3.IconButton(onClick = viewModel::toggleFavorite) {
                    androidx.compose.material3.Icon(
                        if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                        tint = if (favorite) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
            }
        },
    ) { padding ->
        val it = item
        if (it == null) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        if (it.status != ContentStatus.PUBLISHED) {
            // Archived, unpublished or permanently deleted on the server: an old notification or link
            // may still point here, but the content is no longer shown.
            Column(Modifier.fillMaxSize().padding(padding).padding(WaTheme.spacing.md)) {
                WaCard {
                    Text(
                        if (it.status == ContentStatus.DELETED) "حُذف هذا المحتوى ولم يعد متاحًا." else "لم يعد هذا المحتوى متاحًا حاليًا.",
                        style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
                    )
                }
            }
            return@WaScreen
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            Text(it.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary)

            val uploaded = video
            if (uploaded != null) {
                UploadedVideo(uploaded, onDownload = { viewModel.downloadVideo(uploaded.mediaId) })
            } else if (it.typeEnum == ContentType.VIDEO) {
                val assetPath = it.videoAssetPath
                val url = it.videoUrl
                when {
                    // Bundled clip: plays offline, in-app.
                    assetPath != null -> VideoPlayer(assetPath = assetPath)
                    // External reference (e.g. YouTube): opened outside the app, never embedded
                    // or claimed as bundled/offline.
                    !url.isNullOrBlank() -> ExternalVideoCard(url = url)
                }
            }

            if (attachments.isNotEmpty()) {
                PostAttachments(attachments, onDownload = viewModel::downloadVideo)
            }

            if (!it.referenceAr.isNullOrBlank()) {
                Text(it.referenceAr, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (!it.bodyAr.isNullOrBlank()) {
                WaCard { Text(it.bodyAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }
            }
            Text(
                DivineNames.line(it.titleAr + " " + it.bodyAr.orEmpty(), it.id, it.remoteId),
                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.accent,
            )
            val attribution = listOfNotNull(
                it.authorAr?.let { a -> "الكاتب/العالم: $a" },
                it.sourceAr?.let { s -> "المصدر: $s" },
                it.gradeAr?.let { g -> "الدرجة: $g" },
            )
            if (attribution.isNotEmpty()) {
                WaCard {
                    attribution.forEachIndexed { i, line ->
                        if (i > 0) Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(line, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                    }
                }
            }
            Text(if (uploaded != null) "فيديو" else itemKindLabel(it), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
            if (related.isNotEmpty()) {
                Text("منشورات ذات صلة", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                related.forEach { r -> ContentItemCard(r, onClick = { onOpenItem(r.id) }, hasVideo = com.wadhakkir.feature.content.data.PostFeed.isVideo(r, r.remoteId?.let { id -> id in videoPosts } == true)) }
            }

        }
    }
}

/** The post's uploaded video: plays from the verified local file, otherwise shows its real state. */
@Composable
private fun UploadedVideo(media: ContentMediaEntity, onDownload: () -> Unit) {
    val path = media.localPath
    if (media.state == MediaState.DOWNLOADED && path != null && java.io.File(path).isFile) {
        VideoPlayer(filePath = path)
        return
    }
    WaCard {
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            Text(
                when (media.state) {
                    MediaState.DOWNLOADING -> "جارٍ تنزيل الفيديو… النص متاح الآن."
                    MediaState.FAILED -> "تعذّر تنزيل الفيديو. يمكنك المحاولة مرة أخرى."
                    else -> "الفيديو غير منزَّل على هذا الجهاز. النص متاح دون اتصال."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textSecondary,
            )
            if (media.state != MediaState.DOWNLOADING) {
                WaPrimaryButton(text = "تنزيل الآن (${(media.sizeBytes / 1_000_000).coerceAtLeast(1)} م.ب تقريبًا)", onClick = onDownload)
                Text("يبدأ التنزيل عند وجود اتصال بالإنترنت.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
    }
}

/**
 * Honest affordance for an EXTERNAL video reference (e.g. YouTube). We never embed it or claim
 * it is bundled/offline — we clearly say it opens outside the app and needs the internet, then
 * launch the viewer's browser/YouTube via an ACTION_VIEW intent.
 */
@Composable
private fun ExternalVideoCard(url: String) {
    val context = LocalContext.current
    WaCard {
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            Text(
                "يتطلب اتصالًا بالإنترنت.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textSecondary,
            )
            WaPrimaryButton(
                text = "فتح الفيديو على يوتيوب",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
    }
}
