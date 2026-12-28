package com.wadhakkir.feature.fasting.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSwitchRow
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
    WaCard(Modifier.padding(horizontal = WaTheme.spacing.screenGutter).testTag("today_fasting")) {
        Text("الصيام", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.accent)
        Text(card.message, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            card.askFor?.let { day ->
                WaSecondaryButton("ناوي أصوم", onClick = { onIntend(day) })
                if (!card.requested) TextButton(onClick = onRemindMe) { Text("ذكّرني خلال نصف ساعة") }
            }
            TextButton(onClick = onOpenGuide) { Text("أسرار الصيام وقواعده") }
            if (!card.fastingToday) TextButton(onClick = onNotNow) { Text("ليس الآن") }
        }
    }
}

/** «الصيام»: its meanings and rules first, then the reminder of the days, the days themselves and their sources. */
@Composable
fun FastingGuideScreen(viewModel: FastingGuideViewModel, onBack: () -> Unit, onOpenRamadan: () -> Unit, onOpenLessons: (FastingPart) -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val upcoming by viewModel.upcoming.collectAsStateWithLifecycle()
    val sources = viewModel.sources
    fun of(topic: String) = sources.filter { it.topic == topic }

    WaScreen(title = "الصيام", onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = 32.dp)) {
            item(key = "lessons") {
                Column {
                    FastingPart.entries.forEach { part ->
                        WaLinkRow(part.titleAr, value = WaDates.formatNumber(part.of(viewModel.guide).size.toLong())) { onOpenLessons(part) }
                    }
                }
            }
            item(key = "settings") {
                Column(Modifier.padding(top = 18.dp)) {
                    WaSwitchRow(
                        "ذكّرني بأيام الصيام المستحبة", settings.enabled, Modifier.testTag("fasting_enabled"),
                        about = "نسألك مساءً: «تحب تصوم بكرة؟». إن أجبت بنعم، نذكّرك بعد الظهر وقبل المغرب. وإن أجبت بلا، نتركك.",
                    ) { viewModel.setEnabled(it) }
                    if (settings.enabled) {
                        WaHint("بأي الأيام نذكّرك؟", Modifier.padding(top = 12.dp))
                        OccasionGroup.entries.forEach { g -> WaSwitchRow(g.labelAr, g in settings.groups) { viewModel.setGroup(g, it) } }
                        WaSwitchRow("أيقظني للسحور", settings.beforeFajr, about = "تنبيه قبل الفجر بـ٤٥ دقيقة، في اليوم الذي نويت صيامه فقط.") { viewModel.setBeforeFajr(it) }
                    }
                }
            }
            item(key = "upcoming") {
                WaCard(Modifier.padding(top = 18.dp)) {
                    SectionHeader("الأيام القادمة")
                    if (upcoming.isEmpty()) WaHint("لا توجد مناسبة صيام في الأيام الثلاثين القادمة ضمن اختياراتك.")
                    upcoming.take(8).forEach { u ->
                        Text(
                            "${WaDates.formatDayFull(u.date.toEpochDay())}: ${u.labels.joinToString("، ")}",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
                        )
                    }
                    WaHint("بحسب التقويم الهجري وتعديلك له، ومواعيد رمضان المعتمدة لمنطقتك.", Modifier.padding(top = 6.dp))
                }
            }
            item(key = "virtues") { SourcesCard("فضل الصيام", of("VIRTUE")) }
            item(key = "days") {
                SourcesCard("أيام يُستحب صيامها", of("MONDAY_THURSDAY") + of("WHITE_DAYS") + of("ARAFAH") + of("ASHURA") + of("SHAWWAL") + of("DHUL_HIJJAH") + of("SHABAN"))
            }
            item(key = "meaning") {
                WaCard {
                    SectionHeader("الصيام أكبر من ترك الطعام")
                    of("CONDUCT").forEach { Quote(it) }
                    Lines("نصائح عملية", PRACTICAL) { ShareText.of("نصائح عملية للصائم", bullets(PRACTICAL)) }
                }
            }
            item(key = "intentions") {
                WaCard {
                    SectionHeader("نوايا تستحضرها")
                    Lines("معانٍ تستحضرها في قلبك، وليست ألفاظًا يلزم قولها.", FastingMessages.intentions) { ShareText.of("نوايا تستحضرها في الصيام", bullets(FastingMessages.intentions)) }
                }
            }
            item(key = "forbidden") { SourcesCard("أيام لا تُصام", of("FORBIDDEN")) }
            item(key = "ramadan") {
                WaCard {
                    SectionHeader("استعد لرمضان من الآن")
                    Lines(null, PREPARATION) { ShareText.of("استعد لرمضان من الآن", bullets(PREPARATION)) }
                    TextButton(onClick = onOpenRamadan) { Text("خطتي لرمضان", style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }
}

@Composable
private fun Lines(about: String?, lines: List<String>, share: () -> String) {
    if (about != null) WaHint(about, Modifier.padding(top = 8.dp))
    lines.forEach { Text("· $it", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }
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
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = 32.dp)) {
            item(key = "about") { WaHint(part.aboutAr, Modifier.padding(vertical = 8.dp)) }
            items(part.of(guide), key = { it.titleAr }) { lesson ->
                WaCard {
                    Text(lesson.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                    Text(lesson.textAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    WaReadingText(if (lesson.quran) "﴿${lesson.evidenceAr}﴾" else "«${lesson.evidenceAr}»", Modifier.padding(top = 10.dp), color = WaTheme.colors.accent)
                    WaHint(lesson.citationAr)
                    CopyShareRow(lesson.titleAr) { ShareText.lesson(lesson) }
                }
            }
            if (part == FastingPart.RULES && guide.noteAr.isNotBlank()) item(key = "note") { WaHint(guide.noteAr, Modifier.padding(vertical = 12.dp)) }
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
    WaCard {
        SectionHeader(title)
        sources.forEach { Quote(it) }
    }
}

@Composable
private fun Quote(source: FastingSource) {
    Spacer(Modifier.height(WaTheme.spacing.sm))
    WaReadingText("«${source.quoteAr}»")
    WaHint(source.citationAr)
    CopyShareRow("هذا الحديث") { ShareText.narration(source) }
}
