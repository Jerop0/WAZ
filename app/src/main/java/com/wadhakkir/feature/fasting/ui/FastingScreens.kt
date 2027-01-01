package com.wadhakkir.feature.fasting.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.WaNaskhSmallStyle
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.data.FastingGuide
import com.wadhakkir.feature.fasting.data.FastingLesson
import com.wadhakkir.feature.fasting.data.FastingSource
import com.wadhakkir.feature.fasting.domain.FastingMessages
import com.wadhakkir.feature.fasting.domain.OccasionGroup
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import java.time.LocalDate

/** The fasting card on Today. Asks; never assumes that the user fasts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingTodayCard(
    card: FastingCard,
    onIntend: (LocalDate) -> Unit,
    onNotNow: () -> Unit,
    onRemindMe: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    WaCard(Modifier.testTag("today_fasting"), label = "الصيام", padding = CardPaddingWithActions) {
        Text(card.message, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            card.askFor?.let { day ->
                WaPrimaryButton("ناوي أصوم", onClick = { onIntend(day) })
                if (!card.requested) WaTextAction("ذكّرني خلال نصف ساعة", onRemindMe)
            }
            WaTextAction("أسرار الصيام وقواعده", onOpenGuide)
            if (!card.fastingToday) WaTextAction("ليس الآن", onNotNow)
        }
    }
}

/** «أيام الصيام»: the month with its days, the one switch for all of them, then the meanings, the rules and the sources. */
@Composable
fun FastingGuideScreen(viewModel: FastingGuideViewModel, onBack: () -> Unit, onOpenRamadan: () -> Unit, onOpenLessons: (FastingPart) -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val month by viewModel.month.collectAsStateWithLifecycle()
    val sources = viewModel.sources
    fun of(topic: String) = sources.filter { it.topic == topic }

    WaScreen(title = "أيام الصيام", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            // Its place is kept from the first moment: a list that grows above what is seen stays where it was, and the page opened below the month.
            item(key = "month") { month?.let { FastingMonthCard(it, viewModel::step, viewModel::choose) } ?: WaLoading(Modifier.fillMaxWidth().height(420.dp)) }
            month?.let { m ->
                item(key = "chosen") {
                    FastingDayCard(m, m.chosen?.let { d -> (d.noFast?.sourceId ?: d.occasions.maxByOrNull { it.ordinal }?.sourceId)?.let { id -> sources.firstOrNull { it.id == id } } }, viewModel::intend, viewModel::remindEve)
                }
            }
            item(key = "settings") {
                Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                    WaRows {
                        WaSwitchRow(
                            "ذكّرني بها كلها", settings.enabled, Modifier.testTag("fasting_enabled"),
                            about = "نسألك مساءً: «تحب تصوم بكرة؟». إن أجبت بنعم، نذكّرك بعد الظهر وقبل المغرب. وإن أجبت بلا، نتركك.",
                        ) { viewModel.setEnabled(it) }
                    }
                    if (settings.enabled) {
                        SectionHeader("بأي الأيام نذكّرك؟")
                        WaRows {
                            OccasionGroup.entries.forEach { g -> WaSwitchRow(g.labelAr, g in settings.groups) { viewModel.setGroup(g, it) } }
                            WaSwitchRow("أيقظني للسحور", settings.beforeFajr, about = "تنبيه قبل الفجر بـ٤٥ دقيقة، في اليوم الذي نويت صيامه فقط.") { viewModel.setBeforeFajr(it) }
                        }
                    }
                    WaHint("بحسب التقويم الهجري وتعديلك له، ومواعيد رمضان المعتمدة لمنطقتك.")
                }
            }
            item(key = "lessons") {
                WaRows {
                    FastingPart.entries.forEach { part ->
                        WaLinkRow(part.titleAr, about = part.aboutAr, value = WaDates.formatNumber(part.of(viewModel.guide).size.toLong())) { onOpenLessons(part) }
                    }
                }
            }
            item(key = "virtues") { SourcesCard("فضل الصيام", of("VIRTUE")) }
            item(key = "days") {
                SourcesCard("أيام يُستحب صيامها", of("MONDAY_THURSDAY") + of("WHITE_DAYS") + of("ARAFAH") + of("ASHURA") + of("SHAWWAL") + of("DHUL_HIJJAH") + of("SHABAN"))
            }
            item(key = "meaning") {
                WaCard(label = "الصيام أكبر من ترك الطعام", padding = CardPaddingWithActions) {
                    of("CONDUCT").forEach { Quote(it) }
                    Lines("نصائح عملية", PRACTICAL) { ShareText.of("نصائح عملية للصائم", bullets(PRACTICAL)) }
                }
            }
            item(key = "intentions") {
                WaCard(label = "نوايا تستحضرها", padding = CardPaddingWithActions) {
                    Lines("معانٍ تستحضرها في قلبك، وليست ألفاظًا يلزم قولها.", FastingMessages.intentions) { ShareText.of("نوايا تستحضرها في الصيام", bullets(FastingMessages.intentions)) }
                }
            }
            item(key = "forbidden") { SourcesCard("أيام لا تُصام", of("FORBIDDEN")) }
            item(key = "ramadan") {
                WaCard(label = "استعد لرمضان من الآن", padding = CardPaddingWithActions) {
                    Lines(null, PREPARATION) { ShareText.of("استعد لرمضان من الآن", bullets(PREPARATION)) }
                    WaTextAction("خطتي لرمضان", onOpenRamadan)
                }
            }
        }
    }
}

@Composable
private fun Lines(about: String?, lines: List<String>, share: () -> String) {
    if (about != null) WaHint(about, Modifier.padding(top = 4.dp))
    lines.forEach { Text("· $it", style = WaReadingStyle, color = WaTheme.colors.textPrimary) }
    CopyShareRow(about ?: "هذه الخطوات", text = share)
}

/** The two lists of assets/fasting/guide.json, each on a page of its own. */
enum class FastingPart(val key: String, val titleAr: String, val aboutAr: String) {
    SECRETS("secrets", "أسرار الصيام", "لماذا نصوم؟ معانٍ تعيشها في يومك."),
    RULES("rules", "قواعد الصيام", "ما تحتاج أن تعرفه، مع الدليل."),
    ;

    fun of(guide: FastingGuide): List<FastingLesson> = if (this == SECRETS) guide.secrets else guide.rules
}

/** Each lesson with its evidence under it, so nothing has to be opened to know where it comes from. */
@Composable
fun FastingLessonsScreen(guide: FastingGuide, part: FastingPart, onBack: () -> Unit) {
    WaScreen(title = part.titleAr, onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "about") { WaHint(part.aboutAr) }
            items(part.of(guide), key = { it.titleAr }) { lesson ->
                WaCard(padding = CardPaddingWithActions) {
                    Text(lesson.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                    Text(lesson.textAr, style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp))
                    WaReadingText(if (lesson.quran) "﴿${lesson.evidenceAr}﴾" else "«${lesson.evidenceAr}»", Modifier.padding(top = 8.dp), style = if (lesson.quran) WaQuranReadingStyle else WaNaskhSmallStyle)
                    WaHint(WaDates.textDigits(lesson.citationAr), Modifier.padding(top = 3.dp))
                    CopyShareRow(lesson.titleAr) { ShareText.lesson(lesson) }
                }
            }
            if (part == FastingPart.RULES && guide.noteAr.isNotBlank()) item(key = "note") { WaHint(guide.noteAr) }
        }
    }
}

private fun bullets(lines: List<String>): String = lines.joinToString("\n") { "• $it" }

/** Practical advice, written for the app: not rulings and not hadith. */
private val PRACTICAL = listOf(
    "ابعد عن الغيبة، ولو بكلمة صغيرة.",
    "اصدق في كلامك ووعودك.",
    "لو غضبت، اسكت أو غيّر مكانك.",
    "غضّ بصرك عن ما لا يحل.",
    "تجنّب الجدال حتى لو كنت محقًا.",
    "قلّل وقت وسائل التواصل، واملأه بذكر أو قراءة.",
    "اقرأ ولو صفحة من القرآن.",
    "تصدّق، أو ساعد أحدًا اليوم.",
    "حافظ على الصلاة في وقتها، وأكثر من ذكر الله.",
)

private val PREPARATION = listOf(
    "صُم يومًا أو يومين في الأسبوع لتعتاد الصيام.",
    "اجعل لنفسك وردًا يوميًا من القرآن ولو قليلًا.",
    "ثبّت الصلوات الخمس في أوقاتها.",
    "صلِّ ولو ركعتين من الليل.",
    "عوّد يدك على الصدقة ولو بالقليل.",
    "جدّد التوبة، وابدأ بترك عادة سيئة واحدة.",
    "قلّل ما يشغلك عن العبادة.",
    "جدّد نيتك: أن يكون رمضان القادم أفضل رمضان مرّ عليك.",
)

@Composable
private fun SourcesCard(title: String, sources: List<FastingSource>) {
    if (sources.isEmpty()) return
    WaCard(label = title, padding = CardPaddingWithActions) { sources.forEach { Quote(it) } }
}

@Composable
private fun Quote(source: FastingSource) {
    WaReadingText("«${source.quoteAr}»", Modifier.padding(top = 6.dp), style = WaNaskhSmallStyle)
    WaHint(WaDates.textDigits(source.citationAr), Modifier.padding(top = 3.dp))
    CopyShareRow("هذا الحديث") { ShareText.narration(source) }
}
