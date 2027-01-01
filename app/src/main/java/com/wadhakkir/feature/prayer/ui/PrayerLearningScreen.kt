package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.theme.WaNaskhSmallStyle
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository
import com.wadhakkir.feature.prayer.data.PrayerProof
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The four distinct concepts, kept separate and in order (never merged into one list). */
val PRAYER_CATEGORIES: List<Pair<String, String>> = listOf(
    "prayer_conditions" to "شروط الصلاة",
    "prayer_pillars" to "أركان الصلاة",
    "prayer_obligations" to "واجبات الصلاة",
    "prayer_sunan" to "سنن الصلاة",
)

@Composable
fun PrayerLearningScreen(onBack: () -> Unit, onOpenCategory: (String) -> Unit) {
    WaScreen(title = "تعلّم أحكام الصلاة", onBack = onBack) { padding ->
        WaCards(padding) {
            WaHint("أربعة أبواب منفصلة. القوائم وفق المذهب الحنبلي؛ وقد تختلف الأحكام والأعداد بين المذاهب.")
            WaRows { PRAYER_CATEGORIES.forEach { (id, title) -> WaLinkRow(title) { onOpenCategory(id) } } }
        }
    }
}

/** As it is copied and shared: the whole text, then its place. Null while the Quran is being read. */
private fun proofText(proof: PrayerProof, quran: List<List<String>>?): String? = when (proof) {
    is PrayerProof.OfQuran -> quran?.let { "﴿${it[proof.surah - 1][proof.ayah - 1]}﴾\n[سورة ${proof.name}، الآية ${WaDates.digits(proof.ayah.toString())}]" }
    is PrayerProof.OfHadith -> "«${proof.text}»\n[${proof.book}، رقم ${WaDates.digits(proof.number.toString())}]"
}

/** «الدليل» under a point: each proof with its own place. A point without one says that it waits. */
@Composable
private fun Proofs(proofs: List<PrayerProof>, quran: List<List<String>>?) {
    val line = WaTheme.colors.border
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).drawBehind {
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - 2.dp.toPx() else 2.dp.toPx()
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
        }.padding(start = 16.dp),
    ) {
        if (proofs.isEmpty()) {
            WaHint("الدليل يُراجع")
            return@Column
        }
        Text("الدليل", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.label)
        proofs.forEach { proof ->
            when (proof) {
                is PrayerProof.OfQuran -> {
                    quran?.let { WaReadingText(it[proof.surah - 1][proof.ayah - 1], Modifier.padding(top = 4.dp), style = WaQuranReadingStyle) }
                    WaHint("سورة ${proof.name}، الآية ${WaDates.digits(proof.ayah.toString())}")
                }
                is PrayerProof.OfHadith -> {
                    WaReadingText("«${proof.text}»", Modifier.padding(top = 4.dp), style = WaNaskhSmallStyle)
                    WaHint("${proof.book}، رقم ${WaDates.digits(proof.number.toString())}")
                }
            }
        }
    }
}

@Composable
fun PrayerLearningCategoryScreen(repository: PrayerLearningRepository, categoryId: String, onBack: () -> Unit) {
    val lesson = remember(categoryId) { repository.lesson(categoryId) }
    val context = LocalContext.current
    val quran by produceState<List<List<String>>?>(null) { value = withContext(Dispatchers.Default) { QuranFile.read(context) } }
    WaScreen(title = lesson?.title ?: "أحكام الصلاة", onBack = onBack) { padding ->
        if (lesson == null || lesson.items.isEmpty()) {
            WaEmptyState(icon = WaIcons.Mosque, title = "غير متوفر", body = "تعذّر تحميل هذا الدرس.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "head") {
                WaCard(label = lesson.title, aside = WaDates.formatNumber(lesson.items.size.toLong())) {
                    if (lesson.school.isNotBlank()) {
                        Text("المذهب: ${lesson.school}", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (lesson.note.isNotBlank()) WaHint(lesson.note, Modifier.padding(top = 4.dp))
                }
            }
            items(lesson.items.size, key = { it }) { i ->
                val item = lesson.items[i]
                val proofs = repository.proofs[lesson.id to item].orEmpty()
                WaCard(Modifier.testTag("lesson_$i"), padding = CardPaddingWithActions) {
                    Text(WaDates.formatNumber(i + 1L) + ". " + item, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                    Proofs(proofs, quran)
                    CopyShareRow(item) {
                        ShareText.of(lesson.title, (listOf(item) + proofs.mapNotNull { proofText(it, quran) }).joinToString("\n\n"), listOf(listOf(lesson.source, lesson.school).filter { it.isNotBlank() }.joinToString(" — ")))
                    }
                }
            }
            item(key = "proofs") { WaHint("الأدلة من القرآن وصحيحي البخاري ومسلم، ونص الأحاديث من الموسوعة الحديثية hdith.com. اختيارها لم يراجعه أحد من أهل العلم بعد.") }
            if (lesson.source.isNotBlank()) item(key = "src") { WaHint("المصدر: ${WaDates.textDigits(lesson.source)}") }
        }
    }
}
