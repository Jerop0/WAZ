package com.wadhakkir.feature.quran.box

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadhakkir.core.designsystem.component.CardPadding
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaTabBar
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.component.waCardPart
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.ChipShape
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.library.ui.LocalImage
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafChoice
import com.wadhakkir.feature.quran.mushaf.MushafRow
import com.wadhakkir.feature.quran.mushaf.MushafState
import com.wadhakkir.feature.quran.mushaf.MushafViewModel
import com.wadhakkir.feature.quran.mushaf.MushafWord
import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.QuranTranslation
import com.wadhakkir.feature.quran.mushaf.QuranWork
import com.wadhakkir.feature.quran.mushaf.RuleName
import com.wadhakkir.feature.quran.ui.ayatCount
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.TextSharing

/** What the boxes can do with a place. A null action has no button. */
data class BoxActions(
    val onStep: (Int) -> Unit = {},
    val onPlace: (MushafChoice) -> Unit = {},
    val onBookmark: (MushafChoice) -> Unit = {},
    val onRepeat: (MushafChoice) -> Unit = {},
    val onColour: ((MushafChoice) -> Unit)? = null,
    val onNote: ((MushafChoice) -> Unit)? = null,
    val onShareAyah: ((MushafChoice) -> Unit)? = null,
    val isBookmarked: (MushafChoice) -> Boolean = { false },
)

private fun n(v: Int) = WaDates.formatNumber(v.toLong())

/** The index of quotations, for the ayat inside the texts. */
@Composable
private fun rememberQuotes(): QuranQuotes? {
    val context = LocalContext.current
    val quotes by produceState(QuranFile.quotes) { value = QuranFile.quotes(context) }
    return quotes
}

// ---- the small box -----------------------------------------------------------------------------------------------

/** The touched word, what the books say about it in four parts, and what can be done with it. */
@Composable
fun WordBox(book: MushafBook, state: MushafState, viewModel: MushafViewModel, actions: BoxActions, onPauseSigns: () -> Unit) {
    val at = state.choice ?: return
    val number = at.word ?: 1
    val word = book.layout.word(at.surah, at.ayah, number).orEmpty()
    val parts = BoxLines.PARTS.filter { BoxLines.isOn(BoxLine.Text(it), state.works?.on) }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = viewModel::close).clearAndSetSemantics { },
    )
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(CardShape).background(WaTheme.colors.card).border(1.dp, WaTheme.colors.border, CardShape)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}.testTag("word_box"),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                StepArrow(WaIcons.Back, "الكلمة السابقة", "word_previous", remember(at) { viewModel.hasWord(-1) }) { actions.onStep(-1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    LimitedTextSize(1.4f) {
                        Text(word, style = WaQuranReadingStyle.copy(fontSize = 32.sp), color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() }.testTag("box_the_word"))
                        Text("سورة ${book.name(at.surah)}، الآية ${n(at.ayah)}", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center)
                    }
                }
                StepArrow(WaIcons.Forward, "الكلمة التالية", "word_next", remember(at) { viewModel.hasWord(1) }) { actions.onStep(1) }
            }
            if (parts.size > 1) {
                WaTabBar(parts.map { it.labelAr }, parts.indexOf(state.work), Modifier.padding(horizontal = 14.dp).padding(top = 10.dp).testTag("box_parts")) { viewModel.openWork(parts[it]) }
            }
            // The box keeps its height while a text is on its way.
            var tall by remember { mutableStateOf(0) }
            val meaning = if (state.work == QuranWork.MEANING) rememberMeaning(book, state, at) else null
            val waits = if (meaning != null) meaning == WordMeaning.Loading else state.answers[state.work.id] == null
            val least = with(LocalDensity.current) { tall.toDp() }
            key(at, state.work) {
                Column(
                    Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = if (waits) maxOf(least, 110.dp) else 110.dp).onSizeChanged { if (!waits) tall = it.height }
                        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp).testTag("box_text_small"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val again = { viewModel.openWork(state.work) }
                    if (meaning != null) MeaningText(meaning, book, at, viewModel::chooseAt, again) else Answer(state.answers[state.work.id], again)
                    state.tajweed?.let { t ->
                        val rules = remember(at) { t.spans(MushafWord(at.surah, at.ayah, number, word, null)).map { it.rule }.distinctBy { it.nameAr } }
                        rules.forEach { RuleName(it, WaTheme.colors.card.run { red + green + blue < 1.5f }, WaTheme.colors.textSecondary) }
                    }
                    // A sign of pausing in the word says that it has a meaning.
                    remember(word) { PauseSigns.inside(word) }?.let { WaTextAction("علامة الوقف: ${it.nameAr}", onPauseSigns) }
                    if (state.noWordSound) WaHint("لا يوجد وقت لهذه الكلمة عند هذا القارئ. استمع إلى الآية كاملة من «المزيد».")
                }
            }
            HorizontalDivider(color = WaTheme.colors.border)
            Actions(state, at, viewModel, actions, repeat = false)
        }
    }
}

/** An arrow to the word beside this one. At the end of the Quran its place stays empty, so the word does not move. */
@Composable
private fun StepArrow(icon: ImageVector, label: String, tag: String, shown: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp)) {
        if (shown) IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) { Icon(icon, contentDescription = label, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(23.dp)) }
    }
}

@Composable
private fun rememberMeaning(book: MushafBook, state: MushafState, at: MushafChoice): WordMeaning =
    remember(at, state.answers, state.works) { WordMeanings.of(state.answers, state.works?.on, book.layout.words(at.surah, at.ayah), at.word ?: 1) }

@Composable
private fun Actions(state: MushafState, at: MushafChoice, viewModel: MushafViewModel, actions: BoxActions, repeat: Boolean) {
    Row(Modifier.fillMaxWidth().background(WaTheme.colors.card).padding(horizontal = 6.dp, vertical = 4.dp)) {
        val each = Modifier.weight(1f)
        Action(QuranIcons.Listen, "استمع", each.testTag("box_listen"), viewModel::hear)
        if (repeat) Action(QuranIcons.Repeat, "كرّر", each) { actions.onRepeat(at) }
        val saved = actions.isBookmarked(at)
        Action(if (saved) WaIcons.BookmarkFilled else WaIcons.Bookmark, "فاصل", each.testTag("box_bookmark")) { actions.onBookmark(at) }
        actions.onColour?.let { Action(QuranIcons.Pen, "تلوين", each) { it(at) } }
        actions.onNote?.let { Action(QuranIcons.Note, "تعليق", each) { it(at) } }
        if (!repeat) Action(QuranIcons.More, "المزيد", each.testTag("box_more"), viewModel::more)
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
        LimitedTextSize(1.15f) { Text(label, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textPrimary, maxLines = 1, softWrap = false) }
    }
}

/** The text as its source sent it, whole, and the name of its book. Null: on its way. */
@Composable
private fun Answer(answer: NoteAnswer?, onAgain: () -> Unit) {
    when (answer) {
        null -> Coming()
        NoteAnswer.Silent -> WaTextAction("تعذّر التحميل، حاول مرة أخرى", onAgain, Modifier.testTag("text_again"))
        NoteAnswer.Nothing -> Text("لا يوجد هنا شيء في هذا الكتاب.", style = WaReadingStyle, color = WaTheme.colors.textSecondary)
        is NoteAnswer.Found -> {
            Written(answer.note.text)
            BookName(
                listOf(answer.note.book, answer.note.publisher.takeIf { it.startsWith("QuranEnc") }.orEmpty(), answer.note.version.takeIf { it.isNotBlank() }?.let { "النسخة ${WaDates.digits(it)}" }.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" · "),
            )
        }
    }
}

@Composable
private fun Coming() = Text("جارٍ التحميل…", style = WaReadingStyle, color = WaTheme.colors.textSecondary)

@Composable
private fun BookName(text: String) = Text(text, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))

/** A text of a source. «القراءات» has a block for each group of readers: their names, and under them what they read. */
@Composable
private fun Written(source: String) {
    val quotes = rememberQuotes()
    val accent = WaTheme.colors.accent
    val quiet = WaTheme.colors.textSecondary
    val ring = WaTheme.colors.ring
    val blocks = remember(source) { SourceText.blocks(source).let { b -> if (b.any { it.kind != SourceText.BlockKind.TEXT }) b else listOf(SourceText.Block(SourceText.BlockKind.TEXT, source.trim())) } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        blocks.forEachIndexed { i, b ->
            when (b.kind) {
                SourceText.BlockKind.SECTION -> {
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = WaTheme.colors.border)
                    Text(b.text, style = MaterialTheme.typography.labelLarge, color = accent, modifier = Modifier.semantics { heading() })
                }
                SourceText.BlockKind.NAMES -> Text(b.text, style = WaReadingStyle, color = accent, modifier = Modifier.padding(top = if (i > 0) 6.dp else 0.dp))
                SourceText.BlockKind.TEXT -> Text(remember(b, quotes, accent, quiet, ring) { SourceText.styled(b.text, quotes, accent, quiet, ring) }, style = WaReadingStyle, color = WaTheme.colors.textPrimary)
            }
        }
    }
}

/** «المعنى»: this word in its books, or, when no book explains it, the meaning of the whole ayah under its own title. */
@Composable
private fun MeaningText(meaning: WordMeaning, book: MushafBook, at: MushafChoice, onWord: (MushafChoice) -> Unit, onAgain: () -> Unit) {
    when (meaning) {
        WordMeaning.Loading -> Coming()
        WordMeaning.Offline -> {
            Text("افتح الإنترنت مرة واحدة لتحميل المعنى", style = WaReadingStyle, color = WaTheme.colors.textSecondary)
            WaTextAction("حاول مرة أخرى", onAgain, Modifier.testTag("text_again"))
        }
        WordMeaning.Empty -> Text("لا يوجد هنا شيء في هذا الكتاب.", style = WaReadingStyle, color = WaTheme.colors.textSecondary)
        is WordMeaning.Own -> {
            meaning.texts.forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = WaTheme.colors.border)
                t.phrase?.let { Text(it, style = WaReadingStyle, color = WaTheme.colors.accent) }
                Written(t.text)
                BookName(t.book)
            }
            if (meaning.incomplete) WaTextAction("كتاب آخر لم يُحمَّل. حاول مرة أخرى", onAgain, Modifier.testTag("text_again"))
        }
        is WordMeaning.OfAyah -> {
            Text("معنى الآية", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent, modifier = Modifier.semantics { heading() })
            Written(meaning.note.text)
            BookName(meaning.note.book)
            if (meaning.others.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = WaTheme.colors.border)
                Others(meaning.others, book.layout.words(at.surah, at.ayah), at, onWord)
            }
        }
    }
}

/** The words of this ayah that have an entry. One that was not found in the ayah opens its meaning here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Others(entries: List<MeaningEntry>, words: List<String>, at: MushafChoice, onWord: (MushafChoice) -> Unit) {
    var open by remember(entries) { mutableStateOf<MeaningEntry?>(null) }
    WaHint("كلمات لها شرح في هذه الآية")
    FlowRow(Modifier.fillMaxWidth().testTag("other_words"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEach { e ->
            val place = e.places.firstOrNull()
            // As the Mushaf writes it, when it stands there.
            val name = if (place == null) e.phrase.ifEmpty { "شرح" } else words.subList(place.first - 1, place.last).joinToString(" ")
            WaChip(name, open === e, role = Role.Button, style = if (place == null) null else WaQuranReadingStyle.copy(fontSize = 20.sp)) {
                if (place != null) onWord(at.copy(word = place.first)) else open = if (open === e) null else e
            }
        }
    }
    open?.let { Written(it.text) }
}

// ---- the full box ------------------------------------------------------------------------------------------------

/** Everything about a place: the surah, the page, the ayah and the word. */
@Composable
fun FullBox(book: MushafBook, state: MushafState, viewModel: MushafViewModel, actions: BoxActions) {
    val at = state.choice ?: return
    val context = LocalContext.current
    var wide by rememberSaveable { mutableStateOf(false) }
    var languages by remember { mutableStateOf(false) }
    val lines = remember(state.tab, at.surah, state.answers, state.works) { BoxLines.shown(BoxLines.of(state.tab, at.surah), state.answers, state.works?.on) }
    val chosen = lines.firstOrNull { it.id == state.line[state.tab] } ?: lines.firstOrNull()
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = viewModel::close).clearAndSetSemantics { },
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(if (wide) 1f else 0.9f)
                .clip(if (wide) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(WaTheme.colors.page)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}.testTag("full_box"),
        ) {
            Column((if (wide) Modifier.statusBarsPadding() else Modifier).padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 12.dp)) {
                LimitedTextSize(1.4f) { WaSegments(BoxTab.entries.map { it.labelAr }, state.tab.ordinal, Modifier.testTag("box_tabs")) { viewModel.openTab(BoxTab.entries[it]) } }
                if (lines.size > 1) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        lines.forEach { line -> WaChip(line.labelAr, line.id == chosen?.id, Modifier.testTag("line_${line.id}"), role = Role.Tab) { viewModel.openLine(line) } }
                    }
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = WaTheme.spacing.screenGutter, vertical = 10.dp),
            ) {
                item(key = "place") {
                    when (state.tab) {
                        BoxTab.SURAH -> SurahHead(book, at)
                        BoxTab.PAGE -> PageHead(book, at, viewModel)
                        BoxTab.AYAH -> AyahHead(book, at, actions.onShareAyah)
                        BoxTab.WORD -> WordHead(book, state, at, viewModel)
                    }
                }
                if (chosen != null) {
                    if (chosen is BoxLine.Count) counted(state.occurrences, book, actions.onPlace) else item(key = "text_${chosen.id}") {
                        WaCard(Modifier.padding(top = WaTheme.spacing.cards).testTag("box_text"), label = chosen.labelAr) {
                            Column(Modifier.padding(top = 3.dp)) {
                                if (chosen is BoxLine.Translation) {
                                    val mine = state.works?.translations?.firstOrNull { it.key == state.translation }
                                    WaTextAction(mine?.title ?: "اختر لغة الترجمة", { languages = true }, Modifier.testTag("pick_translation"))
                                    if (state.translation != null) Answer(state.answers[chosen.id]) { viewModel.openLine(chosen) }
                                } else if (chosen == BoxLines.MEANING) {
                                    MeaningText(rememberMeaning(book, state, at), book, at, viewModel::chooseAt) { viewModel.openLine(chosen) }
                                } else {
                                    val place = (state.answers[chosen.id] as? NoteAnswer.Found)?.takeIf { chosen is BoxLine.Text && chosen.work == QuranWork.PLACE }
                                    if (place != null) {
                                        MapLink(place.note.text)
                                        WaHint(place.note.book, Modifier.padding(top = 4.dp))
                                    } else if (chosen is BoxLine.Text && chosen.work == QuranWork.PICTURE && state.picture != null) {
                                        LocalImage(state.picture.path, "صورة الكلمة", Modifier.fillMaxWidth().heightIn(max = 320.dp), contentScale = ContentScale.Fit)
                                        (state.answers[chosen.id] as? NoteAnswer.Found)?.let { WaHint(it.note.book, Modifier.padding(top = 4.dp)) }
                                    } else {
                                        Answer(state.answers[chosen.id]) { viewModel.openLine(chosen) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = WaTheme.colors.border)
            Row(Modifier.fillMaxWidth().background(WaTheme.colors.card), horizontalArrangement = Arrangement.SpaceEvenly) {
                Tool(WaIcons.Close, "إغلاق", "box_close", viewModel::close)
                val shared = {
                    val found = chosen?.let { state.answers[it.id] } as? NoteAnswer.Found
                    val texts = when {
                        chosen == BoxLines.MEANING -> textsOf(WordMeanings.of(state.answers, state.works?.on, book.layout.words(at.surah, at.ayah), at.word ?: 1))
                        // An address (of a picture or a map) is not a text.
                        found == null || chosen is BoxLine.Text && (chosen.work == QuranWork.PICTURE || chosen.work == QuranWork.PLACE) -> emptyList()
                        else -> listOf(withBook(chosen?.labelAr.orEmpty(), found.note.text, found.note.book))
                    }
                    textOf(book, at, state.tab, texts)
                }
                Tool(WaIcons.Share, "مشاركة", "box_share") { context.startActivity(TextSharing.chooser(shared())) }
                Tool(WaIcons.Copy, "نسخ", "box_copy") { TextSharing.copy(context, shared()) }
                Tool(WaIcons.Back, "السابق", "box_previous") { actions.onStep(-1) }
                Tool(WaIcons.Forward, "التالي", "box_next") { actions.onStep(1) }
                Tool(QuranIcons.Expand, if (wide) "تصغير" else "ملء الشاشة", "box_wide") { wide = !wide }
            }
            HorizontalDivider(color = WaTheme.colors.border)
            Box(Modifier.background(WaTheme.colors.card).navigationBarsPadding()) { Actions(state, at, viewModel, actions, repeat = true) }
        }
    }
    if (languages) Languages(state.works?.translations.orEmpty(), state.translation, { languages = false; viewModel.setTranslation(it) }) { languages = false }
}

@Composable
private fun Tool(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) { Icon(icon, contentDescription = label, tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp)) }
}

/** The place, then the text that is open with its book: never a text without its source. */
private fun textOf(book: MushafBook, at: MushafChoice, tab: BoxTab, texts: List<String>): String {
    val head = when (tab) {
        BoxTab.SURAH -> "سورة ${book.name(at.surah)}"
        BoxTab.PAGE -> "الصفحة ${n(book.pageOf(at.surah, at.ayah))} من المصحف"
        BoxTab.AYAH -> "﴿${book.quran[at.surah - 1][at.ayah - 1]}﴾\n[سورة ${book.name(at.surah)}، الآية ${n(at.ayah)}]"
        BoxTab.WORD -> "«${at.word?.let { book.layout.word(at.surah, at.ayah, it) }.orEmpty()}»\n[سورة ${book.name(at.surah)}، الآية ${n(at.ayah)}]"
    }
    return (listOf(head) + texts + ShareText.SIGNATURE).joinToString("\n\n")
}

private fun withBook(label: String, text: String, source: String) = "$label:\n${SourceText.plain(text)}\n\nالمصدر: $source"

/** The meaning with the name of each book; the meaning of an ayah is called so. */
private fun textsOf(meaning: WordMeaning): List<String> = when (meaning) {
    is WordMeaning.Own -> meaning.texts.map { withBook(it.phrase?.let { p -> "معنى «$p»" } ?: "المعنى", it.text, it.book) }
    is WordMeaning.OfAyah -> listOf(withBook("معنى الآية", meaning.note.text, meaning.note.book))
    else -> emptyList()
}

@Composable
private fun SurahHead(book: MushafBook, at: MushafChoice) = WaCard {
    Text(book.title(at.surah), style = com.wadhakkir.core.designsystem.theme.WaNaskhFocusStyle, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
    WaHint("السورة ${n(at.surah)} · ${ayatCount(book.index.suraAyahCounts[at.surah - 1])} · تبدأ من الصفحة ${n(book.index.pageForSura(at.surah))}", Modifier.align(Alignment.CenterHorizontally))
}

@Composable
private fun PageHead(book: MushafBook, at: MushafChoice, viewModel: MushafViewModel) = WaCard {
    val page = book.pageOf(at.surah, at.ayah)
    val surahs = remember(page) { book.layout.page(page).let { p -> (p.words.map { it.surah } + p.rows.filterIsInstance<MushafRow.Title>().map { it.surah }).distinct().sorted() } }
    Text("الصفحة ${n(page)}", style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
    WaHint((if (surahs.size > 1) "فيها السور: " else "فيها سورة: ") + surahs.joinToString("، ") { book.name(it) })
    WaPrimaryButton("استمع إلى الصفحة", { viewModel.voice.page(page) }, Modifier.fillMaxWidth().padding(top = 10.dp))
}

@Composable
private fun AyahHead(book: MushafBook, at: MushafChoice, onShare: ((MushafChoice) -> Unit)?) = WaCard(padding = if (onShare == null) CardPadding else CardPaddingWithActions) {
    val ring = WaTheme.colors.ring
    val words = book.quran[at.surah - 1][at.ayah - 1]
    Text(remember(at, ring) { buildAnnotatedString { ayah(words, at.ayah, ring) } }, style = WaQuranReadingStyle.copy(fontSize = 25.sp), color = WaTheme.colors.textPrimary)
    WaHint("سورة ${book.name(at.surah)}، الآية ${n(at.ayah)} · الصفحة ${n(book.pageOf(at.surah, at.ayah))}")
    if (onShare != null) WaTextAction("شارك الآية صورة أو نصًا", { onShare(at) }, Modifier.testTag("share_ayah"), icon = WaIcons.Share)
}

@Composable
private fun WordHead(book: MushafBook, state: MushafState, at: MushafChoice, viewModel: MushafViewModel) = WaCard {
    val number = at.word ?: 1
    val count = book.layout.wordCount(at.surah, at.ayah)
    val accent = WaTheme.colors.accent
    // The word with its neighbours, so that it is known where it stands.
    val around = remember(at, accent) {
        buildAnnotatedString {
            for (w in (number - 4).coerceAtLeast(1)..(number + 3).coerceAtMost(count)) {
                val text = book.layout.word(at.surah, at.ayah, w).orEmpty()
                if (w == number) withStyle(SpanStyle(color = accent)) { append(text) } else append(text)
                append(" ")
            }
        }
    }
    val quran: TextStyle = WaQuranReadingStyle
    Text(around, style = quran.copy(fontSize = 21.sp), color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(book.layout.word(at.surah, at.ayah, number).orEmpty(), style = quran.copy(fontSize = 54.sp), color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WaPrimaryButton("اسمعها", { viewModel.hearWord(at, slowly = false) }, Modifier.weight(1f).testTag("hear_word"))
        WaSecondaryButton("ببطء، للتعلّم", { viewModel.hearWord(at, slowly = true) }, Modifier.weight(1f).testTag("hear_slowly"))
    }
    if (state.noWordSound) WaHint("لا يوجد وقت لهذه الكلمة عند هذا القارئ. استمع إلى الآية كاملة.", Modifier.padding(top = 8.dp))
}

private fun LazyListScope.counted(found: Occurrences?, book: MushafBook, onPlace: (MushafChoice) -> Unit) {
    item(key = "count") {
        WaCard(Modifier.padding(vertical = WaTheme.spacing.cards), label = "مرات تكرارها") {
            Column(Modifier.padding(top = 4.dp)) {
                when {
                    found == null -> Text("جارٍ العدّ…", style = WaReadingStyle, color = WaTheme.colors.textSecondary)
                    else -> Text("وردت بهذه الحروف نفسها ${n(found.places.size)} ${if (found.places.size % 100 in 3..10) "مرات" else "مرة"}.", style = WaReadingStyle, color = WaTheme.colors.textPrimary)
                }
            }
        }
    }
    if (found != null) itemsIndexed(found.places, key = { i, _ -> "o$i" }) { i, p ->
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { onPlace(p) }.waCardPart(i == 0, i == found.places.lastIndex).heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(book.layout.word(p.surah, p.ayah, p.word ?: 1).orEmpty(), style = WaQuranReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            Text("${book.name(p.surah)} ${n(p.ayah)}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}

/** The book of places gives a point on the earth. It opens in the phone's own map, and only on a touch. */
@Composable
private fun MapLink(text: String) {
    val spot = remember(text) { PlaceOnMap.of(text) }
    if (spot == null) { WaHint("لا يوجد مكان محدد لهذه الكلمة."); return }
    val context = LocalContext.current
    WaTextAction("افتحها على الخريطة", { open(context, spot) }, icon = WaIcons.Pin)
}

private fun open(context: Context, spot: Pair<Double, Double>) {
    val address = "geo:${spot.first},${spot.second}?q=${spot.first},${spot.second}"
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun Languages(all: List<QuranTranslation>, mine: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var words by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text("لغة الترجمة", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WaSearchField(words, "اسم اللغة أو المترجم", { words = it })
                if (all.isEmpty()) WaHint("تعذّر التحميل، حاول مرة أخرى")
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    val shown = all.filter { words.isBlank() || words.trim() in it.title || it.language.equals(words.trim(), ignoreCase = true) }
                    itemsIndexed(shown, key = { _, t -> t.key }) { _, t ->
                        Text(
                            t.title, style = MaterialTheme.typography.bodyLarge, color = if (t.key == mine) WaTheme.colors.accent else WaTheme.colors.textPrimary,
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(t.key) }.heightIn(min = 52.dp).padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}
