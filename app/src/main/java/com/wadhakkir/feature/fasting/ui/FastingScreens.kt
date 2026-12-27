package com.wadhakkir.feature.fasting.ui

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.data.FastingLesson
import com.wadhakkir.feature.fasting.data.FastingSource
import com.wadhakkir.feature.fasting.domain.FastingMessages
import com.wadhakkir.feature.fasting.domain.OccasionGroup
import java.time.ZoneId

/** The fasting card on Today. Asks; never assumes that the user fasts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingTodayCard(
    card: FastingCard,
    onIntend: (java.time.LocalDate) -> Unit,
    onNotNow: () -> Unit,
    onRemindMe: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    WaCard(Modifier.testTag("today_fasting")) {
        Text("الصيام", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(card.message, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            card.askFor?.let { day ->
                WaPrimaryButton("ناوي أصوم", onClick = { onIntend(day) })
                if (!card.requested) OutlinedButton(onClick = onRemindMe) { Text("ذكّرني خلال نصف ساعة") }
            }
            TextButton(onClick = onOpenGuide) { Text("أسرار الصيام وقواعده") }
            if (!card.fastingToday) TextButton(onClick = onNotNow) { Text("ليس الآن") }
        }
    }
}

@Composable
fun FastingGuideScreen(viewModel: FastingGuideViewModel, onBack: () -> Unit, onOpenRamadan: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val upcoming by viewModel.upcoming.collectAsStateWithLifecycle()
    val sources = viewModel.sources
    fun of(topic: String) = sources.filter { it.topic == topic }

    WaScreen(title = "الصيام", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, top = WaTheme.spacing.sm, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "secrets") { LessonsCard("أسرار الصيام", "لماذا نصوم؟ معانٍ تعيشها في يومك.", viewModel.guide.secrets) }
            item(key = "rules") { LessonsCard("قواعد الصيام", "ما تحتاج أن تعرفه، مع الدليل. اضغط على القاعدة لترى دليلها.", viewModel.guide.rules, viewModel.guide.noteAr) }
            item(key = "settings") {
                WaCard {
                    SectionHeader("إعدادات تذكير الصيام")
                    ToggleRow("ذكّرني بأيام الصيام المستحبة", settings.enabled, Modifier.testTag("fasting_enabled")) { viewModel.setEnabled(it) }
                    Hint("نسألك مساءً: «تحب تصوم بكرة؟». إن أجبت بنعم، نذكّرك بعد الظهر وقبل المغرب. وإن أجبت بلا، نتركك.")
                    if (settings.enabled) {
                        Text("بأي الأيام نذكّرك؟", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
                        OccasionGroup.entries.forEach { g ->
                            ToggleRow(g.labelAr, g in settings.groups) { viewModel.setGroup(g, it) }
                        }
                        ToggleRow("أيقظني للسحور", settings.beforeFajr) { viewModel.setBeforeFajr(it) }
                        Hint("تنبيه قبل الفجر بـ٤٥ دقيقة، في اليوم الذي نويت صيامه فقط.")
                    }
                }
            }
            item(key = "upcoming") {
                WaCard {
                    SectionHeader("الأيام القادمة")
                    if (upcoming.isEmpty()) Hint("لا توجد مناسبة صيام في الأيام الثلاثين القادمة ضمن اختياراتك.")
                    upcoming.take(8).forEach { u ->
                        Text(
                            "${WaDates.formatFullDate(u.date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())}: ${u.labels.joinToString("، ")}",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
                        )
                    }
                    Hint("بحسب التقويم الهجري وتعديلك له، ومواعيد رمضان المعتمدة لمنطقتك.")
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
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Text("نصائح عملية", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
                    PRACTICAL.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary) }
                    CopyShareRow("نصائح عملية") { ShareText.of("نصائح عملية للصائم", bullets(PRACTICAL)) }
                }
            }
            item(key = "intentions") {
                WaCard {
                    SectionHeader("نوايا تستحضرها")
                    Hint("معانٍ تستحضرها في قلبك، وليست ألفاظًا يلزم قولها.")
                    FastingMessages.intentions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary) }
                    CopyShareRow("نوايا الصيام") { ShareText.of("نوايا تستحضرها في الصيام", bullets(FastingMessages.intentions)) }
                }
            }
            item(key = "forbidden") { SourcesCard("أيام لا تُصام", of("FORBIDDEN")) }
            item(key = "ramadan") {
                WaCard {
                    SectionHeader("استعد لرمضان من الآن")
                    PREPARATION.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary) }
                    CopyShareRow("الاستعداد لرمضان") { ShareText.of("استعد لرمضان من الآن", bullets(PREPARATION)) }
                    TextButton(onClick = onOpenRamadan) { Text("خطتي لرمضان") }
                }
            }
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
    WaCard {
        SectionHeader(title)
        sources.forEach { Quote(it) }
    }
}

@Composable
private fun Quote(source: FastingSource) {
    Spacer(Modifier.height(WaTheme.spacing.sm))
    Text("«${source.quoteAr}»", style = WaReadingStyle, color = WaTheme.colors.textPrimary)
    Text(source.citationAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
    CopyShareRow("هذا الحديث") { ShareText.narration(source) }
}

/** Short lessons one under the other; a tap opens the evidence of one, so the page stays easy to read. */
@Composable
private fun LessonsCard(title: String, about: String, lessons: List<FastingLesson>, note: String = "") {
    if (lessons.isEmpty()) return
    var open by rememberSaveable(title) { mutableStateOf(-1) }
    WaCard {
        SectionHeader(title)
        Hint(about)
        lessons.forEachIndexed { i, lesson ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            Column(Modifier.fillMaxWidth().clickable { open = if (open == i) -1 else i }.padding(vertical = WaTheme.spacing.sm)) {
                Text(lesson.titleAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(lesson.textAr, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                if (open == i) {
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    if (lesson.quran) {
                        Text("﴿${lesson.evidenceAr}﴾", style = WaQuranReadingStyle.copy(color = WaTheme.colors.textPrimary))
                    } else {
                        Text("«${lesson.evidenceAr}»", style = WaReadingStyle, color = WaTheme.colors.textPrimary)
                    }
                    Text(lesson.citationAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                } else {
                    Text("الدليل", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                CopyShareRow(lesson.titleAr) { ShareText.lesson(lesson) }
            }
        }
        if (note.isNotBlank()) Hint(note)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = WaTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
