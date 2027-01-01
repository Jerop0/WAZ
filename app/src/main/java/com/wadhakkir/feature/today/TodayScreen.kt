@file:OptIn(ExperimentalLayoutApi::class)

package com.wadhakkir.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import com.wadhakkir.feature.today.domain.NextTime
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.designsystem.theme.ChipShape
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.component.WaTopLine
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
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
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.share.ui.SmallAction
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.domain.DayPath
import com.wadhakkir.feature.today.domain.WirdPart

/** Where the first page leads. */
data class TodayActions(
    val onSettings: () -> Unit = {},
    val onCalendar: () -> Unit = {},
    val onPrayer: () -> Unit = {},
    /** Where a hint about the phone leads when the phone has no page of its own for it. */
    val onAlerts: () -> Unit = {},
    val onProvision: () -> Unit = {},
    val onRamadan: () -> Unit = {},
    val onWidgets: () -> Unit = {},
    /** «لا أريد»: the offer does not come again. */
    val onNoWidgets: () -> Unit = {},
    val onIntention: (Long) -> Unit = {},
    val onWird: (WirdPart) -> Unit = {},
    /** The target of the Quran, and what was read today. */
    val onQuranPlan: () -> Unit = {},
    val onAyah: (surah: Int, ayah: Int) -> Unit = { _, _ -> },
    val onHadith: (Long) -> Unit = {},
    val onDismissHint: () -> Unit = {},
    val onSaveAyah: () -> Unit = {},
    val onSaveHadith: () -> Unit = {},
)

@Composable
fun TodayScreen(viewModel: TodayViewModel, fastingViewModel: FastingCardViewModel, actions: TodayActions, onOpenFasting: () -> Unit, showHijri: Boolean, countdown: String?, offersWidgets: () -> Boolean = { false }) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fasting by fastingViewModel.card.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var access by remember { mutableStateOf(SetupStatusReader.read(context, emptyList())) }
    var offer by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        access = SetupStatusReader.read(context, emptyList())
        offer = offersWidgets()
        onPauseOrDispose { }
    }
    TodayContent(state, actions.copy(onDismissHint = viewModel::dismissReliabilityHint, onSaveAyah = viewModel::saveAyah, onSaveHadith = viewModel::saveHadith), showHijri = showHijri, countdown = countdown, access = access, top = { com.wadhakkir.update.AppUpdates.Card() }, widgets = { if (offer && state.locationConfigured) WidgetOffer(actions.onWidgets) { actions.onNoWidgets(); offer = false } }) {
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

/** «اليوم»: the next prayer, «زادي اليوم», the days to Ramadan, the wird, the intention, the fasting of the day, the ayah and the hadith of the day, a card for each. */
@Composable
fun TodayContent(
    state: TodayState,
    actions: TodayActions = TodayActions(),
    modifier: Modifier = Modifier,
    showHijri: Boolean = true,
    countdown: String? = null,
    access: SetupStatus? = null,
    /** A short card above everything, such as a new version of the app. */
    top: @Composable () -> Unit = {},
    /** The offer to put a widget on the phone's screen. */
    widgets: @Composable () -> Unit = {},
    fasting: @Composable () -> Unit = {},
) {
    if (state.loading) {
        WaLoading(modifier.fillMaxSize())
        return
    }
    Column(modifier.fillMaxSize()) {
        WaTopLine("اليوم", onBack = null) {
            Text(
                if (showHijri) state.hijriShortAr else state.dateAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                modifier = Modifier.clickable(onClickLabel = "التقويم الهجري", role = Role.Button, onClick = actions.onCalendar).padding(horizontal = 4.dp, vertical = 12.dp).testTag("today_date"),
            )
            WaTopAction(WaIcons.Gear, "الإعدادات", Modifier.testTag("open_settings"), onClick = actions.onSettings)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("today_list").padding(horizontal = WaTheme.spacing.screenGutter).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            top()
            NextPrayer(state, actions)
            AccessHint(state, access, actions)
            Provision(state, actions)
            countdown?.let { DoorCard(WaIcons.Moon, it, null, "today_ramadan", actions.onRamadan) }
            widgets()
            WirdCard(state, actions)
            state.intention?.let { Intention(it, actions) }
            fasting()
            state.ayah?.let { AyahOfTheDay(it, state.ayahSaved, actions) }
            state.hadith?.let { HadithOfTheDay(it, state.hadithSaved, actions) }
            if (showHijri) WaHint(state.dateAr, Modifier.fillMaxWidth().padding(top = 4.dp).testTag("today_line"))
        }
    }
}

@Composable
private fun NextPrayer(state: TodayState, actions: TodayActions) {
    val next = state.next
    if (!state.locationConfigured || next == null) {
        WaCard(Modifier.testTag("today_prayer")) {
            Text(
                if (state.locationConfigured) "لم تُحسب مواقيت اليوم بعد." else "أين تصلي؟",
                style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() },
            )
            Text("حدّد مدينتك مرة واحدة، فتُحسب المواقيت تلقائيًا كل يوم.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            WaPrimaryButton("حدّد مدينتك", onClick = actions.onPrayer, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).testTag("choose_city"))
        }
        return
    }
    WaCard(Modifier.clip(CardShape).clickable(onClickLabel = "المواقيت", onClick = actions.onPrayer).testTag("today_prayer")) {
        Text(next.headAr, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textSecondary)
        // Side by side; with a very large text the time goes under the name.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(next.nameAr, style = MaterialTheme.typography.displayMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() }.testTag("today_next"))
            Text(TaskSchedule.formatClock(next.minuteOfDay, state.use24h), style = MaterialTheme.typography.displayMedium, color = WaTheme.colors.textPrimary)
        }
        Text(
            "باقٍ " + DurationWords.of(next.minutesLeft), style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.onAccent,
            modifier = Modifier.padding(top = 6.dp).clip(ChipShape).background(WaTheme.colors.accent).padding(horizontal = 14.dp, vertical = 5.dp).testTag("today_left"),
        )
        LineOfTheDay(state, next)
        if (next.isSunrise) {
            HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 10.dp), color = WaTheme.colors.border)
            Text(
                "الصلاة القادمة: ${next.prayer.prayer.labelAr}، ${TaskSchedule.formatClock(next.prayer.minuteOfDay, state.use24h)}",
                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.testTag("today_next_prayer"),
            )
        }
    }
}

/** The five prayers and sunrise from right to left. The sun stands on the next of them, on a soft ground. */
@Composable
private fun LineOfTheDay(state: TodayState, next: NextTime) {
    val all = state.times.keys.sorted()
    val at = all.indexOf(next.time)
    val words = DayPath.words(state.times, next)
    val line = WaTheme.colors.border
    val passed = WaTheme.colors.accent
    val empty = WaTheme.colors.textSecondary
    val inside = WaTheme.colors.card
    val sun = WaTheme.colors.sun
    // Six names beside each other have no room to double in size; the next one above them does.
    LimitedTextSize(1.15f) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).semantics { contentDescription = words }) {
            all.forEachIndexed { i, time ->
                val isNext = i == at
                Column(
                    Modifier.weight(1f).clip(ChipShape).then(if (isNext) Modifier.background(WaTheme.colors.soft) else Modifier).padding(vertical = 6.dp)
                        .semantics(mergeDescendants = true) { selected = isNext }.testTag("today_${time.name}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                        val y = size.height / 2
                        val stroke = 2.dp.toPx()
                        // The day runs from right to left whatever the direction of the drawing.
                        if (i > 0) drawLine(if (i <= at) passed else line, Offset(size.width, y), center, stroke)
                        if (i < all.lastIndex) drawLine(if (i < at) passed else line, center, Offset(0f, y), stroke)
                        when {
                            isNext -> { drawCircle(sun, 10.dp.toPx(), center); drawCircle(inside, 4.5.dp.toPx(), center) }
                            i < at -> drawCircle(passed, 5.dp.toPx(), center)
                            else -> { drawCircle(inside, 5.5.dp.toPx(), center); drawCircle(empty, 5.dp.toPx(), center, style = Stroke(1.6.dp.toPx())) }
                        }
                    }
                    Text(time.labelAr, style = MaterialTheme.typography.labelSmall, color = if (isNext) WaTheme.colors.accent else WaTheme.colors.textPrimary, maxLines = 1, softWrap = false)
                    Text(
                        state.times[time]?.let { TaskSchedule.formatClock(it, state.use24h) }.orEmpty(), maxLines = 1, softWrap = false,
                        style = MaterialTheme.typography.labelSmall, color = if (isNext) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetOffer(onOpen: () -> Unit, onNo: () -> Unit) = WaCard(Modifier.testTag("widget_offer"), padding = CardPaddingWithActions) {
    Text("الصلاة القادمة وكم بقي عليها، على شاشة هاتفك دائمًا.", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        WaTextAction("أضفها", onOpen)
        WaTextAction("لا أريد", onNo)
    }
}

/** «زادي اليوم»: the user's own marks. */
@Composable
private fun Provision(state: TodayState, actions: TodayActions) = DoorCard(
    WaIcons.Plant, "زادي اليوم", "صلاتك وأذكارك ووردك" + if (state.marked > 0) " · " + WaDates.progress(state.marked, state.markable) else "", "today_provision", actions.onProvision,
)

/** A card that opens a page: a mark, a name and one line. */
@Composable
private fun DoorCard(icon: ImageVector, title: String, about: String?, tag: String, onClick: () -> Unit) {
    WaCard(Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onClick).testTag(tag)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(48.dp).clip(ChipShape).background(WaTheme.colors.soft), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                if (about != null) Text(about, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            }
            Icon(WaIcons.Forward, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(22.dp))
        }
    }
}

/** Only while the phone holds the alerts back, and only one thing at a time. */
@Composable
private fun AccessHint(state: TodayState, access: SetupStatus?, actions: TodayActions) {
    if (access == null || !state.locationConfigured) return
    val context = LocalContext.current
    val text = when {
        !access.notificationsAllowed -> "الإشعارات غير مسموحة، فلن يصلك تذكير الصلاة."
        !access.exactAlarmAllowed && !state.reliabilityHintDismissed -> "ليصلك التنبيه في دقيقته، اسمح بالمنبّهات الدقيقة."
        else -> return
    }
    WaCard(Modifier.testTag("access_hint"), padding = CardPaddingWithActions) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // Straight to the page of the phone that solves it.
            WaTextAction("اضبطها", { if (!(if (access.notificationsAllowed) NotificationAccess.openExactAlarmPage(context) else NotificationAccess.openAppNotificationSettings(context))) actions.onAlerts() })
            if (access.notificationsAllowed) WaTextAction("لاحقًا", actions.onDismissHint)
        }
    }
}

/** The four parts of the day's wird, and one button for the part that fits the hour. */
@Composable
private fun WirdCard(state: TodayState, actions: TodayActions) {
    val done = state.wird.done.size
    val total = WirdPart.entries.size
    WaCard(Modifier.testTag("today_wird"), label = "ورد اليوم", aside = WaDates.progress(done, total)) {
        Row(Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i -> WaProgressLine(if (i < done) 1f else 0f, Modifier.weight(1f)) }
        }
        val part = state.wird.next
        if (part == null) {
            Text("اكتمل وردك اليوم.", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            return@WaCard
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).then(if (part == WirdPart.QURAN) Modifier.clickable(onClickLabel = "سجّل ما قرأت", onClick = actions.onQuranPlan) else Modifier)) {
                Text(state.wirdTitle, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                if (state.wirdDetail.isNotEmpty()) Text(state.wirdDetail, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            WaPrimaryButton(if (state.wirdStarted) "أكمل" else "اقرأ", onClick = { actions.onWird(part) }, modifier = Modifier.testTag("read_wird"))
        }
    }
}

@Composable
private fun Intention(prompt: IntentionPrompt, actions: TodayActions) {
    val open = prompt.itemId
    WaCard(
        Modifier.clip(CardShape).then(if (open == null) Modifier else Modifier.clickable(onClickLabel = "قراءة المنشور") { actions.onIntention(open) }).testTag("today_intention"),
        label = "نيتك اليوم",
    ) {
        Text(prompt.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
        WaHint("تذكير تحريري، ليس قرآنًا ولا حديثًا.", Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun AyahOfTheDay(ayah: DayAyah, saved: Boolean, actions: TodayActions) {
    val open = { actions.onAyah(ayah.place.surahNumber, ayah.place.ayahStart) }
    WaCard(Modifier.testTag("today_ayah"), label = "آية اليوم", padding = CardPaddingWithActions) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) { ayah.parts.forEach { (number, text) -> WaAyah(text, number) } }
        Text("سورة " + ayah.place.referenceAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        CopyShareRow("آية اليوم", saved = saved, onSave = actions.onSaveAyah, first = { SmallAction(WaIcons.Quran, "المصحف", "اقرأ في السياق", "open_ayah", open) }) { ShareText.ayah(ayah) }
    }
}

@Composable
private fun HadithOfTheDay(hadith: HadithEntity, saved: Boolean, actions: TodayActions) {
    val open = { actions.onHadith(hadith.id) }
    WaCard(Modifier.testTag("today_hadith"), label = "حديث اليوم", padding = CardPaddingWithActions) {
        // The first page keeps the opening of a long narration; the whole of it is one tap away.
        WaReadingText(hadith.textAr, Modifier.clickable(onClickLabel = "فتح الحديث", onClick = open).testTag("open_hadith"), style = WaNaskhStyle, maxLines = 6)
        Text(
            listOfNotNull(hadith.narratorAr?.let { "عن $it" }, ShareText.referenceOf(hadith), HadithLibrary.gradeOf(hadith)).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp),
        )
        if (hadith.textAr.length > LONG) WaTextAction("اقرأ الحديث كاملًا", open)
        CopyShareRow("حديث اليوم", saved = saved, onSave = actions.onSaveHadith) { ShareText.hadith(hadith) }
    }
}

/** Letters with their vowel marks; about six lines. */
private const val LONG = 280
