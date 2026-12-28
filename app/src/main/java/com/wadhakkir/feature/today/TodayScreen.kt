package com.wadhakkir.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaRing
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.SetupStatus
import com.wadhakkir.core.notifications.SetupStatusReader
import com.wadhakkir.core.time.DurationWords
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.fasting.ui.FastingCard
import com.wadhakkir.feature.fasting.ui.FastingCardViewModel
import com.wadhakkir.feature.fasting.ui.FastingTodayCard
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.domain.DayPath
import com.wadhakkir.feature.today.domain.Wird
import com.wadhakkir.feature.today.domain.WirdPart

/** Where the first page leads. */
data class TodayActions(
    val onMore: () -> Unit = {},
    val onCalendar: () -> Unit = {},
    val onPrayer: () -> Unit = {},
    val onAlerts: () -> Unit = {},
    val onIntention: (Long) -> Unit = {},
    val onWird: (WirdPart) -> Unit = {},
    val onAyah: (surah: Int, ayah: Int) -> Unit = { _, _ -> },
    val onHadith: (Long) -> Unit = {},
    val onDismissHint: () -> Unit = {},
)

@Composable
fun TodayScreen(viewModel: TodayViewModel, fastingViewModel: FastingCardViewModel, actions: TodayActions, onOpenFasting: () -> Unit, showHijri: Boolean, countdown: String?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fasting by fastingViewModel.card.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var access by remember { mutableStateOf(SetupStatusReader.read(context, emptyList())) }
    LifecycleResumeEffect(Unit) {
        access = SetupStatusReader.read(context, emptyList())
        onPauseOrDispose { }
    }
    TodayContent(state, actions.copy(onDismissHint = viewModel::dismissReliabilityHint), showHijri = showHijri, countdown = countdown, access = access) {
        fasting?.let { card -> FastingPart(card, fastingViewModel, onOpenFasting) }
    }
}

@Composable
private fun FastingPart(card: FastingCard, viewModel: FastingCardViewModel, onOpen: () -> Unit) {
    FastingTodayCard(
        card = card,
        onIntend = { viewModel.answer(it, true) },
        onNotNow = { card.askFor?.let { d -> viewModel.answer(d, false) } ?: viewModel.notToday() },
        onRemindMe = viewModel::remindMe,
        onOpenGuide = onOpen,
    )
}

/** «اليوم»: the next prayer, the line of the day, the intention, the wird, and one place for the ayah and the hadith of the day. */
@Composable
fun TodayContent(
    state: TodayState,
    actions: TodayActions = TodayActions(),
    modifier: Modifier = Modifier,
    showHijri: Boolean = true,
    countdown: String? = null,
    access: SetupStatus? = null,
    fasting: @Composable () -> Unit = {},
) {
    if (state.loading) {
        WaLoading(modifier.fillMaxSize())
        return
    }
    val gutter = Modifier.padding(horizontal = WaTheme.spacing.screenGutter)
    Column(modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("today_list")) {
        DateLine(state, showHijri, countdown, actions, gutter)
        NextPrayer(state, actions, gutter)
        AccessHint(state, access, actions, gutter)
        state.intention?.let { Intention(it, actions, gutter) }
        fasting()
        WirdLine(state.wird, actions, gutter)
        OfTheDay(state.ayah, state.hadith, actions, gutter)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DateLine(state: TodayState, showHijri: Boolean, countdown: String?, actions: TodayActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClickLabel = "التقويم الهجري", onClick = actions.onCalendar).padding(vertical = 8.dp)) {
            Text(
                if (showHijri) state.dateAr + " · " + state.hijriAr else state.dateAr,
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.testTag("today_date"),
            )
            if (countdown != null) Text(countdown, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
        IconButton(onClick = actions.onMore, modifier = Modifier.testTag("open_more")) { Icon(WaIcons.Menu, contentDescription = "المزيد", tint = WaTheme.colors.textSecondary) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextPrayer(state: TodayState, actions: TodayActions, modifier: Modifier) {
    val next = state.upcoming
    if (!state.locationConfigured || next == null) {
        Column(modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("today_prayer")) {
            Text(
                if (state.locationConfigured) "لم تُحسب مواقيت اليوم بعد." else "أين تصلي؟",
                style = MaterialTheme.typography.headlineLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() },
            )
            Text("حدّد مدينتك مرة واحدة، فتُحسب المواقيت تلقائيًا كل يوم.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            WaPrimaryButton("حدّد مدينتك", onClick = actions.onPrayer, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).testTag("choose_city"))
        }
        return
    }
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "المواقيت", onClick = actions.onPrayer).testTag("today_prayer")) {
        Column(modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("الصلاة القادمة", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            // Side by side; with a very large text the time goes under the name.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (next.tomorrow) "فجر الغد" else next.prayer.labelAr, style = MaterialTheme.typography.displaySmall, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                Text(TaskSchedule.formatClock(next.minuteOfDay, state.use24h), style = MaterialTheme.typography.displaySmall, color = WaTheme.colors.textPrimary)
            }
            Text(DurationWords.after(next.minutesLeft), style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.next, modifier = Modifier.testTag("today_left"))
        }
        LineOfTheDay(state, if (next.tomorrow) null else next.prayer)
    }
}

/** The five prayers from right to left, and the sun where the time stands now. */
@Composable
private fun LineOfTheDay(state: TodayState, next: PrayerName?) {
    val sun = DayPath.sun(state.times, state.nowMinute) ?: return
    val line = WaTheme.colors.border
    val passed = WaTheme.colors.accent
    val empty = WaTheme.colors.strong
    val background = MaterialTheme.colorScheme.background
    val sunColor = WaTheme.colors.sun
    val words = DayPath.words(state.times, state.nowMinute)
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(26.dp).semantics { contentDescription = words }) {
            // The day runs from right to left whatever the direction of the drawing.
            fun x(part: Float) = size.width * (1f - part)
            val y = size.height / 2
            val stroke = 2.dp.toPx()
            val edge = 0.02f
            drawLine(line, Offset(x(edge), y), Offset(x(1f - edge), y), stroke, StrokeCap.Round)
            drawLine(passed, Offset(x(edge), y), Offset(x(sun.coerceIn(edge, 1f - edge)), y), stroke, StrokeCap.Round)
            PrayerName.entries.forEachIndexed { i, _ ->
                val at = Offset(x(DayPath.node(i)), y)
                if (DayPath.node(i) <= sun) {
                    drawCircle(passed, 5.dp.toPx(), at)
                } else {
                    drawCircle(background, 6.dp.toPx(), at)
                    drawCircle(empty, 5.dp.toPx(), at, style = Stroke(stroke))
                }
            }
            drawCircle(sunColor, 10.dp.toPx(), Offset(x(sun.coerceIn(edge, 1f - edge)), y))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            PrayerName.entries.forEach { prayer ->
                val now = prayer == next
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.testTag("today_${prayer.name}"), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(prayer.labelAr, style = MaterialTheme.typography.labelMedium, color = if (now) WaTheme.colors.next else WaTheme.colors.textPrimary, maxLines = 1)
                    Text(
                        state.times[prayer]?.let { TaskSchedule.formatClock(it, state.use24h) }.orEmpty(), maxLines = 1,
                        style = MaterialTheme.typography.labelMedium, color = if (now) WaTheme.colors.next else WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Only while the phone holds the alerts back, and only one thing at a time. */
@Composable
private fun AccessHint(state: TodayState, access: SetupStatus?, actions: TodayActions, modifier: Modifier) {
    if (access == null || !state.locationConfigured) return
    val text = when {
        !access.notificationsAllowed -> "الإشعارات غير مسموحة، فلن يصلك تذكير الصلاة."
        !access.exactAlarmAllowed && !state.reliabilityHintDismissed -> "ليصلك التنبيه في دقيقته، اسمح بالمنبّهات الدقيقة."
        else -> return
    }
    Column(modifier.fillMaxWidth().padding(top = 12.dp).testTag("access_hint")) {
        HorizontalDivider(color = WaTheme.colors.border)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 10.dp))
        Row {
            TextButton(onClick = actions.onAlerts) { Text("اضبطها", style = MaterialTheme.typography.bodyMedium) }
            if (access.notificationsAllowed) TextButton(onClick = actions.onDismissHint) { Text("لاحقًا", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary) }
        }
    }
}

@Composable
private fun Intention(prompt: IntentionPrompt, actions: TodayActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 12.dp).testTag("today_intention")) {
        HorizontalDivider(color = WaTheme.colors.border)
        val open = prompt.itemId
        Column(Modifier.fillMaxWidth().then(if (open == null) Modifier else Modifier.clickable(onClickLabel = "قراءة المنشور") { actions.onIntention(open) }).padding(vertical = 10.dp)) {
            Text("نيتك اليوم", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.accent)
            Text(prompt.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        }
    }
}

@Composable
private fun WirdLine(wird: Wird, actions: TodayActions, modifier: Modifier) {
    val total = WirdPart.entries.size
    val done = wird.done.size
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = WaTheme.colors.border)
        val next = wird.next
        Row(
            Modifier.fillMaxWidth().then(if (next == null) Modifier else Modifier.clickable(role = Role.Button) { actions.onWird(next) })
                .heightIn(min = 58.dp).padding(vertical = 6.dp).testTag("today_wird"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WaRing(done.toFloat() / total, 34.dp, 3.dp)
            Text(
                "وردك اليوم: ${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(total.toLong())}",
                style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f),
            )
            Text(
                if (next == null) "اكتمل" else if (done == 0) "ابدأ" else "أكمل",
                style = MaterialTheme.typography.bodyMedium, color = if (next == null) WaTheme.colors.textSecondary else WaTheme.colors.accent,
            )
        }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** One place that changes between the ayah and the hadith of the day. */
@Composable
private fun OfTheDay(ayah: DayAyah?, hadith: HadithEntity?, actions: TodayActions, modifier: Modifier) {
    if (ayah == null && hadith == null) return
    var showHadith by rememberSaveable { mutableStateOf(false) }
    val onHadith = hadith != null && (showHadith || ayah == null)
    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (ayah != null) Choice("آية اليوم", !onHadith, "tab_ayah") { showHadith = false }
            if (hadith != null) Choice("حديث اليوم", onHadith, "tab_hadith") { showHadith = true }
        }
        if (onHadith && hadith != null) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "فتح الحديث") { actions.onHadith(hadith.id) }.testTag("today_hadith")) {
                // The first page keeps the opening of a long narration; the whole of it is one tap away.
                WaReadingText(hadith.textAr, style = WaReadingStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize), maxLines = 6)
                Text(
                    listOfNotNull(hadith.narratorAr?.let { "عن $it" }, ShareText.referenceOf(hadith)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp),
                )
            }
        } else if (ayah != null) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "اقرأها في المصحف") { actions.onAyah(ayah.place.surahNumber, ayah.place.ayahStart) }.testTag("today_ayah")) {
                ayah.parts.forEach { (number, text) -> WaAyah(text, number) }
                Text(ayah.place.referenceAr, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).widthIn(min = 48.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (selected) WaTheme.colors.accent else WaTheme.colors.textSecondary, textAlign = TextAlign.Start)
    }
}
