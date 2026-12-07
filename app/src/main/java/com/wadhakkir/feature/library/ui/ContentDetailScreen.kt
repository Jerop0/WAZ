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
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.data.GeneralStream
import com.wadhakkir.feature.reminder.domain.PostDeliverySummary
import com.wadhakkir.feature.reminder.domain.RepeatReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** This device's delivery facts for the post, plus whether it is still waiting in the deferred queue. */
data class LocalDeliveryInfo(val summary: PostDeliverySummary, val pendingReleaseAtMs: Long?)

class ContentDetailViewModel(
    repo: ContentLibraryRepository,
    id: Long,
    private val stream: GeneralStream? = null,
) : ViewModel() {
    val item: StateFlow<ContentItemEntity?> =
        repo.item(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _delivery = MutableStateFlow<LocalDeliveryInfo?>(null)
    val delivery: StateFlow<LocalDeliveryInfo?> = _delivery.asStateFlow()

    init {
        val s = stream
        if (s != null) {
            viewModelScope.launch {
                val row = item.filterNotNull().first()
                _delivery.value = LocalDeliveryInfo(s.deliverySummaryOf(row.stablePostId), s.pendingReleaseOf(row.stablePostId))
            }
        }
    }
}

@Composable
fun ContentDetailScreen(viewModel: ContentDetailViewModel, onBack: () -> Unit) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    val delivery by viewModel.delivery.collectAsStateWithLifecycle()
    WaScreen(title = item?.titleAr ?: "", onBack = onBack) { padding ->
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
            delivery?.let { d -> LocalDeliveryCard(d, it) }
        }
    }
}

/**
 * «سجل التذكير على هذا الجهاز»: only what THIS phone recorded. The server's publication history is a
 * different thing and lives in the dashboard; nothing here is estimated.
 */
@Composable
private fun LocalDeliveryCard(d: LocalDeliveryInfo, item: ContentItemEntity) {
    val s = d.summary
    WaCard {
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            Text("سجل التذكير على هذا الجهاز", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
            val lines = buildList {
                add("مرات الظهور المسجّلة هنا: ${WaDates.formatNumber(s.deliveries.toLong())}")
                s.lastDeliveredAtMs?.let { add("آخر ظهور: ${WaDates.formatFullDate(it)}") }
                add("مراجعة المنشور الحالية: ${WaDates.formatNumber(item.postRevision.toLong())}")
                s.lastRepostEventId?.let { add("آخر ظهور كان بسبب إعادة إرسال من المحرر (${it.take(8)})") }
                add(
                    d.pendingReleaseAtMs?.let { "في قائمة الانتظار حتى ${WaDates.formatFullDate(it)}" }
                        ?: "ليس في قائمة انتظار الإشعارات",
                )
                s.repeats.forEach { r ->
                    add(
                        "تكرار ${WaDates.formatFullDate(r.atMs)}: " + when (r.reason) {
                            RepeatReason.EXPLICIT_REPOST -> "أعاد المحرر إرساله (حدث إرسال جديد)."
                            RepeatReason.RECYCLED_AFTER_COOLDOWN -> "لم يتوفر محتوى جديد فأُعيد بعد انتهاء فترة التهدئة."
                            RepeatReason.LAST_RESORT_REPEAT -> "أُعيد قبل انتهاء فترة التهدئة (سلوك إصدار سابق من التطبيق؛ لم يعد يحدث)."
                        },
                    )
                }
                if (s.historyMayBeTruncated) add("سجلّ هذا الجهاز غير مكتمل لما قبل تاريخ معيّن (إصدار سابق كان يحتفظ بآخر ٤٠٠ إشعار فقط، أو مضت سنة)؛ قد تكون مرات أقدم غير مسجّلة.")
            }
            lines.forEach { line -> Text(line, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary) }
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
