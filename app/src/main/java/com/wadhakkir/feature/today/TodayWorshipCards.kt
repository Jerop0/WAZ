package com.wadhakkir.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.domain.TodayWorship

/**
 * The next prayer and today's five prayers. A prayer is marked only by the user's tap; a passed time
 * changes nothing. Without a chosen city there are no times, only the way to set one.
 */
@Composable
fun PrayerTodayCard(state: TodayWorshipState, onToggle: (PrayerName) -> Unit, onOpenPrayer: () -> Unit) {
    WaCard(Modifier.testTag("today_prayer")) {
        Text("الصلاة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        val next = state.upcoming
        when {
            !state.locationConfigured -> {
                Text("حدّد مدينتك لعرض المواقيت", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                Text(
                    "اختر مدينة من القائمة، أو استخدم موقعك التقريبي مرة واحدة.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.sm))
                WaPrimaryButton("ضبط المواقيت", onClick = onOpenPrayer, modifier = Modifier.fillMaxWidth())
            }
            next != null -> {
                Text(
                    (if (next.tomorrow) "فجر الغد" else next.prayer.labelAr) + "  " + TaskSchedule.formatTime(next.minuteOfDay, state.use24h),
                    style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary,
                )
                Text(
                    TodayWorship.remainingAr(next.minutesLeft),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                )
            }
            else -> Text(
                "لم تُحسب مواقيت اليوم بعد.",
                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
            )
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            PrayerName.entries.forEach { prayer ->
                PrayerMark(
                    prayer = prayer,
                    time = state.times[prayer]?.let { TaskSchedule.formatTime(it, state.use24h) },
                    done = prayer in state.prayersDone,
                    onToggle = { onToggle(prayer) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (state.locationConfigured) {
            TextButton(onClick = onOpenPrayer) { Text("المواقيت والتنبيهات") }
        }
    }
}

@Composable
private fun PrayerMark(prayer: PrayerName, time: String?, done: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .testTag("today_${prayer.name}")
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = listOfNotNull("صلاة ${prayer.labelAr}", time).joinToString("، ") }
            .padding(vertical = WaTheme.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) WaTheme.colors.accent else WaTheme.colors.textSecondary,
            modifier = Modifier.size(28.dp),
        )
        // Spoken through the description above; hidden here so the name is not read twice.
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                prayer.labelAr, style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (time != null) {
                Text(
                    time, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    textAlign = TextAlign.Center, maxLines = 2,
                )
            }
        }
    }
}

/** One editorial intention a day, said to be editorial. A post opens in full, with its own sources. */
@Composable
fun IntentionTodayCard(prompt: IntentionPrompt, onOpenItem: (Long) -> Unit) {
    WaCard(Modifier.testTag("today_intention")) {
        Text("نية اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(prompt.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Text("تذكير تحريري، ليس قرآنًا ولا حديثًا.", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        if (prompt.itemId != null) TextButton(onClick = { onOpenItem(prompt.itemId) }) { Text("قراءة المزيد") }
    }
}

/** The user's own Wird: the Quran target and counters they set, and the adhkar that fit the hour. */
@Composable
fun WirdTodayCard(
    state: TodayWorshipState,
    onReadQuran: () -> Unit,
    onOpenQuranPlan: () -> Unit,
    onOpenAdhkar: (String) -> Unit,
    onOpenMyWird: () -> Unit,
) {
    WaCard(Modifier.testTag("today_wird")) {
        SectionHeader("وردي اليوم")
        Spacer(Modifier.height(WaTheme.spacing.sm))
        QuranPart(state.quran, onReadQuran, onOpenQuranPlan)
        state.adhkar?.let { section ->
            PartDivider()
            Text(section.titleAr, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
            WaStepsProgress(section.done, section.total, Modifier.fillMaxWidth())
            TextButton(onClick = { onOpenAdhkar(section.sectionId) }) { Text("فتح ${section.titleAr}") }
        }
        PartDivider()
        Text("أذكاري الخاصة", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
        if (state.dhikrTotal > 0) {
            WaStepsProgress(state.dhikrDone, state.dhikrTotal, Modifier.fillMaxWidth())
            TextButton(onClick = onOpenMyWird) { Text("متابعة أذكاري") }
        } else {
            Text("لم تضف أذكارًا بعد.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            TextButton(onClick = onOpenMyWird) { Text("إضافة ذكر") }
        }
    }
}

@Composable
private fun QuranPart(quran: DailyQuranEntity?, onRead: () -> Unit, onPlan: () -> Unit) {
    Text("القرآن", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
    if (quran != null && quran.hasTarget) {
        if (quran.targetPages > 0) Target("الصفحات", quran.pagesRead, quran.targetPages)
        if (quran.targetAyahs > 0) Target("الآيات", quran.ayahsRead, quran.targetAyahs)
    } else {
        Text("لم تحدّد وردًا من القرآن بعد.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
        TextButton(onClick = onRead) { Text("قراءة القرآن") }
        TextButton(onClick = onPlan) { Text(if (quran?.hasTarget == true) "تسجيل ما قرأت" else "تحديد الورد") }
    }
}

@Composable
private fun Target(label: String, done: Int, target: Int) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
    WaStepsProgress(done.coerceAtMost(target), target, Modifier.fillMaxWidth())
}

@Composable
private fun PartDivider() {
    HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))
}
