package com.wadhakkir.feature.quran.memorise

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.waCard
import com.wadhakkir.core.designsystem.theme.RowShape
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.find.QuranFinder
import com.wadhakkir.feature.quran.find.pagesCount
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.QuranColors
import com.wadhakkir.feature.quran.ui.JUZ_STARTS
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class QuizRange(val labelAr: String, val last: Int) { SURAH("سورة", 114), JUZ("جزء", 30), PAGES("صفحات", 604) }

data class QuizRun(val questions: List<QuizQuestion> = emptyList(), val at: Int = 0, val given: List<Int> = emptyList(), val chosen: Int? = null) {
    val question: QuizQuestion? get() = questions.getOrNull(at)
    val over: Boolean get() = questions.isNotEmpty() && at >= questions.size
    val right: Int get() = given.withIndex().count { (i, g) -> questions[i].answer == g }
}

class MemoriseViewModel(private val prefs: MemorisePrefs, private val open: suspend () -> MushafBook) : ViewModel() {
    val repeat: StateFlow<List<String>> = prefs.repeat.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val memorised: StateFlow<Set<Int>> = prefs.pages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    var book: MushafBook? by mutableStateOf(null)
        private set
    var run: QuizRun? by mutableStateOf(null)
        private set
    /** The range was too short to ask about. */
    var tooShort: Boolean by mutableStateOf(false)
        private set

    init { viewModelScope.launch { book = open() } }

    /** The ayat from the first of [from] to the last of [to], both numbers of [range]. */
    fun start(range: QuizRange, from: Int, to: Int, count: Int = QUESTIONS) {
        val b = book ?: return
        val first = minOf(from, to).coerceIn(1, range.last)
        val last = maxOf(from, to).coerceIn(1, range.last)
        fun startOf(n: Int): Pair<Int, Int> = when (range) {
            QuizRange.SURAH -> n to 1
            QuizRange.JUZ -> JUZ_STARTS[n - 1]
            QuizRange.PAGES -> b.index.firstAyahOf(n)
        }
        val end = if (last == range.last) 114 to b.quran.last().size else startOf(last + 1).let { (s, a) -> if (a > 1) s to a - 1 else (s - 1) to b.quran[s - 2].size }
        viewModelScope.launch {
            val questions = withContext(Dispatchers.Default) { QuizMaker(b.quran, (1..114).map(b::name)).make(startOf(first), end, count, Random.Default) }
            tooShort = questions.isEmpty()
            run = questions.takeIf { it.isNotEmpty() }?.let { QuizRun(it) }
        }
    }

    fun choose(i: Int) { run = run?.let { if (it.chosen == null) it.copy(chosen = i) else it } }

    fun next() {
        val r = run ?: return
        val now = r.copy(at = r.at + 1, given = r.given + (r.chosen ?: return), chosen = null)
        run = now
        if (now.over) viewModelScope.launch {
            val (right, wrong) = now.questions.zip(now.given).partition { (q, g) -> q.answer == g }
            fun refs(l: List<Pair<QuizQuestion, Int>>) = l.map { (q, _) -> "${q.surah}:${q.ayah}" }
            prefs.tested(refs(right), refs(wrong))
        }
    }

    fun close() { run = null }

    companion object { const val QUESTIONS = 10 }
}

private fun n(i: Int) = WaDates.formatNumber(i.toLong())

/** «الحفظ»: hiding the words of a page, the test, and the ayat to repeat. [onHide] opens the Mushaf with the page's words hidden. */
@Composable
fun MemoriseScreen(viewModel: MemoriseViewModel, lastPage: Int, onBack: () -> Unit, onHide: (page: Int) -> Unit, onOpenAt: (surah: Int, ayah: Int) -> Unit) {
    val run = viewModel.run
    BackHandler(enabled = run != null, onBack = viewModel::close)
    if (run != null) {
        if (run.over) QuizResult(run, viewModel.book, viewModel::close, onOpenAt) else QuizPage(run, viewModel::choose, viewModel::next, viewModel::close)
        return
    }
    val repeat by viewModel.repeat.collectAsStateWithLifecycle()
    val memorised by viewModel.memorised.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableStateOf(QuizRange.SURAH) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    WaScreen(title = "الحفظ", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("memorise")) {
            WaCard(label = "للحفظ", aside = if (memorised.isEmpty()) null else "تحفظ " + pagesCount(memorised.size)) {
                Text("أخفِ كلمات الصفحة، ثم المسها لتظهر كلمة كلمة أو آية آية.", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
                WaPrimaryButton("ابدأ من الصفحة ${n(lastPage)}", { onHide(lastPage) }, Modifier.padding(top = 10.dp).testTag("start_hiding"))
            }
            WaCard(label = "اختبر حفظك") {
                WaSegments(QuizRange.entries.map { it.labelAr }, range.ordinal, Modifier.padding(top = 9.dp)) { range = QuizRange.entries[it]; from = ""; to = "" }
                val first = QuranFinder.westernDigits(from).toIntOrNull()
                val last = if (to.isBlank()) first else QuranFinder.westernDigits(to).toIntOrNull()
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(from, "من رقم", { from = it }, Modifier.weight(1f).testTag("quiz_from"))
                    NumberField(to, "إلى رقم", { to = it }, Modifier.weight(1f).testTag("quiz_to"))
                }
                val valid = first != null && last != null && first in 1..range.last && last in 1..range.last
                WaHint(
                    if (viewModel.tooShort) "هذا الجزء قصير على الأسئلة. اختر أكثر منه."
                    else if (valid && range == QuizRange.SURAH) viewModel.book?.let { b -> listOfNotNull(first, last).distinct().joinToString(" إلى ") { b.name(it) } }.orEmpty()
                    else "الأرقام من ١ إلى ${n(range.last)}.",
                    Modifier.padding(top = 6.dp),
                )
                WaPrimaryButton("ابدأ الاختبار", { viewModel.start(range, first ?: 1, last ?: 1) }, Modifier.padding(top = 10.dp).testTag("start_quiz"), enabled = valid && viewModel.book != null)
            }
            if (repeat.isNotEmpty()) {
                SectionHeader("آيات تراجعها")
                Places(repeat, viewModel.book, onOpenAt)
            }
        }
    }
}

@Composable
private fun NumberField(value: String, label: String, onValue: (String) -> Unit, modifier: Modifier) =
    OutlinedTextField(value, { onValue(it.take(3)) }, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = modifier)

@Composable
private fun Places(refs: List<String>, book: MushafBook?, onOpenAt: (Int, Int) -> Unit) {
    WaRows {
        refs.forEach { ref ->
            val (surah, ayah) = ref.split(':').map { it.toInt() }
            WaLinkRow("سورة ${book?.name(surah).orEmpty()}، الآية ${n(ayah)}", value = book?.let { "الصفحة ${n(it.pageOf(surah, ayah))}" }) { onOpenAt(surah, ayah) }
        }
    }
}

@Composable
private fun QuizPage(run: QuizRun, onChoose: (Int) -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val q = run.question ?: return
    val chosen = run.chosen
    WaScreen(title = "اختبر حفظك", onBack = onClose) { padding ->
        WaCards(padding, Modifier.testTag("quiz")) {
            WaProgressLine(run.at.toFloat() / run.questions.size, Modifier.fillMaxWidth())
            WaCard(label = q.kind.askAr, aside = "${n(run.at + 1)} من ${n(run.questions.size)}") {
                Text(q.shown + if (q.kind == QuizKind.COMPLETE) " …" else "", style = WaQuranReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            q.choices.forEachIndexed { i, text ->
                // After the choice the right one has the accent around it, and words say what it is.
                val right = chosen != null && i == q.answer
                Column(
                    Modifier.fillMaxWidth().waCard(RowShape).then(if (right) Modifier.border(1.5.dp, WaTheme.colors.accent, RowShape) else Modifier)
                        .selectable(selected = chosen == i, enabled = chosen == null, role = Role.RadioButton) { onChoose(i) }
                        .padding(horizontal = 16.dp, vertical = 12.dp).testTag("choice_$i"),
                ) {
                    if (right) Text("الصواب", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
                    if (chosen == i && !right) Text("اخترت هذه", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                    Text(text, style = if (q.kind == QuizKind.SURAH) MaterialTheme.typography.titleMedium else WaQuranReadingStyle.copy(fontSize = 21.sp), color = WaTheme.colors.textPrimary)
                }
            }
            if (chosen != null) WaPrimaryButton(if (run.at == run.questions.lastIndex) "النتيجة" else "التالي", onNext, Modifier.fillMaxWidth().testTag("quiz_next"))
        }
    }
}

@Composable
private fun QuizResult(run: QuizRun, book: MushafBook?, onClose: () -> Unit, onOpenAt: (Int, Int) -> Unit) {
    WaScreen(title = "النتيجة", onBack = onClose) { padding ->
        WaCards(padding, Modifier.testTag("quiz_result")) {
            WaCard {
                Text("أصبت في ${n(run.right)} من ${n(run.questions.size)}", style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary)
                WaHint(if (run.right == run.questions.size) "بارك الله في حفظك." else "الآيات التالية تحتاج مراجعة، وستجدها في صفحة الحفظ.")
            }
            val wrong = run.questions.zip(run.given).filter { (q, g) -> q.answer != g }.map { (q, _) -> "${q.surah}:${q.ayah}" }.distinct()
            if (wrong.isNotEmpty()) Places(wrong, book, onOpenAt)
            WaPrimaryButton("تم", onClose, Modifier.fillMaxWidth())
        }
    }
}

/** The bar under a page whose words are hidden. It stands on the paper, so it takes the paper's colours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HidingBar(page: HiddenPage, colors: QuranColors, memorised: Boolean, onChange: (HiddenPage) -> Unit, onMemorised: (Boolean) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 12.dp, vertical = 4.dp).testTag("hiding_bar")) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            @Composable fun act(text: String, enabled: Boolean = true, onClick: () -> Unit) =
                TextButton(onClick = onClick, enabled = enabled) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) colors.action else colors.text2) }
            act(if (page.by == RevealBy.WORD) "الكلمة التالية" else "الآية التالية", !page.allShown) { onChange(page.next()) }
            act("رجوع", page.shown > 0) { onChange(page.back()) }
            act("أخفِ الكل", page.shown > 0) { onChange(page.hideAll()) }
            act(if (page.by == RevealBy.WORD) RevealBy.AYAH.labelAr else RevealBy.WORD.labelAr) { onChange(page.copy(by = if (page.by == RevealBy.WORD) RevealBy.AYAH else RevealBy.WORD)) }
            act(if (memorised) "لا أحفظها بعد" else "حفظتها") { onMemorised(!memorised) }
            act("إغلاق", onClick = onClose)
        }
    }
}
