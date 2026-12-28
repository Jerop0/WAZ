package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaNameStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.library.ui.FavoriteButton
import com.wadhakkir.feature.library.ui.QuotedAyahBlock
import com.wadhakkir.feature.library.ui.quotedLine
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/** One card of a name: [label] is the heading its post has, [source] the book that the words are from. */
internal data class NamePart(val label: String?, val text: String, val source: String? = null)

private const val EVIDENCE = "الدليل من القرآن"
private const val MEANING = "المعنى"

/** The posts of the names begin a paragraph with its heading, or give the heading a line of its own. */
private val HEADED = Regex(
    "^($EVIDENCE|$MEANING|ومن السنة|كيف نتعبد لله بهذا الاسم؟|أثره في حياتنا|في الصلاة|في الدعاء|في العمل والحياة اليومية):?\\s+(.+)$", RegexOption.DOT_MATCHES_ALL,
)
private val LINE_HEADED = Regex("^(تذكرة عملية|الدليل والمراجع)\\n(.+)$", RegexOption.DOT_MATCHES_ALL)

/** «جاء في تفسير السعدي (…): «…»»: the words first, then the name of the book under them. */
private val QUOTED_FROM = Regex("^جاء في ([^«:]+):\\s*(«.+»)$", RegexOption.DOT_MATCHES_ALL)

/** Every paragraph of the post, none left out and no word changed. */
internal fun namePartsOf(item: WorshipItem): List<NamePart> = buildList {
    NoticePage.ayahBeside(item)?.let { add(NamePart(EVIDENCE, it)) }
    val cited = item.sources.map { it.citation.trim() }.toSet()
    item.fullPost.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() && it != item.title }.forEach { paragraph ->
        val headed = HEADED.find(paragraph) ?: LINE_HEADED.find(paragraph)
        when {
            headed == null -> add(NamePart(MEANING.takeIf { none { p -> p.label == MEANING } }, paragraph))
            // The same references stand in the card of the sources.
            headed.groupValues[1] == "الدليل والمراجع" && headed.groupValues[2].lines().all { it.trim().removePrefix("•").trim() in cited } -> Unit
            else -> {
                val (label, text) = headed.destructured
                val quoted = if (label == MEANING) QUOTED_FROM.find(text) else null
                add(if (quoted == null) NamePart(label, text) else NamePart(label, quoted.groupValues[2], quoted.groupValues[1].trim()))
            }
        }
    }
    if (item.action.isNotBlank() && item.action !in item.fullPost) add(NamePart("تطبيق عملي", item.action))
}

/** A page for one of أسماء الله الحسنى. «السابق» and «التالي» walk through all of them. */
@Composable
internal fun NamePage(opened: WorshipItem, library: WorshipLibrary, onOpenItem: (String) -> Unit, onBack: () -> Unit, saved: SavedMarks) {
    val names = remember(library) { library.byCategory(opened.category) }
    var id by rememberSaveable(opened.id) { mutableStateOf(opened.id) }
    val at = names.indexOfFirst { it.id == id }.coerceAtLeast(0)
    val item = names[at]
    val parts = remember(item) { namePartsOf(item) }
    val mark = markOf(item)
    val scroll = rememberSaveable(id, saver = ScrollState.Saver) { ScrollState(0) }
    WaScreen(
        title = "أسماء الله الحسنى", onBack = onBack,
        actions = { if (mark != null) FavoriteButton(mark in saved.keys) { saved.toggle(mark) } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = WaTheme.spacing.screenGutter)) {
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(top = 4.dp, bottom = 12.dp).testTag("name_page"),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
            ) {
                WaCard(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)) {
                    Text(
                        item.title, style = WaNameStyle, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().testTag("name_title").semantics { heading() },
                    )
                    Text(
                        "${WaDates.formatNumber(at + 1L)} من ${WaDates.formatNumber(names.size.toLong())}", style = MaterialTheme.typography.labelSmall,
                        color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
                parts.forEach { Part(it) }
                WaCard(padding = CardPaddingWithActions) {
                    if (item.sources.isNotEmpty()) Sources(item)
                    CopyShareRow(item.title) { ShareText.worship(item) }
                }
                val related = item.related.mapNotNull(library.items::get)
                if (related.isNotEmpty()) {
                    SectionHeader("محتوى مرتبط")
                    WaRows { related.forEach { r -> WaLinkRow(r.title) { onOpenItem(r.id) } } }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WaSecondaryButton("السابق", onClick = { id = names[at - 1].id }, modifier = Modifier.weight(1f).testTag("name_previous"), enabled = at > 0)
                WaPrimaryButton("التالي", onClick = { id = names[at + 1].id }, modifier = Modifier.weight(1f).testTag("name_next"), enabled = at < names.lastIndex)
            }
        }
    }
}

@Composable
private fun Part(part: NamePart) {
    if (part.label == null) {
        WaHint(WaDates.textDigits(part.text))
        return
    }
    WaCard(label = part.label) {
        val quote = remember(part) { if (part.label == EVIDENCE) quotedLine(part.text) else null }
        if (quote != null) QuotedAyahBlock(quote, part.text, size = 25.sp) else WaReadingText(part.text, Modifier.padding(top = 3.dp))
        if (part.source != null) WaHint(part.source, Modifier.padding(top = 3.dp))
    }
}
