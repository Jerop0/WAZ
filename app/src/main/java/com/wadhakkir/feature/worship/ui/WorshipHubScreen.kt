package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTile
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.theme.ChipShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hadith.data.HadithSeeder
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.worship.data.WorshipCatalog

data class WorshipActions(
    val onPrayer: () -> Unit = {},
    val onAdhkar: () -> Unit = {},
    val onOwnAdhkar: () -> Unit = {},
    val onHadith: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onCalendar: () -> Unit = {},
    val onProvision: () -> Unit = {},
    val onGroup: (Int) -> Unit = {},
    /** The page that the card «الآن» names. */
    val onNow: (String) -> Unit = {},
    val onSettings: () -> Unit = {},
)

private class Door(val title: String, val icon: ImageVector, val line: String?, val tag: String, val onOpen: () -> Unit)

@Composable
fun WorshipHubScreen(viewModel: WorshipViewModel, actions: WorshipActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WorshipHubContent(state, actions, viewModel::mark)
}

/**
 * «عبادتي»: every act of worship once, and only here. First what fits this hour, then the five prayers of today, then a card for each
 * page with one line that lives, and the library under them. The Quran has its own tab.
 */
@Composable
fun WorshipHubContent(state: WorshipState, actions: WorshipActions = WorshipActions(), onMark: (PrayerName, Boolean) -> Unit = { _, _ -> }) {
    val hadiths by WorshipCatalog.state.collectAsStateWithLifecycle()
    WaScreen(
        title = "عبادتي",
        actions = { WaTopAction(WaIcons.Gear, "الإعدادات", Modifier.testTag("open_settings"), onClick = actions.onSettings) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).testTag("worship").padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            state.now?.let { Now(it, actions.onNow) }
            if (state.marks.isNotEmpty()) PrayersOfToday(state.marks, onMark)
            val count = HadithLibrary.visible(emptyList(), hadiths?.hadith).size.takeIf { it > 0 } ?: HadithSeeder.COUNT
            Doors(
                listOf(
                    Door("الصلاة", WaIcons.Mosque, state.prayerAr, "door_prayer", actions.onPrayer),
                    Door("الأذكار", WaIcons.Beads, state.adhkarAr, "door_adhkar", actions.onAdhkar),
                    Door("أذكاري الخاصة", WaIcons.Heart, state.ownAdhkarAr, "door_own_adhkar", actions.onOwnAdhkar),
                    Door("الأحاديث", WaIcons.Hadith, "${WaDates.formatNumber(count.toLong())} حديثًا، والبحث", "door_hadith", actions.onHadith),
                    Door("الصيام", WaIcons.Moon, state.fastingAr, "door_fasting", actions.onFasting),
                    Door("التقويم الهجري", WaIcons.Star, state.hijriAr, "door_calendar", actions.onCalendar),
                    Door("زادي اليوم", WaIcons.Plant, state.provisionAr, "door_provision", actions.onProvision),
                ),
            )
            SectionHeader("مكتبة العبادة", Modifier.padding(top = 4.dp))
            WorshipLibrarySection(onOpenGroup = actions.onGroup)
        }
    }
}

@Composable
private fun Now(now: NowCard, onOpen: (String) -> Unit) = WaCard(Modifier.testTag("worship_now"), label = "الآن", aside = now.aboutAr) {
    Text(now.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
    WaPrimaryButton(now.buttonAr, { onOpen(now.route) }, Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(top = 10.dp).testTag("worship_now_open"))
}

/** The same marks as in «زادي اليوم» and on the widget. A touch marks a prayer whose time has come, and another takes the mark back. */
@Composable
private fun PrayersOfToday(marks: List<PrayerMark>, onMark: (PrayerName, Boolean) -> Unit) =
    WaCard(Modifier.testTag("worship_marks"), label = "صلوات اليوم", aside = WaDates.progress(marks.count { it.done }, marks.size)) {
        // Five names beside each other have no room to double in size.
        LimitedTextSize(1.2f) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { marks.forEach { Mark(it, Modifier.weight(1f)) { on -> onMark(it.prayer, on) } } }
        }
    }

@Composable
private fun Mark(m: PrayerMark, modifier: Modifier, onMark: (Boolean) -> Unit) {
    val accent = WaTheme.colors.accent
    val words = if (m.done) "صلّيتها" else if (m.canMark) "لم تُعلَّم" else "لم يدخل وقتها"
    Column(
        modifier.clip(ChipShape).toggleable(value = m.done, enabled = m.canMark || m.done, role = Role.Checkbox, onValueChange = onMark).padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) { stateDescription = words }.testTag("mark_${m.prayer.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(42.dp).background(if (m.done) accent else Color.Transparent, CircleShape)
                .border(if (m.canMark) 2.dp else 1.dp, if (m.done) accent else if (m.canMark) WaTheme.colors.strong else WaTheme.colors.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (m.done) Icon(WaIcons.CheckBold, contentDescription = null, tint = WaTheme.colors.onAccent, modifier = Modifier.size(22.dp)) }
        val color = if (m.canMark) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary
        Text(m.prayer.labelAr, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
        if (m.timeAr.isNotEmpty()) Text(m.timeAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, maxLines = 1, softWrap = false)
    }
}

/** Two cards in a row, or one under the other with very large letters. The last one alone has the whole row. */
@Composable
private fun Doors(doors: List<Door>) {
    val perRow = if (LocalDensity.current.fontScale > 1.5f) 1 else 2
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
        doors.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                row.forEach { d -> WaTile(d.title, d.line.orEmpty(), d.icon, Modifier.weight(1f).fillMaxHeight().heightIn(min = 116.dp).testTag(d.tag), d.onOpen) }
            }
        }
    }
}
