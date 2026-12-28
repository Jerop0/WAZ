package com.wadhakkir.feature.quran.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.box.QuranIcons
import com.wadhakkir.feature.quran.mushaf.BarItem
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.QuranColors
import kotlinx.coroutines.launch

private fun n(v: Int) = WaDates.formatNumber(v.toLong())
private fun megabytes(bytes: Long) = WaDates.digits(String.format(java.util.Locale.ROOT, "%.1f", bytes / 1_000_000.0)).replace('.', '٫') + " ميجابايت"

/** The player under the page, on the colour of the paper. It takes the place of the reading bar. */
@Composable
fun PlayerBar(state: VoiceState, voice: QuranVoice, book: MushafBook, colors: QuranColors, onVoices: () -> Unit, onHide: () -> Unit) {
    val now = state.now ?: return
    var stops by remember { mutableStateOf(false) }
    var speeds by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp).testTag("player")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "القارئ والتكرار", onClick = onVoices).padding(vertical = 4.dp)) {
                Text(state.reciter?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Text(
                    when {
                        state.failed -> "تعذّر التحميل، حاول مرة أخرى"
                        state.loading -> "جارٍ التحميل…"
                        now.isBasmala -> "سورة ${book.name(now.surah)}"
                        else -> "الآية ${n(now.ayah)} · الصفحة ${n(book.pageOf(now.surah, now.ayah))}"
                    },
                    style = MaterialTheme.typography.labelSmall, color = colors.text2,
                )
            }
            IconButton(onClick = voice::previous) { Icon(QuranIcons.Before, contentDescription = "الآية السابقة", tint = colors.action) }
            IconButton(onClick = { if (state.failed) voice.again() else voice.toggle() }, modifier = Modifier.testTag("play_pause")) {
                Icon(if (state.playing) QuranIcons.Pause else WaIcons.Play, contentDescription = if (state.playing) "إيقاف مؤقت" else "تشغيل", tint = colors.action, modifier = Modifier.size(30.dp))
            }
            IconButton(onClick = voice::next) { Icon(QuranIcons.After, contentDescription = "الآية التالية", tint = colors.action) }
        }
        HorizontalDivider(color = colors.line)
        Row(Modifier.fillMaxWidth()) {
            val each = Modifier.weight(1f)
            BarItem(QuranIcons.Repeat, "كرّر", colors, each, onClick = onVoices)
            Box(each) {
                BarItem(QuranIcons.Timer, "توقف بعد", colors, Modifier.fillMaxWidth()) { stops = true }
                Choices(stops, StopAfter.entries.map { it.labelAr }, state.stop.ordinal, { stops = false }) { voice.setStop(StopAfter.entries[it]) }
            }
            BarItem(QuranIcons.Eye, "للحفظ", colors, each, onClick = onHide)
            Box(each) {
                BarItem(QuranIcons.Speed, "السرعة", colors, Modifier.fillMaxWidth()) { speeds = true }
                Choices(speeds, Speed.entries.map { it.labelAr }, state.speed.ordinal, { speeds = false }) { voice.setSpeed(Speed.entries[it]) }
            }
            BarItem(WaIcons.Close, "إغلاق", colors, each.testTag("player_close"), onClick = voice::close)
        }
    }
}

@Composable
private fun Choices(open: Boolean, names: List<String>, chosen: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    DropdownMenu(open, onDismissRequest = onDismiss, containerColor = WaTheme.colors.card) {
        names.forEachIndexed { i, name ->
            DropdownMenuItem(
                text = { Text(name, style = MaterialTheme.typography.bodyLarge, color = if (i == chosen) WaTheme.colors.accent else WaTheme.colors.textPrimary) },
                onClick = { onDismiss(); onPick(i) },
            )
        }
    }
}

/** «القارئ والتكرار», for the ayat of [page]. */
@Composable
fun VoiceScreen(voice: QuranVoice, page: Int, onBack: () -> Unit, onStarted: () -> Unit) {
    val state by voice.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val book by produceState<MushafBook?>(null, context) { value = MushafBook.open(context) }
    val own by produceState(emptyList<Reciter>()) { value = voice.store.reciters(); voice.reciter() }
    val offered by produceState<Pair<List<Reciter>, Boolean>?>(null) { value = voice.store.offered() }
    var all by rememberSaveable { mutableStateOf(false) }
    val b = book
    if (all) {
        AllReciters(voice, state.reciter, onBack = { all = false })
        return
    }
    WaScreen(title = "القارئ والتكرار", onBack = onBack) { padding ->
        if (b == null) return@WaScreen
        val range = remember(b, page) { VoiceQueue.page(page, b.index) }
        // Everything here is about one surah: the one the page begins with.
        val surah = range.first.surah
        val count = b.index.suraAyahCounts[surah - 1]
        var from by rememberSaveable { mutableIntStateOf(range.first.ayah) }
        var to by rememberSaveable { mutableIntStateOf(if (range.second.surah == surah) range.second.ayah else count) }
        var each by rememberSaveable { mutableIntStateOf(1) }
        var whole by rememberSaveable { mutableIntStateOf(1) }
        var pause by rememberSaveable { mutableStateOf(false) }
        var asking by remember { mutableStateOf<String?>(null) }
        WaCards(padding, Modifier.testTag("voices")) {
            WaRows {
                (offered?.first ?: own).forEach { r -> ReciterRow(r, r.id == state.reciter?.id, voice, surah) { voice.choose(r) } }
                state.reciter?.takeIf { !it.wordByWord }?.let { r -> ReciterRow(r, true, voice, surah) {} }
            }
            if (offered?.second != false) WaTextAction("كل القراء", { all = true }, Modifier.testTag("all_reciters"))
            SectionHeader("التكرار للحفظ")
            WaRows {
                WaValueRow("سورة ${b.name(surah)}، من الآية ${n(from)} إلى الآية ${n(to)}", "تغيير") { asking = "range" }
                WaValueRow("كل آية", times(each)) { asking = "each" }
                WaValueRow("المقطع كله", times(whole)) { asking = "whole" }
                WaSwitchRow("سكتة بعد كل آية", pause, about = "بقدر الآية، لتردّدها.") { pause = it }
                WaValueRow("توقف بعد", state.stop.labelAr) { asking = "stop" }
                WaValueRow("السرعة", state.speed.labelAr) { asking = "speed" }
            }
            WaPrimaryButton("ابدأ", { voice.play(Heard(surah, from), Heard(surah, to), Repeat(each, whole, pause)); onStarted() }, Modifier.fillMaxWidth().testTag("voice_start"))
            state.reciter?.let { SaveCard(voice, it, surah, b.name(surah), count) }
        }
        val close = { asking = null }
        when (asking) {
            "range" -> RangeDialog(from, to, count, close) { a, z -> from = a; to = z }
            "each" -> PickDialog("كل آية", COUNTS.map(::times), COUNTS.indexOf(each), close) { each = COUNTS[it] }
            "whole" -> PickDialog("المقطع كله", COUNTS.map(::times), COUNTS.indexOf(whole), close) { whole = COUNTS[it] }
            "stop" -> PickDialog("توقف بعد", StopAfter.entries.map { it.labelAr }, state.stop.ordinal, close) { voice.setStop(StopAfter.entries[it]) }
            "speed" -> PickDialog("السرعة", Speed.entries.map { it.labelAr }, state.speed.ordinal, close) { voice.setSpeed(Speed.entries[it]) }
        }
    }
}

private val COUNTS = listOf(1, 2, 3, 5, 7, 10, 20)
private fun times(k: Int) = when (k) { 1 -> "مرة واحدة"; 2 -> "مرتان"; in 3..10 -> "${n(k)} مرات"; else -> "${n(k)} مرة" }

@Composable
private fun ReciterRow(r: Reciter, chosen: Boolean, voice: QuranVoice, surah: Int, onChoose: () -> Unit) {
    WaRadioRow(
        r.name, chosen, Modifier.testTag("reciter_${r.id}"), about = r.aboutAr,
        trailing = { IconButton(onClick = { onChoose(); voice.ayah(surah, 1) }) { Icon(WaIcons.Play, contentDescription = "اسمع ${r.name}", tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp)) } },
        onSelect = onChoose,
    )
}

/** «كل القراء»: Hafs with the whole Quran, from mp3quran.net. */
@Composable
private fun AllReciters(voice: QuranVoice, mine: Reciter?, onBack: () -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    var tries by remember { mutableIntStateOf(0) }
    var waiting by remember { mutableStateOf(true) }
    val list by produceState<List<Reciter>?>(null, tries) { waiting = true; value = voice.store.allReciters(); waiting = false }
    androidx.activity.compose.BackHandler(onBack = onBack)
    WaScreen(title = "كل القراء", onBack = onBack) { padding ->
        LazyColumn(androidx.compose.ui.Modifier.padding(padding).padding(horizontal = WaTheme.spacing.screenGutter), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
            item { WaSearchField(words, "اسم القارئ", { words = it }) }
            when {
                list == null && waiting -> item { WaHint("جارٍ التحميل…") }
                list == null -> item { WaTextAction("تعذّر التحميل، حاول مرة أخرى", { tries++ }) }
                else -> items(list.orEmpty().filter { words.isBlank() || words.trim() in it.name }, key = { it.id }) { r ->
                    WaRows { WaRadioRow(r.name, r.id == mine?.id, about = r.aboutAr) { voice.choose(r); onBack() } }
                }
            }
        }
    }
}

/** «احفظ السورة»: only on a touch, after its size was shown, and deleted in one touch. */
@Composable
private fun SaveCard(voice: QuranVoice, reciter: Reciter, surah: Int, name: String, ayat: Int) {
    val scope = rememberCoroutineScope()
    var changed by remember { mutableIntStateOf(0) }
    val saved = remember(reciter, surah, changed) { voice.store.isSaved(reciter, surah) }
    val size by produceState<Long?>(null, reciter, surah) { value = voice.store.sizeOf(reciter, surah, ayat) }
    var part by remember(reciter, surah) { mutableStateOf<Float?>(null) }
    var failed by remember(reciter, surah) { mutableStateOf(false) }
    WaCard(Modifier.testTag("save_surah"), label = "السماع من غير إنترنت") {
        when {
            part != null -> {
                WaHint("جارٍ حفظ سورة $name… ابقَ في هذه الصفحة حتى تكتمل.", Modifier.padding(top = 6.dp))
                WaProgressLine(part ?: 0f, Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            saved -> {
                WaHint("سورة $name محفوظة على الهاتف بهذا الصوت.", Modifier.padding(top = 6.dp))
                WaTextAction("احذفها", { scope.launch { voice.store.remove(reciter.id, surah); changed++ } })
            }
            else -> {
                WaHint(if (failed) "تعذّر الحفظ، حاول مرة أخرى." else "الصوت يأتي من الإنترنت مباشرة. يمكنك حفظ سورة $name على الهاتف.", Modifier.padding(top = 6.dp))
                WaTextAction(size?.let { "احفظ السورة (حوالي ${megabytes(it)})" } ?: "احفظ السورة (حجمها غير معروف الآن)", {
                    failed = false
                    part = 0f
                    scope.launch {
                        val done = voice.store.save(reciter, surah, ayat) { part = it }
                        part = null
                        failed = !done
                        changed++
                    }
                }, enabled = size != null)
            }
        }
    }
}

@Composable
private fun PickDialog(title: String, names: List<String>, chosen: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(names.size) { i -> WaRadioRow(names[i], i == chosen) { onPick(i); onDismiss() } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

@Composable
private fun RangeDialog(from: Int, to: Int, count: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    var a by remember { mutableIntStateOf(from) }
    var z by remember { mutableIntStateOf(to) }
    LaunchedEffect(a) { if (z < a) z = a }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text("من آية إلى آية", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stepper("من الآية", a, 1..count) { a = it }
                Stepper("إلى الآية", z, a..count) { z = it }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(a, z); onDismiss() }) { Text("تم") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        TextButton(onClick = { onChange((value - 10).coerceAtLeast(range.first)) }) { Text("−١٠") }
        TextButton(onClick = { onChange((value - 1).coerceAtLeast(range.first)) }) { Text("−١") }
        Text(n(value), style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.accent)
        TextButton(onClick = { onChange((value + 1).coerceAtMost(range.last)) }) { Text("+١") }
        TextButton(onClick = { onChange((value + 10).coerceAtMost(range.last)) }) { Text("+١٠") }
    }
}
