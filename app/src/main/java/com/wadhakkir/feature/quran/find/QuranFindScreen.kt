package com.wadhakkir.feature.quran.find

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.ui.ayatCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A thin line, as the other icons of the app. */
private val Microphone: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder("microphone", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M12 3.5a3 3 0 0 0-3 3V11a3 3 0 0 0 6 0V6.5a3 3 0 0 0-3-3zM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M9 21h6"),
        stroke = SolidColor(Color(0f, 0f, 0f)), strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}

/** What one page of results needs to draw itself. */
data class QuranFindState(val typed: String = "", val found: QuranFound? = null, val searching: Boolean = false)

/** [english]: ayat whose translation has these words, from the server; null while no translation is offered. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class QuranFindViewModel(
    private val open: suspend () -> Tools,
    private val english: (suspend (String) -> List<Pair<Int, Int>>)? = null,
) : ViewModel() {
    class Tools(val quran: List<List<String>>, val names: List<String>, val index: MadinahPageIndex, val finder: QuranFinder)

    private val typed = MutableStateFlow("")
    var tools: Tools? by mutableStateOf(null)
        private set

    fun type(text: String) { typed.value = text }

    val state: StateFlow<QuranFindState> = typed.debounce { if (it.isBlank()) 0L else 250L }.transformLatest { text ->
        if (text.isBlank()) { emit(QuranFindState()); return@transformLatest }
        emit(QuranFindState(text, searching = true))
        val ready = tools ?: open().also { tools = it }
        val found = withContext(Dispatchers.Default) { ready.finder.find(text) }
        emit(QuranFindState(text, found))
        val ask = english ?: return@transformLatest
        if (LatinWords.isLatin(text)) {
            val more = try { ask(text) } catch (_: java.io.IOException) { return@transformLatest }
            emit(QuranFindState(text, found.copy(inTranslation = more.map { FoundAyah(it.first, it.second) })))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranFindState())

    companion object {
        suspend fun toolsOf(context: Context): Tools {
            val book = MushafBook.open(context)
            val names = (1..114).map(book::name)
            return withContext(Dispatchers.Default) { Tools(book.quran, names, book.index, QuranFinder(book.quran, names, QuranFile.quotes(context), book.index)) }
        }
    }
}

/** One field for a word, a sura, «٢:٢٥٥», a page and Arabic in English letters. Offline, except the translation. */
@Composable
fun QuranFindScreen(viewModel: QuranFindViewModel, onBack: () -> Unit, onOpenAt: (surah: Int, ayah: Int) -> Unit, onOpenPage: (Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var words by rememberSaveable { mutableStateOf("") }
    var noVoice by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.type(words) }
    fun type(text: String) { words = text; viewModel.type(text) }
    // The phone's own voice typing: the app never hears the microphone, so it needs no permission.
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::type)
    }
    WaScreen(
        title = "ابحث في القرآن", onBack = onBack,
        actions = {
            WaTopAction(Microphone, "اكتب بالصوت", Modifier.testTag("voice_typing")) {
                val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar").putExtra(RecognizerIntent.EXTRA_PROMPT, "قل كلمات من الآية")
                noVoice = runCatching { voice.launch(ask) }.isFailure
            }
        },
    ) { padding ->
        val found = state.found
        val tools = viewModel.tools
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding().testTag("quran_results"),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = WaTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "field") { WaSearchField(words, "كلمة، سورة، ٢:٢٥٥، أو صفحة", ::type) }
            if (noVoice) item(key = "no_voice") { WaHint("لا توجد كتابة بالصوت على هذا الهاتف.") }
            when {
                words.isBlank() -> item(key = "hint") { WaHint("اكتب كلمة بالتشكيل أو من غيره، أو اسم سورة، أو رقم الآية مثل ٢:٢٥٥، أو رقم صفحة.") }
                found == null || tools == null -> item(key = "wait") { WaLoading(Modifier.fillMaxWidth().padding(24.dp)) }
                found.nothing -> item(key = "nothing") { WaHint("لا نتيجة لهذه الكلمات. جرّب كلمات أقل.") }
                else -> results(found, tools, onOpenAt, onOpenPage)
            }
        }
    }
}

private fun n(i: Int) = WaDates.formatNumber(i.toLong())

private fun LazyListScope.results(found: QuranFound, tools: QuranFindViewModel.Tools, onOpenAt: (Int, Int) -> Unit, onOpenPage: (Int) -> Unit) {
    if (found.place != null || found.page != null || found.surahs.isNotEmpty()) item(key = "places") {
        WaRows {
            found.place?.let { (s, a) -> WaLinkRow("سورة ${tools.names[s - 1]}، الآية ${n(a)}", value = tools.index.pageForAyah(s, a)?.let { "الصفحة ${n(it)}" }) { onOpenAt(s, a) } }
            found.page?.let { p -> WaLinkRow("الصفحة ${n(p)}", value = "الجزء ${n(tools.index.juzForPage(p))}") { onOpenPage(p) } }
            found.surahs.forEach { s -> WaLinkRow("سورة ${tools.names[s - 1]}", value = "الصفحة ${n(tools.index.pageForSura(s))}") { onOpenAt(s, 1) } }
        }
    }
    found.place?.let { (s, a) -> item(key = "ayah") { Found(FoundAyah(s, a), tools, onOpenAt) } }
    if (found.ayat.isNotEmpty()) {
        item(key = "ayat_count") { SectionHeader("وردت في " + ayatCount(found.ayat.size)) }
        items(found.ayat, key = { "a${it.surah}:${it.ayah}" }) { Found(it, tools, onOpenAt) }
    }
    if (found.inTranslation.isNotEmpty()) {
        item(key = "translation_count") { SectionHeader("في الترجمة: " + ayatCount(found.inTranslation.size)) }
        items(found.inTranslation, key = { "t${it.surah}:${it.ayah}" }) { Found(it, tools, onOpenAt) }
    }
}

/** An ayah with the words that were asked for in the accent. */
@Composable
private fun Found(f: FoundAyah, tools: QuranFindViewModel.Tools, onOpenAt: (Int, Int) -> Unit) {
    val accent = WaTheme.colors.accent
    val ring = WaTheme.colors.ring
    val text = remember(f, accent, ring) {
        buildAnnotatedString {
            MushafLayout.wordsOf(tools.quran[f.surah - 1][f.ayah - 1]).forEachIndexed { i, word ->
                if (i > 0) append(' ')
                if (i + 1 in f.words) withStyle(SpanStyle(color = accent)) { append(word) } else append(word)
            }
            ayah("", f.ayah, ring)
        }
    }
    WaCard(
        Modifier.clip(CardShape).clickable(onClickLabel = "فتح في المصحف") { onOpenAt(f.surah, f.ayah) },
        label = "سورة ${tools.names[f.surah - 1]}، الآية ${n(f.ayah)}", aside = tools.index.pageForAyah(f.surah, f.ayah)?.let { "الصفحة ${n(it)}" },
    ) { Text(text, style = WaQuranReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp)) }
}
