package com.wadhakkir.feature.hadith.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaNaskhSmallStyle
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.hadith.data.Answer
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HdithApi
import com.wadhakkir.feature.hadith.domain.HadithDetail
import com.wadhakkir.feature.hadith.domain.HadithHit
import com.wadhakkir.feature.hadith.domain.Verdict
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a part of the page shows: nothing yet, the way to an answer, the answer, or why there is none. */
sealed interface Asked<out T> {
    data object Nothing : Asked<kotlin.Nothing>
    data object Waiting : Asked<kotlin.Nothing>
    data class Found<T>(val value: T) : Asked<T>
    data class Problem(val textAr: String) : Asked<kotlin.Nothing>

    companion object {
        fun problem(answer: Answer<*>): Problem = Problem(
            when (answer) {
                is Answer.Busy -> "الموقع مشغول الآن. حاول بعد ${WaDates.formatNumber(answer.seconds.toLong())} ثانية."
                Answer.Offline -> "لا يوجد اتصال بالإنترنت. البحث يحتاج إليه، وبقية التطبيق لا تحتاج."
                else -> "لم نفهم رد الموقع. حاول بعد قليل."
            },
        )
    }
}

data class SearchPage(val hits: List<HadithHit>, val page: Int, val more: Boolean, val loadingMore: Boolean = false, val problem: String? = null)

data class HadithSearchState(
    val everywhere: Boolean = false,
    val results: Asked<SearchPage> = Asked.Nothing,
    val verdicts: Asked<List<Verdict>> = Asked.Nothing,
    val open: Asked<HadithDetail>? = null,
)

/**
 * Asks hdith.com only when the user presses search. The answers live in this object alone: they are gone when the page is
 * closed, and nothing of them is written anywhere.
 */
class HadithSearchViewModel(private val api: HdithApi) : ViewModel() {
    private val _state = MutableStateFlow(HadithSearchState())
    val state: StateFlow<HadithSearchState> = _state
    private var searching: Job? = null
    private var checking: Job? = null
    private var opening: Job? = null
    private var asked = ""

    fun setEverywhere(on: Boolean) {
        if (_state.value.everywhere == on) return
        searching?.cancel()
        _state.update { it.copy(everywhere = on, results = Asked.Nothing) }
        if (asked.isNotEmpty()) search(asked)
    }

    fun search(words: String) {
        if (words.trim().length < HdithApi.MIN_SEARCH) {
            _state.update { it.copy(results = Asked.Problem("اكتب كلمة أو أكثر من الحديث.")) }
            return
        }
        asked = words.trim()
        searching?.cancel()
        _state.update { it.copy(results = Asked.Waiting) }
        searching = viewModelScope.launch {
            when (val answer = api.search(asked, _state.value.everywhere, 1)) {
                is Answer.Ok -> {
                    _state.update { it.copy(results = Asked.Found(SearchPage(answer.value, 1, more = answer.value.isNotEmpty()))) }
                    numbers(answer.value)
                }
                else -> _state.update { it.copy(results = Asked.problem(answer)) }
            }
        }
    }

    fun more() {
        val now = (_state.value.results as? Asked.Found)?.value ?: return
        if (now.loadingMore) return
        page { it.copy(loadingMore = true, problem = null) }
        searching = viewModelScope.launch {
            when (val answer = api.search(asked, _state.value.everywhere, now.page + 1)) {
                is Answer.Ok -> {
                    val known = now.hits.mapTo(HashSet()) { it.id }
                    val fresh = answer.value.filter { it.id !in known }
                    page { it.copy(hits = it.hits + fresh, page = now.page + 1, more = fresh.isNotEmpty(), loadingMore = false) }
                    numbers(fresh)
                }
                else -> page { it.copy(loadingMore = false, problem = Asked.problem(answer).textAr) }
            }
        }
    }

    /**
     * A search row often starts in the middle of the hadith, without its well-known number. It is read from the hadith itself,
     * one after the other, and the first refusal of the site ends it: a missing number is not worth a closed door.
     */
    private suspend fun numbers(hits: List<HadithHit>) {
        for (hit in hits.filter { it.isSahih && it.knownNumber == null }) {
            val detail = (api.detail(hit.id) as? Answer.Ok)?.value ?: return
            page { p -> p.copy(hits = p.hits.map { if (it.id == hit.id) it.copy(knownNumber = detail.knownNumber) else it }) }
        }
    }

    private fun page(change: (SearchPage) -> SearchPage) = _state.update { s ->
        val found = s.results as? Asked.Found ?: return@update s
        s.copy(results = Asked.Found(change(found.value)))
    }

    fun check(words: String) {
        if (words.trim().length < HdithApi.MIN_CHECK) {
            _state.update { it.copy(verdicts = Asked.Problem("اكتب جزءًا من نص الحديث، خمسة أحرف على الأقل.")) }
            return
        }
        checking?.cancel()
        _state.update { it.copy(verdicts = Asked.Waiting) }
        checking = viewModelScope.launch {
            val answer = api.check(words)
            _state.update { it.copy(verdicts = if (answer is Answer.Ok) Asked.Found(answer.value) else Asked.problem(answer)) }
        }
    }

    fun open(hit: HadithHit) {
        opening?.cancel()
        _state.update { it.copy(open = Asked.Waiting) }
        opening = viewModelScope.launch {
            val answer = api.detail(hit.id)
            _state.update { it.copy(open = if (answer is Answer.Ok) Asked.Found(answer.value) else Asked.problem(answer)) }
        }
    }

    fun close() {
        opening?.cancel()
        _state.update { it.copy(open = null) }
    }
}

@Composable
fun HadithSearchScreen(viewModel: HadithSearchViewModel, onBack: () -> Unit, checkWords: String? = null, own: List<HadithEntity> = emptyList(), onOpenOwn: (Long) -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HadithSearchContent(state, viewModel::search, viewModel::check, viewModel::setEverywhere, viewModel::more, viewModel::open, viewModel::close, onBack, checkWords = checkWords, own = own, onOpenOwn = onOpenOwn)
}

@Composable
fun HadithSearchContent(
    state: HadithSearchState,
    onSearch: (String) -> Unit = {},
    onCheck: (String) -> Unit = {},
    onEverywhere: (Boolean) -> Unit = {},
    onMore: () -> Unit = {},
    onOpen: (HadithHit) -> Unit = {},
    onClose: () -> Unit = {},
    onBack: () -> Unit = {},
    startWords: String = "",
    /** Opens «هل يصح؟» with these words in its field. Nothing is sent before the user asks. */
    checkWords: String? = null,
    /** The hadiths of the app itself, which are searched while typing and without the internet. */
    own: List<HadithEntity> = emptyList(),
    onOpenOwn: (Long) -> Unit = {},
) {
    val open = state.open
    BackHandler(enabled = open != null, onBack = onClose)
    if (open != null) {
        WaScreen(title = "الحديث", onBack = onClose) { padding -> Opened(open, Modifier.padding(padding)) }
        return
    }
    var tab by rememberSaveable { mutableStateOf(if (checkWords == null) 0 else 1) }
    var words by rememberSaveable { mutableStateOf(startWords) }
    var saying by rememberSaveable { mutableStateOf(checkWords.orEmpty()) }
    val keyboard = LocalSoftwareKeyboardController.current
    WaScreen(title = "ابحث في الأحاديث", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaTabs(listOf("ابحث", "هل يصح؟"), tab, Modifier.testTag("search_tabs")) { tab = it }
            Spacer(Modifier.height(4.dp))
            if (tab == 0) {
                fun go() { keyboard?.hide(); onSearch(words) }
                WaSearchField(words, "كلمات من الحديث", { words = it }, onSearch = ::go)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WaChip("البخاري ومسلم", !state.everywhere, Modifier.testTag("in_sahihs")) { onEverywhere(false) }
                    WaChip("كل كتب السنة", state.everywhere, Modifier.testTag("in_all")) { onEverywhere(true) }
                }
                Results(state.results, remember(words, own) { ownMatches(own, words) }, onOpenOwn, ::go, onMore, onOpen, Modifier.weight(1f))
            } else {
                fun go() { keyboard?.hide(); onCheck(saying) }
                WaSearchField(saying, "اكتب الحديث الذي وصلك", { saying = it }, onSearch = ::go)
                Verdicts(state.verdicts, ::go, Modifier.weight(1f))
            }
            Foot(checking = tab == 1)
        }
    }
}

/** The source, with its link, as the site asks, and what leaves the phone. */
@Composable
private fun Foot(checking: Boolean) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "فتح hdith.com") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE))) }
    }.padding(top = 8.dp, bottom = 12.dp).testTag("hadith_source")) {
        Text(
            if (checking) "أحكام العلماء من الدرر السنية، عن طريق hdith.com. إن لم تظهر نتيجة فلا يعني ذلك أن الحديث صحيح أو موضوع."
            else "المصدر: الموسوعة الحديثية hdith.com. يحتاج البحث إلى الإنترنت.",
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
        )
        Text("تصل إليها كلمات بحثك وعنوان اتصالك (IP) فقط، ولا نحفظ شيئًا منها.", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
    }
}

const val SITE = "https://hdith.com"

@Composable
private fun Problem(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
        modifier = Modifier.padding(top = 20.dp).testTag("search_problem").semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun ownMatches(own: List<HadithEntity>, words: String): List<HadithEntity> {
    val asked = PostFeed.normalize(words.trim())
    return if (asked.length < 2) emptyList() else own.filter { asked in PostFeed.normalize(it.textAr) || asked in PostFeed.normalize(it.narratorAr.orEmpty()) }
}

@Composable
private fun Results(results: Asked<SearchPage>, own: List<HadithEntity>, onOpenOwn: (Long) -> Unit, onSearch: () -> Unit, onMore: () -> Unit, onOpen: (HadithHit) -> Unit, modifier: Modifier) {
    when (results) {
        Asked.Nothing -> LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "ask") {
                WaHint("اكتب كلمة أو جزءًا من الحديث، ثم اضغط «ابحث».", Modifier.padding(vertical = 10.dp))
                WaPrimaryButton("ابحث", onClick = onSearch, modifier = Modifier.fillMaxWidth().testTag("do_search"))
            }
            if (own.isNotEmpty()) item(key = "own") { SectionHeader("من أحاديث التطبيق، بلا إنترنت") }
            items(own, key = { "own${it.id}" }) { h ->
                WaCard(Modifier.clip(CardShape).clickable(onClickLabel = "فتح الحديث") { onOpenOwn(h.id) }.testTag("own_${h.id}"), label = ShareText.referenceOf(h)) {
                    WaReadingText(h.textAr, style = WaNaskhSmallStyle, maxLines = 4)
                }
            }
        }
        Asked.Waiting -> WaLoading(modifier.fillMaxWidth())
        is Asked.Problem -> Column(modifier.fillMaxWidth()) {
            Problem(results.textAr)
            WaSecondaryButton("ابحث مرة أخرى", onClick = onSearch, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("do_search"))
        }
        is Asked.Found -> {
            val page = results.value
            if (page.hits.isEmpty()) {
                Column(modifier.fillMaxWidth()) {
                    Problem("لا نتيجة لهذه الكلمات. جرّب كلمات أقل، أو «كل كتب السنة».")
                    WaSecondaryButton("ابحث مرة أخرى", onClick = onSearch, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("do_search"))
                }
                return
            }
            LazyColumn(modifier.fillMaxWidth().testTag("search_results"), state = rememberLazyListState(), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                item(key = "head") { WaHint("من نتائج البحث", Modifier.padding(top = 6.dp)) }
                items(page.hits, key = { it.id }) { hit -> HitRow(hit) { onOpen(hit) } }
                item(key = "more") {
                    page.problem?.let { Problem(it) }
                    when {
                        page.loadingMore -> WaLoading(Modifier.fillMaxWidth().padding(16.dp))
                        page.more -> TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("نتائج أكثر", style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HitRow(hit: HadithHit, onOpen: () -> Unit) {
    WaCard(Modifier.clip(CardShape).clickable(onClickLabel = "قراءة الحديث كاملًا", onClick = onOpen).testTag("hit_${hit.id}")) {
        WaReadingText(hit.text, style = WaNaskhSmallStyle)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(WaDates.textDigits(hit.reference), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
            if (hit.isSahih) Text("صحيح", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
        }
    }
}

/** One hadith in full: its narrators, and the grade by the scholars' own words. */
@Composable
private fun Opened(open: Asked<HadithDetail>, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
    ) {
        when (open) {
            is Asked.Problem -> Problem(open.textAr)
            is Asked.Found -> {
                val h = open.value
                WaCard(padding = CardPaddingWithActions) {
                    WaReadingText(h.text, style = WaNaskhStyle)
                    Text(
                        WaDates.textDigits(h.reference) + if (h.isSahih) " · حديث صحيح" else "",
                        style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 4.dp),
                    )
                    CopyShareRow("هذا الحديث") { ShareText.hadith(h) }
                }
                if (!h.isSahih || h.gradings.isNotEmpty()) WaCard(label = "أقوال العلماء فيه") {
                    if (h.gradings.isEmpty()) Text(HadithDetail.NO_GRADING + ".", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    h.gradings.forEach { g ->
                        Text(g.scholar, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 8.dp))
                        Text(g.statement, style = WaReadingStyle, color = WaTheme.colors.textPrimary)
                    }
                }
                if (h.narrators.isNotEmpty()) WaCard(label = "الرواة") {
                    Text(h.narrators.joinToString("، ثم "), style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp))
                }
                Foot(checking = false)
            }
            else -> WaLoading(Modifier.fillMaxWidth().padding(top = 64.dp))
        }
    }
}

/** Every verdict in the same colour: the app shows what the scholars said and takes no side. */
@Composable
private fun Verdicts(verdicts: Asked<List<Verdict>>, onCheck: () -> Unit, modifier: Modifier) {
    when (verdicts) {
        Asked.Nothing -> Column(modifier.fillMaxWidth()) {
            WaHint("وصلك حديث ولا تعرف درجته؟ اكتب جزءًا منه لترى ما قاله العلماء فيه.", Modifier.padding(vertical = 14.dp))
            WaPrimaryButton("ابحث عن حكمه", onClick = onCheck, modifier = Modifier.fillMaxWidth().testTag("do_check"))
        }
        Asked.Waiting -> WaLoading(modifier.fillMaxWidth())
        is Asked.Problem -> Column(modifier.fillMaxWidth()) {
            Problem(verdicts.textAr)
            WaSecondaryButton("ابحث مرة أخرى", onClick = onCheck, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("do_check"))
        }
        is Asked.Found -> LazyColumn(modifier.fillMaxWidth().testTag("verdicts"), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
            item {
                Text("أحكام العلماء عليه", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
                Text(
                    if (verdicts.value.isEmpty()) "لا نتيجة لهذه الكلمات. وهذا لا يعني أن الحديث صحيح أو موضوع: قد يكون بلفظ آخر. جرّب كلمات غيرها."
                    else "اقرأ حكم كل عالم قبل أن تشارك الحديث.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                )
            }
            items(verdicts.value) { VerdictRow(it) }
        }
    }
}

@Composable
private fun VerdictRow(v: Verdict) {
    WaCard(Modifier.semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(v.scholar, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(
                    listOfNotNull(v.book.ifBlank { null }, v.page?.let { WaDates.digits(it) }).joinToString("، "),
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                )
            }
            Text(v.verdict, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Text(v.text, style = WaNaskhSmallStyle, color = WaTheme.colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}
