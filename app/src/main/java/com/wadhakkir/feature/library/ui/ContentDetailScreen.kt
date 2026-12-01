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
import com.wadhakkir.core.media.VideoPlayer
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ContentDetailViewModel(repo: ContentLibraryRepository, id: Long) : ViewModel() {
    val item: StateFlow<ContentItemEntity?> =
        repo.item(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun ContentDetailScreen(viewModel: ContentDetailViewModel, onBack: () -> Unit) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    WaScreen(title = item?.titleAr ?: "", onBack = onBack) { padding ->
        val it = item
        if (it == null) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            Text(it.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary)

            if (it.typeEnum == ContentType.VIDEO) {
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

            if (!it.referenceAr.isNullOrBlank()) {
                Text(it.referenceAr, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (!it.bodyAr.isNullOrBlank()) {
                WaCard { Text(it.bodyAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }
            }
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
            Text(typeLabel(it.typeEnum), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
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
                "فيديو خارجي على يوتيوب — يُفتح خارج التطبيق ويتطلب اتصالاً بالإنترنت.",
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
