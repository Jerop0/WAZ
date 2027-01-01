package com.wadhakkir.feature.quran.mushaf

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.QURAN_TEXT_DEFAULT
import com.wadhakkir.feature.quran.box.BoxLine
import com.wadhakkir.feature.quran.box.BoxLines
import com.wadhakkir.feature.quran.box.BoxTab
import com.wadhakkir.feature.quran.box.Occurrences
import com.wadhakkir.feature.quran.box.WordPlaces
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.find.QuranQuarters
import com.wadhakkir.feature.quran.find.Quarter
import com.wadhakkir.feature.quran.voice.QuranVoice
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The box over the page: nothing, the small one, or the full one. */
enum class BoxKind { NONE, SMALL, FULL }

data class MushafState(
    val book: MushafBook? = null,
    val quarters: List<Quarter> = emptyList(),
    val startPage: Int = 1,
    /** The page that is open. */
    val page: Int = 1,
    val paper: MushafPaper = MushafPaper.CREAM,
    /** «نص متصل»: the text of the page at any size, with scrolling. */
    val flowing: Boolean = false,
    val textSize: Int = QURAN_TEXT_DEFAULT,
    /** Null while the colours are off. */
    val tajweed: Tajweed? = null,
    /** The strip that names the colours is open. The letters keep their colours without it. */
    val legend: Boolean = true,
    val choice: MushafChoice? = null,
    val box: BoxKind = BoxKind.NONE,
    val tab: BoxTab = BoxTab.AYAH,
    /** The chosen line of each tab. */
    val line: Map<BoxTab, String> = emptyMap(),
    /** What the small box shows about the touched word. */
    val work: QuranWork = QuranWork.MEANING,
    /** What is known about the chosen place, by the name of the line. A line that is missing is on its way. */
    val answers: Map<String, NoteAnswer> = emptyMap(),
    val occurrences: Occurrences? = null,
    val picture: File? = null,
    val works: QuranWorks? = null,
    val translation: String? = null,
    val bookmarks: Set<String> = emptySet(),
    /** Said once under the page: this recitation has no time for the word. */
    val noWordSound: Boolean = false,
)

/** The Mushaf at one place. The last place is saved by itself, in the same settings as before. */
class MushafViewModel(
    application: Application,
    private val prefs: AppPrefs,
    private val bookmarks: QuranBookmarkRepository,
    private val openAt: MushafChoice?,
) : AndroidViewModel(application) {
    private val own = application.getSharedPreferences("mushaf_page", Context.MODE_PRIVATE)
    private val texts = QuranTextsClient(File(application.filesDir, "quran_texts"))
    val voice: QuranVoice = QuranVoice.of(application)
    private var loading: Job? = null
    private var ahead: Job? = null
    private var packs: Job? = null
    private var packsOf = 0

    private val inner = MutableStateFlow(
        MushafState(
            paper = MushafPaper.entries.firstOrNull { it.name == own.getString(PAPER, null) } ?: MushafPaper.CREAM,
            flowing = own.getBoolean(FLOWING, false),
            legend = own.getBoolean(LEGEND, true),
            tab = BoxTab.entries.firstOrNull { it.name == own.getString(TAB, null) } ?: BoxTab.AYAH,
            translation = own.getString(TRANSLATION, null),
        ),
    )

    val state: StateFlow<MushafState> = combine(inner, bookmarks.observeRefs(), prefs.settings) { s, refs, settings ->
        s.copy(bookmarks = refs.toSet(), textSize = settings.quranTextSize)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), inner.value)

    init {
        viewModelScope.launch {
            val book = MushafBook.open(application)
            val last = prefs.settings.first()
            val place = openAt ?: MushafChoice(last.lastQuranSurah.coerceIn(1, 114), last.lastQuranAyah.coerceAtLeast(1))
            val page = book.pageOf(place.surah, place.ayah)
            val quarters = withContext(Dispatchers.Default) { QuranQuarters.of(book.quran) }
            inner.update { it.copy(book = book, quarters = quarters, startPage = page, page = page) }
            if (own.getBoolean(COLOURS, false)) setTajweed(true)
        }
    }

    fun opened(page: Int) {
        val book = inner.value.book ?: return
        inner.update { it.copy(page = page) }
        val words = book.layout.page(page).words
        val first = words.first()
        viewModelScope.launch { prefs.setLastQuranPosition(first.surah, first.ayah) }
        // The texts of this page, one after the other, once the reader stays on it.
        ahead?.cancel()
        ahead = viewModelScope.launch {
            delay(STAYS)
            for ((surah, ayah) in words.map { it.surah to it.ayah }.distinct()) for (work in AHEAD) {
                if (texts.note(work, surah, ayah, 1, page) == NoteAnswer.Silent) return@launch
            }
        }
        bringPacks(first.surah)
    }

    /** The open surah and the next one, a file for each book, so that a touch answers at once and without internet too. */
    private fun bringPacks(surah: Int) {
        if (surah == packsOf) return
        packsOf = surah
        packs?.cancel()
        packs = viewModelScope.launch {
            delay(STAYS)
            val metered = getApplication<Application>().getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
            val works = if (metered) PACKS else PACKS + PACKS_ON_WIFI
            for (s in listOf(surah, surah + 1).filter { it <= 114 }) for (work in works) {
                if (!texts.bringPack(work, s)) {
                    // Another page of this surah tries again.
                    packsOf = 0
                    return@launch
                }
            }
        }
    }

    fun setPaper(paper: MushafPaper) {
        own.edit().putString(PAPER, paper.name).apply { if (paper != MushafPaper.NIGHT) putString(LIGHT, paper.name) }.apply()
        inner.update { it.copy(paper = paper) }
    }

    /** Night, or back to the light paper that was used last. */
    fun turnNight() = setPaper(
        if (inner.value.paper != MushafPaper.NIGHT) MushafPaper.NIGHT
        else MushafPaper.entries.firstOrNull { it != MushafPaper.NIGHT && it.name == own.getString(LIGHT, null) } ?: MushafPaper.CREAM,
    )

    fun setLegend(open: Boolean) {
        own.edit().putBoolean(LEGEND, open).apply()
        inner.update { it.copy(legend = open) }
    }

    fun setFlowing(on: Boolean) {
        own.edit().putBoolean(FLOWING, on).apply()
        inner.update { it.copy(flowing = on, startPage = it.page) }
    }

    fun setTextSize(size: Int) { viewModelScope.launch { prefs.setQuranTextSize(size) } }

    fun setTajweed(on: Boolean) {
        own.edit().putBoolean(COLOURS, on).apply()
        if (!on) inner.update { it.copy(tajweed = null) } else viewModelScope.launch { Tajweed.of(getApplication<Application>()).let { t -> inner.update { it.copy(tajweed = t) } } }
    }

    // ---- the boxes -----------------------------------------------------------------------------------------------

    /** A touched word: the small box. */
    fun choose(word: MushafWord) {
        place(MushafChoice(word.surah, word.ayah, word.word), BoxKind.SMALL)
        inner.update { it.copy(work = QuranWork.MEANING) }
        askParts()
    }

    /** A word named inside the open box: the box goes there and stays as it is. */
    fun chooseAt(at: MushafChoice) {
        val s = inner.value
        place(at, s.box)
        if (s.box == BoxKind.SMALL) askParts() else openTab(BoxTab.WORD)
    }

    /** A touched ayah number: the full box on «الآية». */
    fun chooseAyah(word: MushafWord) {
        place(MushafChoice(word.surah, word.ayah), BoxKind.FULL)
        openTab(BoxTab.AYAH)
    }

    private fun place(at: MushafChoice, box: BoxKind) = inner.update { it.copy(choice = at, box = box, answers = emptyMap(), occurrences = null, picture = null, noWordSound = false) }

    fun close() {
        loading?.cancel()
        inner.update { it.copy(choice = null, box = BoxKind.NONE, answers = emptyMap(), occurrences = null, picture = null) }
    }

    /** «المزيد» of the small box: the full one, on the tab it had last. */
    fun more() {
        inner.update { it.copy(box = BoxKind.FULL) }
        openTab(inner.value.tab)
    }

    fun openTab(tab: BoxTab) {
        own.edit().putString(TAB, tab.name).apply()
        inner.update { s -> s.copy(tab = tab, choice = s.choice?.let { if (tab == BoxTab.WORD && it.word == null) it.copy(word = 1) else it }) }
        val s = inner.value
        val lines = BoxLines.of(tab, s.choice?.surah ?: return)
        // Without internet each book says at once whether the phone has kept it; otherwise one is asked for when it is opened.
        ask(if (isOffline()) lines.sortedByDescending { it.id == s.line[tab] } else BoxLines.first(lines, s.line[tab]))
    }

    fun openLine(line: BoxLine) {
        val s = inner.value
        inner.update { it.copy(line = it.line + (s.tab to line.id)) }
        if (line.id !in s.answers || s.answers[line.id] == NoteAnswer.Silent) {
            inner.update { it.copy(answers = it.answers.filterNot { (id, a) -> id == line.id && a == NoteAnswer.Silent }) }
            ask(BoxLines.first(BoxLines.of(s.tab, s.choice?.surah ?: return), line.id))
        }
    }

    /** Another part of the small box. What did not come is asked again; the rest is there already. */
    fun openWork(work: QuranWork) {
        inner.update { it.copy(work = work, answers = it.answers.filterValues { a -> a != NoteAnswer.Silent }) }
        askParts()
    }

    /** All four parts, the chosen one first, so that changing between them does not wait. */
    private fun askParts() = ask(BoxLines.PARTS.sortedByDescending { it == inner.value.work }.map { BoxLine.Text(it) })

    private fun ask(lines: List<BoxLine>) {
        loading?.cancel()
        val c = inner.value.choice ?: return
        val book = inner.value.book ?: return
        loading = viewModelScope.launch {
            val silent = LinkedHashSet<BoxLine>()
            // What lies in the app answers at once, before the server is even asked which books it has.
            val (here, later) = lines.partition { it is BoxLine.Text && it.work.isBundled && it.work != QuranWork.PICTURE }
            for (line in here) if (line is BoxLine.Text && line.id !in inner.value.answers) answer(c, line, note(book, c, line.work), silent)
            val waiting = ArrayDeque(later)
            if (waiting.isEmpty()) return@launch
            var rest = FIRST_REST
            while (waiting.isNotEmpty() || silent.isNotEmpty()) {
                if (waiting.isEmpty()) {
                    // What did not come is asked again by itself while the box is open.
                    delay(rest)
                    rest = (rest * 2).coerceAtMost(LONGEST_REST)
                    waiting += silent
                    silent.clear()
                }
                val line = waiting.removeFirst()
                val s = inner.value
                if (s.choice != c) return@launch
                // Only what our server gives needs its list.
                if (s.works == null && line != BoxLine.Count && (line !is BoxLine.Text || line.work.slug == null && !line.work.isBundled)) {
                    val works = texts.works()
                    if (works == null) { silent += line; continue }
                    inner.update { it.copy(works = works) }
                }
                if (s.answers[line.id].let { it != null && it != NoteAnswer.Silent } || !BoxLines.isOn(line, inner.value.works?.on)) continue
                when (line) {
                    is BoxLine.Text -> answer(c, line, note(book, c, line.work), silent)
                    BoxLine.Translation -> s.translation?.let { answer(c, line, texts.translation(it, c.surah, c.ayah), silent) }
                    BoxLine.Count -> WordPlaces.of(book, c)?.let { found -> inner.update { if (it.choice == c) it.copy(occurrences = found) else it } }
                }
            }
        }
    }

    private suspend fun note(book: MushafBook, c: MushafChoice, work: QuranWork): NoteAnswer {
        val word = c.word ?: 1
        if (work.isBundled) {
            val got = withContext(Dispatchers.IO) { BundledTexts.of(getApplication<Application>(), book.layout).note(work, c.surah, c.ayah, word) }
            if (work != QuranWork.PICTURE || got !is NoteAnswer.Found) return got
            // The app knows which words have a picture; the picture itself comes from our server, and without it there is nothing to show.
            val file = texts.picture("/api/v1/quran-image/${c.surah}/${c.ayah}/${SourcePlaces.word(c.surah, c.ayah, word)}") ?: return NoteAnswer.Nothing
            inner.update { if (it.choice == c) it.copy(picture = file) else it }
            return got
        }
        return texts.note(work, c.surah, c.ayah, word, book.pageOf(c.surah, c.ayah))
    }

    private fun isOffline(): Boolean = getApplication<Application>().getSystemService(ConnectivityManager::class.java).activeNetwork == null

    private fun answer(c: MushafChoice, line: BoxLine, answer: NoteAnswer, silent: MutableSet<BoxLine>) {
        if (answer == NoteAnswer.Silent) {
            silent += line
            // With internet the text is still on its way; without it the box says what is needed.
            if (!isOffline()) return
        }
        inner.update { if (it.choice == c) it.copy(answers = it.answers + (line.id to answer)) else it }
    }

    fun setTranslation(key: String) {
        own.edit().putString(TRANSLATION, key).apply()
        inner.update { it.copy(translation = key, answers = it.answers - BoxLine.Translation.id) }
        ask(listOf(BoxLine.Translation))
    }

    /** The next or the one before: a word, an ayah, a page or a surah, by the open tab. Returns the page it is on. */
    fun step(by: Int): Int? {
        val s = inner.value
        val book = s.book ?: return null
        val c = s.choice ?: return null
        val to = neighbour(book, c, if (s.box == BoxKind.SMALL) BoxTab.WORD else s.tab, by) ?: return null
        place(to, s.box)
        // The chosen part stays while going from word to word.
        if (s.box == BoxKind.SMALL) askParts() else openTab(s.tab)
        return book.pageOf(to.surah, to.ayah)
    }

    /** False at the first and the last word of the Quran: the arrow is gone there. */
    fun hasWord(by: Int): Boolean = inner.value.let { s -> neighbour(s.book ?: return false, s.choice ?: return false, BoxTab.WORD, by) != null }

    private fun neighbour(book: MushafBook, c: MushafChoice, tab: BoxTab, by: Int): MushafChoice? {
        val counts = book.index.suraAyahCounts
        fun ayah(surah: Int, ayah: Int): MushafChoice? = when {
            ayah < 1 -> if (surah > 1) MushafChoice(surah - 1, counts[surah - 2]) else null
            ayah > counts[surah - 1] -> if (surah < 114) MushafChoice(surah + 1, 1) else null
            else -> MushafChoice(surah, ayah)
        }
        return when (tab) {
            BoxTab.SURAH -> (c.surah + by).takeIf { it in 1..114 }?.let { MushafChoice(it, 1) }
            BoxTab.PAGE -> (book.pageOf(c.surah, c.ayah) + by).takeIf { it in 1..MushafLayout.PAGES }?.let { p -> book.index.firstAyahOf(p).let { MushafChoice(it.first, it.second) } }
            BoxTab.AYAH -> ayah(c.surah, c.ayah + by)
            BoxTab.WORD -> {
                val word = (c.word ?: 1) + by
                when {
                    word < 1 -> ayah(c.surah, c.ayah - 1)?.let { it.copy(word = book.layout.wordCount(it.surah, it.ayah)) }
                    word > book.layout.wordCount(c.surah, c.ayah) -> ayah(c.surah, c.ayah + 1)?.copy(word = 1)
                    else -> c.copy(word = word)
                }
            }
        }
    }

    fun toggleBookmark(at: MushafChoice) {
        val book = inner.value.book ?: return
        viewModelScope.launch { bookmarks.toggle(at.surah, at.ayah, book.name(at.surah), book.quran[at.surah - 1][at.ayah - 1]) }
    }

    // ---- the voice -----------------------------------------------------------------------------------------------

    fun hearWord(at: MushafChoice, slowly: Boolean) {
        inner.update { it.copy(noWordSound = false) }
        voice.word(at.surah, at.ayah, at.word ?: 1, slowly) { inner.update { it.copy(noWordSound = true) } }
    }

    /** What «استمع» means at this place: the word, the ayah, the page or the surah. */
    fun hear() {
        val s = inner.value
        val c = s.choice ?: return voice.page(s.page)
        when {
            s.box == BoxKind.SMALL || s.tab == BoxTab.WORD -> hearWord(c, slowly = false)
            s.tab == BoxTab.SURAH -> voice.surah(c.surah)
            s.tab == BoxTab.PAGE -> s.book?.let { voice.page(it.pageOf(c.surah, c.ayah)) }
            else -> voice.ayah(c.surah, c.ayah)
        }
    }

    private companion object {
        const val PAPER = "paper"
        const val LIGHT = "light_paper"
        const val LEGEND = "legend"
        const val FLOWING = "flowing"
        const val COLOURS = "tajweed"
        const val TAB = "box_tab"
        const val TRANSLATION = "translation"
        const val STAYS = 1_500L
        val AHEAD = listOf(QuranWork.MOYASSAR)
        /** Small files. */
        val PACKS = listOf(QuranWork.MOYASSAR, QuranWork.SERAJ, QuranWork.FAWAED)
        val PACKS_ON_WIFI = listOf(
            QuranWork.SAADI, QuranWork.EERAB_AYAH, QuranWork.TAJWEED, QuranWork.NOZOOL, QuranWork.COUNT, QuranWork.NAMES, QuranWork.MAKKI, QuranWork.MAKKI_LATER, QuranWork.COUNT_LATER,
            QuranWork.EERAB_FULL, QuranWork.KATHEER, QuranWork.BAGHAWY, QuranWork.TABARY,
        )
        const val FIRST_REST = 4_000L
        const val LONGEST_REST = 60_000L
    }
}
