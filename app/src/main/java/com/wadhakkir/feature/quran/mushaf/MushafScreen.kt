package com.wadhakkir.feature.quran.mushaf

import androidx.compose.runtime.key
import androidx.core.view.WindowCompat
import android.content.ContextWrapper
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.wadhakkir.core.data.prefs.QURAN_TEXT_SIZES
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.box.BoxActions
import com.wadhakkir.feature.quran.box.FullBox
import com.wadhakkir.feature.quran.box.QuranIcons
import com.wadhakkir.feature.quran.box.WordBox
import com.wadhakkir.feature.quran.find.QuranQuarters
import com.wadhakkir.feature.quran.memorise.HiddenPage
import com.wadhakkir.feature.quran.memorise.RevealBy
import com.wadhakkir.feature.quran.voice.PlayerBar
import com.wadhakkir.feature.quran.voice.VoiceState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Where the page leads. An action that is null has no page yet, and its button is not shown. [painted] are the colours the
 * person gave to words and ayat.
 */
data class MushafActions(
    val onBack: () -> Unit = {},
    val onIndex: () -> Unit = {},
    val onSearch: () -> Unit = {},
    /** «القارئ والتكرار», for the ayat of this page. */
    val onVoices: (page: Int) -> Unit = {},
    val onPauseSigns: () -> Unit = {},
    val onReferences: () -> Unit = {},
    val onPlan: (() -> Unit)? = null,
    val onMarks: (() -> Unit)? = null,
    val onTest: ((page: Int) -> Unit)? = null,
    /** Null: the plain bookmark of an ayah, as in 1.1.0. */
    val onBookmark: ((MushafChoice?, page: Int) -> Unit)? = null,
    val onColour: ((MushafChoice) -> Unit)? = null,
    val onNote: ((MushafChoice) -> Unit)? = null,
    val onShareAyah: ((MushafChoice) -> Unit)? = null,
    /** A page stayed open: the plan of the day may count it. */
    val onRead: (page: Int) -> Unit = {},
    val painted: List<Pair<MushafChoice, Color>> = emptyList(),
    /** The bookmarked ayat («24:5») and pages. Null: the plain bookmarks of 1.1.0. */
    val bookmarkedAyat: Set<String>? = null,
    val bookmarkedPages: Set<Int> = emptySet(),
)

@Composable
fun MushafScreen(viewModel: MushafViewModel, actions: MushafActions, hideAtStart: Boolean = false) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voice by viewModel.voice.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    // The screen stays on while the Mushaf is open.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // The clock and the battery stand on the paper, which may be light while the app is dark.
    val dark = state.paper.colors.dark
    DisposableEffect(view, dark) {
        var from = view.context
        while (from is ContextWrapper && from !is Activity) from = from.baseContext
        val bar = (from as? Activity)?.let { WindowCompat.getInsetsController(it.window, view) }
        val before = bar?.isAppearanceLightStatusBars
        bar?.isAppearanceLightStatusBars = !dark
        onDispose { if (before != null) bar?.isAppearanceLightStatusBars = before }
    }
    val book = state.book
    if (book == null) {
        Box(Modifier.fillMaxSize().background(state.paper.colors.bg)) { WaLoading() }
        return
    }
    Pages(book, state, voice, viewModel, actions, hideAtStart)
    BackHandler(enabled = state.box != BoxKind.NONE, onBack = viewModel::close)
}

@Composable
private fun Pages(book: MushafBook, state: MushafState, voice: VoiceState, viewModel: MushafViewModel, actions: MushafActions, hideAtStart: Boolean) {
    val colors = state.paper.colors
    val type = rememberMushafType()
    val scope = rememberCoroutineScope()
    var bars by rememberSaveable { mutableStateOf(true) }
    var letters by rememberSaveable { mutableStateOf(false) }
    /** «للحفظ»: the hidden page, while it is on. */
    var hiding by remember { mutableStateOf(if (hideAtStart) HiddenPage(book.layout.page(state.startPage).words) else null) }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.bg).testTag("mushaf")) {
        // An open book: the odd page on the right.
        val two = !state.flowing && (maxWidth > maxHeight || maxWidth >= 720.dp)
        val each = if (two) 2 else 1
        // One page and two pages count differently, so each way has a pager of its own. The turned phone shows the page that was open.
        val pager = key(each) { rememberPagerState(initialPage = MushafSpread.at(state.page, each)) { MushafSpread.count(each) } }
        fun goTo(page: Int) { scope.launch { pager.animateScrollToPage(MushafSpread.at(page, each)) } }
        LaunchedEffect(pager, each) {
            snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { at ->
                val first = MushafSpread.first(at, each)
                viewModel.opened(first)
                actions.onRead(first)
                hiding = hiding?.let { old -> spread(book, first, each).let { words -> if (old.words == words) old else HiddenPage(words, old.by) } }
            }
        }
        // The page turns with the recitation, unless a box is open.
        val recitedPage = voice.now?.takeIf { voice.playing }?.let { book.pageOf(it.surah, it.ayah.coerceAtLeast(1)) }
        LaunchedEffect(recitedPage) { if (recitedPage != null && state.box == BoxKind.NONE && MushafSpread.at(recitedPage, each) != pager.currentPage) pager.animateScrollToPage(MushafSpread.at(recitedPage, each)) }

        val recited = voice.now?.takeIf { !it.isBasmala }?.let { MushafChoice(it.surah, it.ayah, it.word ?: voice.word) }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val page = MushafSpread.first(pager.currentPage, each)
            if (bars) TopBar(book, state, page, colors, actions, viewModel::turnNight) else PlaceLine(book, page, colors)
            Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { i ->
                if (state.flowing) {
                    FlowingPage(book, i + 1, state, recited, colors, viewModel::choose, viewModel::chooseAyah) { bars = !bars }
                } else {
                    val scroll = rememberScrollState()
                    Row(Modifier.fillMaxSize().padding(horizontal = 11.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        for (n in i * each + 1..i * each + each) Box(Modifier.weight(1f)) {
                            if (n <= MushafLayout.PAGES) {
                                val hidden = hiding
                                MushafPageView(
                                    book, n, type, colors, choice = state.choice, recited = recited, tajweed = state.tajweed, marks = actions.painted,
                                    hidden = { hidden != null && hidden.hides(it) },
                                    onWord = { if (hidden != null) hiding = hidden.next() else viewModel.choose(it) },
                                    onAyahNumber = { if (hidden != null) hiding = hidden.next() else viewModel.chooseAyah(it) },
                                    onEmpty = { if (hidden != null) hiding = hidden.next() else bars = !bars },
                                    scroll = scroll,
                                )
                            }
                        }
                    }
                }
            }
            // Over the page and never beside it, so that the page keeps its size and place.
            val tajweed = state.tajweed
            if (tajweed != null && state.legend && bars && hiding == null && voice.now == null && !state.flowing) {
                Legend(tajweed, colors, Modifier.align(Alignment.BottomCenter)) { viewModel.setLegend(false) }
            }
            }
            val hidden = hiding
            when {
                // Never two bars: the player and the hiding take the place of the reading bar.
                hidden != null -> HidingBar(hidden, colors, { hiding = it }) { hiding = null }
                voice.now != null -> PlayerBar(voice, viewModel.voice, book, colors, onVoices = { actions.onVoices(page) }, onHide = { viewModel.voice.close(); hiding = HiddenPage(spread(book, page, each)) })
                bars -> ReadingBar(state, page, colors, viewModel, actions, onLetters = { letters = true }, onHide = { hiding = HiddenPage(spread(book, page, each)) })
                else -> Spacer(Modifier.navigationBarsPadding())
            }
        }
        val box = BoxActions(
            onStep = { by -> viewModel.step(by)?.let(::goTo) }, onPlace = { at -> viewModel.close(); goTo(book.pageOf(at.surah, at.ayah)) },
            onColour = actions.onColour, onNote = actions.onNote, onShareAyah = actions.onShareAyah,
            onBookmark = { at -> actions.onBookmark?.invoke(at, book.pageOf(at.surah, at.ayah)) ?: viewModel.toggleBookmark(at) },
            isBookmarked = { at -> "${at.surah}:${at.ayah}" in (actions.bookmarkedAyat ?: state.bookmarks) },
            onRepeat = { at -> viewModel.close(); actions.onVoices(book.pageOf(at.surah, at.ayah)) },
        )
        when (state.box) {
            BoxKind.SMALL -> WordBox(book, state, viewModel, box, actions.onPauseSigns)
            BoxKind.FULL -> FullBox(book, state, viewModel, box)
            BoxKind.NONE -> Unit
        }
    }
    if (letters) LettersDialog(state, viewModel) { letters = false }
}

private fun n(v: Int) = WaDates.formatNumber(v.toLong())

/** The words of the open page, or of both pages. */
private fun spread(book: MushafBook, first: Int, each: Int): List<MushafWord> =
    (first until first + each).filter { it <= MushafLayout.PAGES }.flatMap { book.layout.page(it).words }

private fun surahOf(book: MushafBook, page: Int): Int =
    book.layout.page(page).let { p -> p.rows.filterIsInstance<MushafRow.Title>().firstOrNull()?.surah ?: p.words.first().surah }

/** «٢٤ النور», the page, and the juz: one thin line. */
@Composable
private fun PlaceLine(book: MushafBook, page: Int, colors: QuranColors) {
    val surah = remember(page) { surahOf(book, page) }
    LimitedTextSize(1.3f) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 4.dp).testTag("mushaf_line")) {
            val style = MaterialTheme.typography.labelSmall
            Text("${n(surah)} ${book.name(surah)}", style = style, color = colors.text2, modifier = Modifier.weight(1f))
            Text(n(page), style = style, color = colors.text2)
            Text("الجزء ${n(book.index.juzForPage(page))}", style = style, color = colors.text2, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** Back to القرآن, the place, and the search. */
@Composable
private fun TopBar(book: MushafBook, state: MushafState, page: Int, colors: QuranColors, actions: MushafActions, onNight: () -> Unit) {
    val surah = remember(page) { surahOf(book, page) }
    val juz = book.index.juzForPage(page)
    val hizb = remember(page, state.quarters) { state.quarters.takeIf { it.isNotEmpty() }?.let { q -> book.layout.page(page).words.first().let { QuranQuarters.at(q, it.surah, it.ayah).hizb } } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onBack, modifier = Modifier.testTag("mushaf_back")) { Icon(WaIcons.Back, contentDescription = "رجوع إلى القرآن", tint = colors.text2) }
        LimitedTextSize(1.3f) {
            Column(Modifier.weight(1f).testTag("mushaf_place"), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${n(surah)} ${book.name(surah)} · الصفحة ${n(page)}", style = MaterialTheme.typography.bodySmall, color = colors.text, textAlign = TextAlign.Center)
                Text(
                    listOfNotNull("الجزء ${n(juz)}", hizb?.let { "الحزب ${n(it)}" }, "صفحة ${n(page - book.index.pageForJuz(juz) + 1)} من الجزء").joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = colors.text2, textAlign = TextAlign.Center,
                )
            }
        }
        IconButton(onClick = onNight, modifier = Modifier.testTag("mushaf_night")) {
            Icon(if (colors.dark) QuranIcons.Sun else WaIcons.Moon, contentDescription = if (colors.dark) "ورق النهار" else "ورق الليل", tint = colors.action)
        }
        IconButton(onClick = actions.onSearch) { Icon(WaIcons.Search, contentDescription = "ابحث في القرآن", tint = colors.text2) }
    }
}

@Composable
private fun ReadingBar(state: MushafState, page: Int, colors: QuranColors, viewModel: MushafViewModel, actions: MushafActions, onLetters: () -> Unit, onHide: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    val book = state.book ?: return
    Row(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp).testTag("reading_bar")) {
        val each = Modifier.weight(1f)
        BarItem(QuranIcons.Listen, "استمع", colors, each.testTag("bar_listen")) { viewModel.hear() }
        val first = book.index.firstAyahOf(page)
        val saved = if (actions.bookmarkedAyat == null) "${first.first}:${first.second}" in state.bookmarks else page in actions.bookmarkedPages
        BarItem(if (saved) WaIcons.BookmarkFilled else WaIcons.Bookmark, "فاصل", colors, each.testTag("bar_bookmark")) {
            actions.onBookmark?.invoke(null, page) ?: viewModel.toggleBookmark(MushafChoice(first.first, first.second))
        }
        BarItem(QuranIcons.Index, "الفهرس", colors, each, onClick = actions.onIndex)
        if (state.tajweed != null && !state.flowing) {
            BarItem(QuranIcons.Colours, "الألوان", colors, each.testTag("bar_colours"), on = state.legend) { viewModel.setLegend(!state.legend) }
        }
        BarItem(WaIcons.TextSize, "الخط", colors, each.testTag("bar_letters"), onClick = onLetters)
        Box(each) {
            BarItem(QuranIcons.More, "المزيد", colors, Modifier.fillMaxWidth().testTag("bar_more")) { more = true }
            DropdownMenu(more, onDismissRequest = { more = false }, containerColor = WaTheme.colors.card) {
                @Composable
                fun Item(text: String, onClick: () -> Unit) = DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }, onClick = { more = false; onClick() },
                )
                Item("القارئ والتكرار") { actions.onVoices(page) }
                Item("للحفظ: أخفِ الكلمات", onHide)
                actions.onTest?.let { test -> Item("اختبر حفظك") { test(page) } }
                actions.onPlan?.let { Item("الختمة", it) }
                actions.onMarks?.let { Item("علاماتي", it) }
                Item(if (state.tajweed == null) "أظهر ألوان التجويد" else "أخفِ ألوان التجويد") { viewModel.setTajweed(state.tajweed == null) }
                Item("علامات الوقف", actions.onPauseSigns)
                Item("المصادر والمراجع", actions.onReferences)
            }
        }
    }
}

/** One button of a bar under the page: an icon and a word, on the colour of the paper. */
@Composable
internal fun BarItem(icon: ImageVector, label: String, colors: QuranColors, modifier: Modifier = Modifier, on: Boolean? = null, onClick: () -> Unit) {
    // [on]: the button opens and hides something, and says which it is now.
    val press = if (on == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.toggleable(value = on, role = Role.Switch) { onClick() }
    Column(modifier.then(press).heightIn(min = 52.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(if (on == true) Modifier.background(colors.action.copy(alpha = 0.14f), CircleShape).padding(horizontal = 13.dp) else Modifier) {
            Icon(icon, contentDescription = null, tint = colors.action, modifier = Modifier.size(23.dp))
        }
        LimitedTextSize(1.15f) { Text(label, style = MaterialTheme.typography.labelSmall, color = colors.text, maxLines = 1, softWrap = false) }
    }
}

/** While the page is hidden: a touch on the page brings the next word or ayah. */
@Composable
private fun HidingBar(hidden: HiddenPage, colors: QuranColors, onChange: (HiddenPage) -> Unit, onEnd: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp).testTag("hiding_bar")) {
        val each = Modifier.weight(1f)
        BarItem(QuranIcons.Before, "أرجع", colors, each) { onChange(hidden.back()) }
        BarItem(QuranIcons.Eye, "أظهر", colors, each.testTag("show_next")) { onChange(hidden.next()) }
        BarItem(WaIcons.Undo, "من الأول", colors, each) { onChange(hidden.hideAll()) }
        BarItem(WaIcons.Quran, hidden.by.labelAr, colors, each) { onChange(hidden.copy(by = if (hidden.by == RevealBy.WORD) RevealBy.AYAH else RevealBy.WORD)) }
        BarItem(WaIcons.Close, "إنهاء", colors, each, onClick = onEnd)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(tajweed: Tajweed, colors: QuranColors, modifier: Modifier, onHide: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    LimitedTextSize(1.3f) {
        Column(
            modifier.padding(horizontal = 8.dp, vertical = 6.dp).widthIn(max = 520.dp).fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.line, shape)
                .pointerInput(Unit) { detectTapGestures { } }.padding(start = 16.dp, end = 8.dp, bottom = 10.dp).testTag("tajweed_legend"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ألوان التجويد", style = MaterialTheme.typography.labelLarge, color = colors.text, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(shape).clickable(role = Role.Button, onClickLabel = "أخفِ شريط الألوان", onClick = onHide).heightIn(min = 48.dp).padding(horizontal = 8.dp).testTag("hide_legend"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(QuranIcons.Down, contentDescription = null, tint = colors.action, modifier = Modifier.size(20.dp))
                    Text("أخفِ", style = MaterialTheme.typography.labelMedium, color = colors.action)
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tajweed.legend.forEach { rule -> RuleName(rule, colors.dark, colors.text2) }
            }
        }
    }
}

@Composable
internal fun RuleName(rule: TajweedRule, dark: Boolean, text: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(9.dp).background(Color(tajweedColor(rule, dark)), CircleShape))
        Text(rule.nameAr, style = MaterialTheme.typography.labelSmall, color = text)
    }
}

/** «الخط»: the paper, the way of showing, and the size of the flowing text. */
@Composable
private fun LettersDialog(state: MushafState, viewModel: MushafViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text("الخط والورق", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                WaSegments(MushafPaper.entries.map { it.labelAr }, state.paper.ordinal, Modifier.testTag("papers")) { viewModel.setPaper(MushafPaper.entries[it]) }
                WaSegments(listOf("صفحة المصحف", "نص متصل"), if (state.flowing) 1 else 0, Modifier.testTag("ways")) { viewModel.setFlowing(it == 1) }
                if (state.flowing) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaSecondaryButton("أصغر", { viewModel.setTextSize(state.textSize - 2) }, Modifier.weight(1f), enabled = state.textSize > QURAN_TEXT_SIZES.first)
                    WaSecondaryButton("أكبر", { viewModel.setTextSize(state.textSize + 2) }, Modifier.weight(1f), enabled = state.textSize < QURAN_TEXT_SIZES.last)
                }
                WaSwitchRow("ألوان التجويد", state.tajweed != null) { viewModel.setTajweed(it) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم") } },
    )
}

/** «نص متصل»: the same page for weak eyes, its text flowing at any size. */
@Composable
private fun FlowingPage(
    book: MushafBook, number: Int, state: MushafState, recited: MushafChoice?, colors: QuranColors,
    onWord: (MushafWord) -> Unit, onAyahNumber: (MushafWord) -> Unit, onEmpty: () -> Unit,
) {
    val page = remember(number) { book.layout.page(number) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pointerInput(number) { detectTapGestures { onEmpty() } }.padding(horizontal = 18.dp, vertical = 8.dp).testTag("flowing_$number")) {
        val style = WaQuranReadingStyle.copy(fontSize = state.textSize.sp)
        // The rows of the page, joined between two titles.
        val parts = remember(page) {
            ArrayList<Pair<MushafRow?, List<MushafWord>>>().apply {
                var words = ArrayList<MushafWord>()
                page.rows.forEach { row ->
                    if (row is MushafRow.Line) words.addAll(row.words) else {
                        if (words.isNotEmpty()) { add(null to words); words = ArrayList() }
                        add(row to emptyList())
                    }
                }
                if (words.isNotEmpty()) add(null to words)
            }
        }
        parts.forEach { (row, words) ->
            when (row) {
                is MushafRow.Title -> Text(book.title(row.surah), style = MaterialTheme.typography.headlineSmall, color = colors.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                MushafRow.Basmala -> Text(book.quran[0][0], style = style, color = colors.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                else -> Flowing(words, style, state, recited, colors, onWord, onAyahNumber, onEmpty)
            }
        }
    }
}

@Composable
private fun Flowing(
    words: List<MushafWord>, style: androidx.compose.ui.text.TextStyle, state: MushafState, recited: MushafChoice?, colors: QuranColors,
    onWord: (MushafWord) -> Unit, onAyahNumber: (MushafWord) -> Unit, onEmpty: () -> Unit,
) {
    val chosen = listOfNotNull(state.choice, recited)
    val ends = remember(words) { IntArray(words.size) }
    val numbers = remember(words) { IntArray(words.size) }
    val text = remember(words, chosen, colors) {
        buildAnnotatedString {
            words.forEachIndexed { i, w ->
                val lit = chosen.any { it.surah == w.surah && it.ayah == w.ayah }
                val one = chosen.any { it.surah == w.surah && it.ayah == w.ayah && it.word == w.word }
                withStyle(SpanStyle(color = if (one) colors.word else colors.text, background = if (lit) colors.chosen else Color.Unspecified)) {
                    append(w.text)
                    numbers[i] = length
                    w.number?.let { ayah("", it, colors.ring) }
                    append(" ")
                }
                ends[i] = length
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, style = style, textAlign = TextAlign.Justify, onTextLayout = { layout = it },
        modifier = Modifier.fillMaxWidth().pointerInput(words) {
            detectTapGestures { at ->
                val offset = layout?.getOffsetForPosition(at) ?: return@detectTapGestures
                val i = ends.indexOfFirst { offset < it }
                val word = words.getOrNull(i)
                when {
                    word == null -> onEmpty()
                    word.number != null && offset >= numbers[i] -> onAyahNumber(word)
                    else -> onWord(word)
                }
            }
        },
    )
}
