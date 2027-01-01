package com.wadhakkir.feature.quran.mushaf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.theme.MarkPalettes
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.khatma.KhatmaRepository
import com.wadhakkir.feature.quran.khatma.PartDoneDialog
import com.wadhakkir.feature.quran.marks.BookmarkDialog
import com.wadhakkir.feature.quran.marks.ColourDialog
import com.wadhakkir.feature.quran.marks.MarkColour
import com.wadhakkir.feature.quran.marks.MarkKind
import com.wadhakkir.feature.quran.marks.MarkPlace
import com.wadhakkir.feature.quran.marks.MarkScope
import com.wadhakkir.feature.quran.marks.NoteDialog
import com.wadhakkir.feature.quran.marks.QuranMarksRepository
import com.wadhakkir.feature.quran.marks.labelAr
import com.wadhakkir.feature.quran.share.AyahShareDialog
import com.wadhakkir.feature.quran.share.SharedAyat
import kotlinx.coroutines.launch

/** Where the pages around the Mushaf are. */
class MushafDoors(
    val onBack: () -> Unit,
    val onIndex: () -> Unit,
    val onSearch: () -> Unit,
    val onVoices: (page: Int) -> Unit,
    val onPauseSigns: () -> Unit,
    val onReferences: () -> Unit,
    val onPlan: () -> Unit,
    val onMarks: () -> Unit,
    val onTest: () -> Unit,
)

private enum class Asking { BOOKMARK, COLOUR, NOTE, SHARE }

private data class Asked(val what: Asking, val place: MarkPlace)

/** The Mushaf with the user's marks, the plan of the wird and the sharing around it. */
@Composable
fun MushafRoute(viewModel: MushafViewModel, marks: QuranMarksRepository, khatma: KhatmaRepository, doors: MushafDoors, hideAtStart: Boolean = false, inKhatma: Boolean = false) {
    val scope = rememberCoroutineScope()
    val saved by remember(marks) { marks.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asked by remember { mutableStateOf<Asked?>(null) }
    var partDone by remember { mutableStateOf<Boolean?>(null) }
    val dark = state.paper.colors.dark
    val painted = remember(saved, dark) {
        saved.filter { it.kindOf == MarkKind.COLOUR }.mapNotNull { m ->
            val place = m.place ?: return@mapNotNull null
            when (place.scope) {
                MarkScope.WORD -> MushafChoice(place.surah, place.ayah, place.word) to MarkPalettes.of(m.colourOf, dark)
                MarkScope.AYAH -> MushafChoice(place.surah, place.ayah) to MarkPalettes.of(m.colourOf, dark)
                else -> null
            }
        }
    }
    val bookmarks = remember(saved) { saved.filter { it.kindOf == MarkKind.BOOKMARK }.mapNotNull { it.place } }
    fun placeOf(c: MushafChoice): MarkPlace = c.word?.let { MarkPlace.word(c.surah, c.ayah, it) } ?: MarkPlace.ayah(c.surah, c.ayah)
    MushafScreen(
        viewModel,
        MushafActions(
            onBack = doors.onBack, onIndex = doors.onIndex, onSearch = doors.onSearch, onVoices = doors.onVoices, onPauseSigns = doors.onPauseSigns,
            onReferences = doors.onReferences, onPlan = doors.onPlan, onMarks = doors.onMarks, onTest = { doors.onTest() },
            onBookmark = { choice, page -> asked = Asked(Asking.BOOKMARK, choice?.let { MarkPlace.ayah(it.surah, it.ayah) } ?: MarkPlace.page(page)) },
            onColour = { asked = Asked(Asking.COLOUR, placeOf(it)) },
            onNote = { asked = Asked(Asking.NOTE, placeOf(it)) },
            onShareAyah = { asked = Asked(Asking.SHARE, MarkPlace.ayah(it.surah, it.ayah)) },
            onRead = { page ->
                scope.launch { keepRunning("WaQuran", "read") { khatma.read(page, WaDates.todayEpochDay(), inKhatma).let { if (it.partJustDone) partDone = it.khatmaJustDone } } }
            },
            painted = painted,
            bookmarkedAyat = remember(bookmarks) { bookmarks.filter { it.scope == MarkScope.AYAH }.map { "${it.surah}:${it.ayah}" }.toSet() },
            bookmarkedPages = remember(bookmarks) { bookmarks.filter { it.scope == MarkScope.PAGE }.map { it.page }.toSet() },
        ),
        hideAtStart,
    )
    partDone?.let { whole ->
        PartDoneDialog(
            whole, onGoOn = { partDone = null; scope.launch { keepRunning("WaQuran", "go on") { khatma.goOn(WaDates.todayEpochDay()) } } },
            onEnough = { partDone = null; doors.onBack() },
        )
    }
    val now = asked ?: return
    val book = state.book ?: return
    val names = remember(book) { (1..114).associateWith(book::name) }
    val where = now.place.labelAr(names)
    fun mark(kind: MarkKind) = saved.firstOrNull { it.kindOf == kind && it.place == now.place }
    fun done(change: suspend () -> Unit) { asked = null; scope.launch { keepRunning("WaQuran", "mark") { change() } } }
    when (now.what) {
        Asking.BOOKMARK -> BookmarkDialog(where, mark(MarkKind.BOOKMARK)?.name.orEmpty(), mark(MarkKind.BOOKMARK)?.colourOf ?: MarkColour.GREEN, { name, colour -> done { marks.bookmark(now.place, name, colour) } },
            if (mark(MarkKind.BOOKMARK) == null) null else ({ done { marks.remove(MarkKind.BOOKMARK, now.place) } }),
        ) { asked = null }
        Asking.COLOUR -> ColourDialog(
            where, mark(MarkKind.COLOUR)?.colourOf, { done { marks.colour(now.place, it) } },
            if (mark(MarkKind.COLOUR) == null) null else ({ done { marks.remove(MarkKind.COLOUR, now.place) } }),
        ) { asked = null }
        Asking.NOTE -> NoteDialog(where, mark(MarkKind.NOTE)?.note.orEmpty(), { done { marks.note(now.place, it) } }) { asked = null }
        Asking.SHARE -> AyahShareDialog(SharedAyat(names[now.place.surah].orEmpty(), now.place.ayah, listOf(book.quran[now.place.surah - 1][now.place.ayah - 1]))) { asked = null }
    }
}
