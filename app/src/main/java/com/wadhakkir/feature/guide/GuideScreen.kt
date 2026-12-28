package com.wadhakkir.feature.guide

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.media.VideoPlayer
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.alerts.AlertSettingsScreen
import com.wadhakkir.feature.alerts.AlertSettingsViewModel
import com.wadhakkir.feature.alerts.Late
import com.wadhakkir.feature.alerts.PhoneAccess
import com.wadhakkir.feature.alerts.SoundActions
import com.wadhakkir.feature.alerts.SoundPicker
import com.wadhakkir.feature.alerts.rememberSoundPreview
import com.wadhakkir.feature.azkar.ui.AzkarReadScreen
import com.wadhakkir.feature.azkar.ui.AzkarReadViewModel
import com.wadhakkir.feature.hadith.ui.HadithSearchContent
import com.wadhakkir.feature.hadith.ui.HadithSearchState
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.notice.ui.NoticeWindow
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.prayer.ui.PrayerTrackerScreen
import com.wadhakkir.feature.prayer.ui.PrayerTrackerViewModel
import com.wadhakkir.feature.worship.data.WorshipLibraryStore

/** The seven things a new user asks about. [route] is the page its button opens. */
enum class GuideCard(val titleAr: String, val textAr: String, val buttonAr: String, val route: String) {
    CITY("مدينتك", "اختر مدينتك مرة واحدة، فتُحسب مواقيت الصلاة كل يوم وحدها.", "افتح الصلاة", "prayer_tracker"),
    COUNT("عدد التنبيهات", "هادئ: عند دخول الوقت فقط. معتاد: قبل الصلاة وعند وقتها. مخصص: كل صلاة وحدها.", "افتح الأذان والإشعارات", "notifications"),
    SOUND("الصوت", "يبدأ التطبيق بدون صوت. اختر نغمة هادئة، أو الأذان، أو صوتًا من هاتفك، واستمع قبل أن تختار.", "اختر الصوت", "notifications"),
    NOTICE("عرض المنشور", "اضغط «عرض المنشور» في الإشعار، فتقرأ النص كاملًا فوق ما كنت فيه، ثم أغلقه وتابع.", "افتح مكتبة العبادة", "worship_hub"),
    ADHKAR("الأذكار", "ذكر واحد في كل صفحة. اضغط في أي مكان لتعدّ، ثم يأتي الذكر التالي وحده.", "افتح الأذكار", "adhkar"),
    HADITH("البحث في الأحاديث", "اكتب كلمات من الحديث، أو اسأل «هل يصح؟» لترى أحكام العلماء كما قالوها. يحتاج إلى الإنترنت.", "ابحث في الأحاديث", "hadith_search"),
    LATE("ماذا تفعل إن تأخر إشعار؟", "بعض الهواتف تؤخّر الإشعارات لتوفير البطارية. آخر صفحة الإشعارات يريك ما تفعل بالترتيب.", "افتح الخطوات", "notifications"),
}

/** What the pictures need. They are the pages of the app itself, drawn small, so they can never show an old version of it. */
class GuidePictures(
    val prayer: @Composable () -> PrayerTrackerViewModel,
    val alerts: @Composable () -> AlertSettingsViewModel,
    val adhkar: @Composable () -> AzkarReadViewModel,
    val catalog: AdhanCatalog,
)

/** Recorded on the test device (tools/device/guide_video.py): no voice, with captions, and it never plays by itself. */
const val GUIDE_VIDEO = "guide/guide.mp4"

/** «كيف أستخدم التطبيق؟» */
@Composable
fun GuideScreen(pictures: GuidePictures?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val assets = LocalContext.current.assets
    val hasVideo = remember { runCatching { assets.open(GUIDE_VIDEO).close() }.isSuccess }
    WaScreen(title = "كيف أستخدم التطبيق؟", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("guide"),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            if (hasVideo) item(key = "video") {
                WaCard(Modifier.testTag("guide_video"), label = "شاهد في دقيقة واحدة") {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                        // The words under the picture are part of the film, so its shape is that of the file.
                        Box(Modifier.width(260.dp).clip(FieldShape)) { VideoPlayer(assetPath = GUIDE_VIDEO, aspectRatio = 540f / 1200f) }
                    }
                }
            }
            itemsIndexed(GuideCard.entries, key = { _, card -> card.name }) { i, card ->
                WaCard(Modifier.testTag("guide_${card.name}")) {
                    Text(
                        "${WaDates.formatNumber(i + 1L)}. ${card.titleAr}", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    WaHint(card.textAr, Modifier.padding(bottom = 10.dp))
                    if (pictures != null) SmallPage(onClick = { onOpen(card.route) }) { Picture(card, pictures) }
                    WaSecondaryButton(card.buttonAr, onClick = { onOpen(card.route) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun Picture(card: GuideCard, pictures: GuidePictures) {
    when (card) {
        GuideCard.CITY -> PrayerTrackerScreen(pictures.prayer(), onBack = {})
        GuideCard.COUNT -> AlertSettingsScreen(pictures.alerts(), onBack = {}, onOpenFasting = {})
        GuideCard.SOUND -> {
            val settings = remember { AdhanSettings() }
            SoundPicker(
                settings.at, SoundMoment.AT, settings, pictures.catalog, rememberSoundPreview(), SoundActions(onSound = {}),
                Modifier.padding(horizontal = WaTheme.spacing.screenGutter, vertical = 16.dp),
            )
        }
        GuideCard.NOTICE -> {
            val library by WorshipLibraryStore.library.collectAsStateWithLifecycle()
            val page = remember(library) {
                library?.let { l -> NoticeSample.of(l)?.let { NoticePage.of(l, it, NoticeSample.TITLE, "٣:٤٢", emptyList()) } }
            }
            if (page != null) NoticeWindow(page, onClose = {}, onOpenApp = {})
        }
        GuideCard.ADHKAR -> AzkarReadScreen(pictures.adhkar(), onBack = {})
        GuideCard.HADITH -> HadithSearchContent(HadithSearchState(), startWords = "من دل على خير")
        GuideCard.LATE -> {
            val context = LocalContext.current
            Column(Modifier.padding(horizontal = WaTheme.spacing.screenGutter, vertical = 16.dp)) { Late(remember { PhoneAccess.read(context) }) }
        }
    }
}

private val PageWidth = 390.dp
private val PageHeight = 500.dp

/** The upper part of a page at its real size, drawn small. It is a picture: a tap anywhere on it opens the page itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmallPage(onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Box(Modifier.fillMaxWidth().clip(shape).border(1.dp, WaTheme.colors.border, shape).clearAndSetSemantics { }) {
        Layout(
            content = { Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.safeDrawing)) { content() } },
        ) { measurables, constraints ->
            val width = PageWidth.roundToPx()
            val height = PageHeight.roundToPx()
            val scale = minOf(1f, SCALE * constraints.maxWidth / width)
            val page = measurables.first().measure(Constraints.fixed(width, height))
            layout(constraints.maxWidth, (height * scale).toInt()) {
                page.placeWithLayer(((constraints.maxWidth - width * scale) / 2).toInt(), 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
        // Over the picture, so nothing inside it can be tapped or scrolled.
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick))
    }
}

private const val SCALE = 0.72f
