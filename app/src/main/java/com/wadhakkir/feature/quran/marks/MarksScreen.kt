package com.wadhakkir.feature.quran.marks

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.core.designsystem.theme.MarkPalettes
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import androidx.compose.ui.graphics.luminance
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.flow.map
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.data.SavedAyahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuranMarksViewModel(
    private val marks: QuranMarksRepository,
    quran: QuranTextRepository,
    private val ofTheDay: ContentRepository,
) : ViewModel() {
    /** Names of the suras, to say where a mark stands. */
    val names: StateFlow<Map<Int, String>> =
        quran.surahs().map { l -> l.associate { it.number to it.nameAr } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val all: StateFlow<List<QuranMarkEntity>> = marks.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** «آية اليوم» that were kept on the first page: they stay in their own table and are shown among the bookmarks. */
    val saved: StateFlow<List<SavedAyahEntity>> = ofTheDay.observeSaved().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var message: String? by mutableStateOf(null)
        private set

    fun shown() { message = null }
    fun remove(mark: QuranMarkEntity) { viewModelScope.launch { marks.remove(mark.id) } }
    fun removeSaved(ref: String) { viewModelScope.launch { ofTheDay.remove(ref) } }
    fun bookmark(place: MarkPlace, name: String, colour: MarkColour) { viewModelScope.launch { marks.bookmark(place, name, colour) } }
    fun note(place: MarkPlace, text: String) { viewModelScope.launch { marks.note(place, text) } }

    fun save(resolver: ContentResolver, to: Uri) = file("تعذّر حفظ النسخة.") {
        val copy = marks.copy()
        withContext(Dispatchers.IO) { (resolver.openOutputStream(to, "wt") ?: throw IOException("no file")).use { it.write(copy.toByteArray()) } }
        "حُفظت النسخة."
    }

    fun restore(resolver: ContentResolver, from: Uri) = file("هذا الملف ليس نسخة من علاماتك.") {
        val text = withContext(Dispatchers.IO) { (resolver.openInputStream(from) ?: throw IOException("no file")).bufferedReader().use { it.readText() } }
        val n = marks.restore(text)
        if (n == 0) "كل ما في النسخة موجود عندك." else "رجعت ${WaDates.formatNumber(n.toLong())} من علاماتك."
    }

    private fun file(failed: String, work: suspend () -> String) {
        viewModelScope.launch {
            message = try { work() } catch (_: IOException) { failed } catch (_: IllegalArgumentException) { failed } catch (_: SecurityException) { failed }
        }
    }
}

/** «سورة النور، الآية ٥»; for a word, [wordAr] is written too when it is known. */
fun MarkPlace.labelAr(names: Map<Int, String>, wordAr: String? = null): String {
    fun n(i: Int) = WaDates.formatNumber(i.toLong())
    val surahAr = "سورة ${names[surah].orEmpty()}"
    return when (scope) {
        MarkScope.PAGE -> "الصفحة ${n(page)}"
        MarkScope.SURAH -> surahAr
        MarkScope.AYAH -> "$surahAr، الآية ${n(ayah)}"
        MarkScope.WORD -> "$surahAr، الآية ${n(ayah)}، " + (wordAr?.let { "«$it»" } ?: "الكلمة ${n(word)}")
    }
}

/** «علاماتي»: bookmarks, coloured words and notes, and the one file that keeps a copy of them. */
@Composable
fun MarksScreen(viewModel: QuranMarksViewModel, onBack: () -> Unit, onOpen: (MarkPlace) -> Unit) {
    val all by viewModel.all.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val snackbar = remember { SnackbarHostState() }
    var kind by rememberSaveable { mutableStateOf(MarkKind.BOOKMARK) }
    var editing by remember { mutableStateOf<QuranMarkEntity?>(null) }
    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MarksCopy.MIME)) { uri -> uri?.let { viewModel.save(resolver, it) } }
    val restoreFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.restore(resolver, it) } }
    LaunchedEffect(viewModel.message) { viewModel.message?.let { snackbar.showSnackbar(it); viewModel.shown() } }
    editing?.let { m ->
        val place = m.place ?: return@let
        when (m.kindOf) {
            MarkKind.NOTE -> NoteDialog(place.labelAr(names), m.note, { viewModel.note(place, it); editing = null }) { editing = null }
            else -> BookmarkDialog(place.labelAr(names), m.name, m.colourOf, { name, colour -> viewModel.bookmark(place, name, colour); editing = null }) { editing = null }
        }
    }
    WaScreen(title = "علاماتي", onBack = onBack, snackbarHostState = snackbar) { padding ->
        val list = all.filter { it.kindOf == kind }.let { l -> if (kind == MarkKind.NOTE) l.sortedWith(compareBy({ it.surah }, { it.ayah }, { it.word }, { it.page })) else l }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("marks"),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 2.dp, bottom = WaTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "kinds") { WaTabs(MarkKind.entries.map { it.labelAr }, kind.ordinal) { kind = MarkKind.entries[it] } }
            if (list.isEmpty() && (kind != MarkKind.BOOKMARK || saved.isEmpty())) item(key = "none") {
                WaHint(
                    when (kind) {
                        MarkKind.BOOKMARK -> "لا فواصل بعد. المس كلمة في المصحف ثم «فاصل»."
                        MarkKind.COLOUR -> "لا كلمات ملوّنة بعد. المس كلمة في المصحف ثم «تلوين»."
                        MarkKind.NOTE -> "لا تعليقات بعد. المس كلمة في المصحف ثم «تعليق»."
                    },
                )
            }
            items(list, key = { it.id }) { m ->
                val place = m.place ?: return@items
                OneMark(m, place.labelAr(names), { onOpen(place) }, { editing = m }, { viewModel.remove(m) })
            }
            if (kind == MarkKind.BOOKMARK) items(saved, key = { "d${it.ref}" }) { d ->
                WaCard(label = "سورة ${d.surahNameAr}، الآية ${WaDates.formatNumber(d.ayahStart.toLong())}", aside = "آية اليوم", padding = CardPaddingWithActions) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        WaTextAction("افتح", { onOpen(MarkPlace.ayah(d.surahNumber, d.ayahStart)) }, icon = WaIcons.Quran)
                        WaTextAction("إزالة", { viewModel.removeSaved(d.ref) })
                    }
                }
            }
            item(key = "copy") {
                WaCard(label = "نسخة من علاماتك") {
                    WaHint("علاماتك على هاتفك فقط. احفظ نسخة منها في ملف تختار مكانه، واسترجعها على هاتف آخر.", Modifier.padding(top = 4.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WaSecondaryButton("احفظ نسخة", { runCatching { saveTo.launch(MarksCopy.FILE_NAME) } }, Modifier.weight(1f).testTag("save_copy"), enabled = all.isNotEmpty())
                        WaSecondaryButton("استرجع نسخة", { runCatching { restoreFrom.launch(arrayOf("*/*")) } }, Modifier.weight(1f).testTag("restore_copy"))
                    }
                }
            }
        }
    }
}

@Composable
private fun OneMark(m: QuranMarkEntity, where: String, onOpen: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    WaCard(padding = CardPaddingWithActions) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "فتح في المصحف", onClick = onOpen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (m.kindOf != MarkKind.NOTE) ColourDot(m.colourOf)
            Column(Modifier.weight(1f)) {
                if (m.name.isNotEmpty()) Text(m.name, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(where, style = if (m.name.isEmpty()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall, color = if (m.name.isEmpty()) WaTheme.colors.label else WaTheme.colors.textSecondary)
                if (m.note.isNotEmpty()) Text(m.note, style = WaReadingStyle, color = WaTheme.colors.textPrimary)
            }
        }
        val rest: @Composable () -> Unit = {
            if (m.kindOf != MarkKind.COLOUR) WaTextAction("تعديل", onEdit)
            WaTextAction("إزالة", onRemove)
        }
        if (m.kindOf == MarkKind.NOTE) CopyShareRow(where, first = rest) { ShareText.of(where, m.note) } else Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { rest() }
    }
}

@Composable
private fun ColourDot(colour: MarkColour, size: Int = 24) {
    val dark = WaTheme.colors.page.luminance() < 0.5f
    Box(Modifier.size(size.dp).background(MarkPalettes.of(colour, dark), CircleShape).border(1.dp, WaTheme.colors.textSecondary, CircleShape))
}

/** Four soft colours beside each other; a ring and its name say which one is chosen. */
@Composable
fun ColourChoice(selected: MarkColour?, modifier: Modifier = Modifier, onSelect: (MarkColour) -> Unit) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        MarkColour.entries.forEach { c ->
            Column(
                Modifier.selectable(selected = c == selected, role = Role.RadioButton) { onSelect(c) }.widthIn(min = 52.dp).padding(vertical = 6.dp).testTag("colour_${c.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(40.dp).border(2.dp, if (c == selected) WaTheme.colors.accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) { ColourDot(c, 30) }
                Text(c.labelAr, style = MaterialTheme.typography.labelSmall, color = if (c == selected) WaTheme.colors.accent else WaTheme.colors.textSecondary)
            }
        }
    }
}

/** «فاصل»: a name if the user wants one, and a colour. */
@Composable
fun BookmarkDialog(where: String, name: String, colour: MarkColour, onSave: (String, MarkColour) -> Unit, onRemove: (() -> Unit)? = null, onDismiss: () -> Unit) {
    var words by rememberSaveable { mutableStateOf(name) }
    var chosen by rememberSaveable { mutableStateOf(colour) }
    MarkDialog("فاصل", where, { onSave(words, chosen) }, onDismiss) {
        OutlinedTextField(words, { words = it.take(60) }, label = { Text("اسم الفاصل (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("mark_name"))
        ColourChoice(chosen) { chosen = it }
        if (onRemove != null) WaTextAction("احذف الفاصل", onRemove, Modifier.testTag("mark_remove"))
    }
}

/** «تلوين». [onClear] is given when the place has a colour now. */
@Composable
fun ColourDialog(where: String, colour: MarkColour?, onChoose: (MarkColour) -> Unit, onClear: (() -> Unit)?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text("تلوين", style = MaterialTheme.typography.titleMedium) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) { WaHint(where); ColourChoice(colour, onSelect = onChoose) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
        dismissButton = { if (onClear != null) TextButton(onClick = onClear) { Text("إزالة اللون") } },
    )
}

/** «تعليق»: saving an empty note takes it away. */
@Composable
fun NoteDialog(where: String, note: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var words by rememberSaveable { mutableStateOf(note) }
    MarkDialog("تعليق", where, { onSave(words) }, onDismiss) {
        OutlinedTextField(words, { words = it }, label = { Text("تعليقك") }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth().testTag("mark_note"))
    }
}

@Composable
private fun MarkDialog(title: String, where: String, onSave: () -> Unit, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) { WaHint(where); content() } },
        confirmButton = { TextButton(onClick = onSave) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}
