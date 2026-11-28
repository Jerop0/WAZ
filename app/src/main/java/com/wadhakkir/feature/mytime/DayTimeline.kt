package com.wadhakkir.feature.mytime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.tasks.domain.TaskOccurrence
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.domain.TimelineLayout
import com.wadhakkir.feature.tasks.ui.timeRangeAr
import kotlinx.coroutines.delay
import java.time.LocalTime

private fun minuteNow(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

/**
 * Vertical 24-hour timeline for one day. Hour labels sit at the start edge (right in
 * RTL). Each timed task is drawn at its real start with a height matching its duration;
 * overlapping tasks share the width in columns. Tapping an empty half-hour creates a
 * task at that time; tapping a task opens it; the circle marks it done. On today a
 * current-time line is shown and refreshed every 30 seconds.
 */
@Composable
fun DayTimeline(
    agenda: List<TaskOccurrence>,
    isToday: Boolean,
    use24h: Boolean,
    onCreateAt: (startMinute: Int) -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggle: (TaskOccurrence) -> Unit,
    modifier: Modifier = Modifier,
    viewportHeight: Dp = 520.dp,
    hourHeight: Dp = 64.dp,
) {
    val blocks = remember(agenda) { TimelineLayout.layout(agenda) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val nowMinute by produceState(initialValue = minuteNow()) {
        while (true) { delay(30_000); value = minuteNow() }
    }
    val labelWidth = 60.dp

    // Open near "now" for today, otherwise near the first task (or 07:00).
    LaunchedEffect(isToday, blocks.firstOrNull()?.occurrence?.task?.id) {
        val target = (if (isToday) nowMinute - 60 else (blocks.minOfOrNull { it.startMinute } ?: 7 * 60) - 30).coerceAtLeast(0)
        scroll.scrollTo(with(density) { (hourHeight * (target / 60f)).roundToPx() })
    }

    Box(
        modifier.fillMaxWidth().height(viewportHeight)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .border(BorderStroke(1.dp, WaTheme.colors.border), MaterialTheme.shapes.large),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().verticalScroll(scroll)) {
            val areaWidth = maxWidth - labelWidth
            Box(Modifier.fillMaxWidth().height(hourHeight * 24)) {
                // Hours: label, hairline, and two tappable half-hour slots each.
                for (h in 0 until 24) {
                    val top = hourHeight * h
                    Text(
                        TaskSchedule.formatTime(h * 60, use24h),
                        style = MaterialTheme.typography.labelSmall,
                        color = WaTheme.colors.textSecondary,
                        modifier = Modifier.offset(y = top).width(labelWidth).padding(horizontal = 6.dp),
                        maxLines = 1,
                    )
                    Box(Modifier.offset(x = labelWidth, y = top).width(areaWidth).height(1.dp).background(WaTheme.colors.border))
                    for (half in 0..1) {
                        val start = h * 60 + half * 30
                        Box(
                            Modifier.offset(x = labelWidth, y = top + hourHeight / 2 * half)
                                .width(areaWidth).height(hourHeight / 2)
                                .semantics { contentDescription = "إضافة نشاط عند ${TaskSchedule.formatTime(start, use24h)}" }
                                .clickable { onCreateAt(start) },
                        )
                    }
                }

                // Tasks at their real times.
                blocks.forEach { b ->
                    val occ = b.occurrence
                    val top = hourHeight * (b.startMinute / 60f)
                    val height = maxOf(hourHeight * ((b.endMinute - b.startMinute) / 60f), 30.dp)
                    val colWidth = areaWidth / b.columnCount
                    Row(
                        Modifier.offset(x = labelWidth + colWidth * b.column, y = top)
                            .width(colWidth).height(height).padding(2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (occ.done) WaTheme.colors.surfaceSecondary else MaterialTheme.colorScheme.primaryContainer)
                            .border(BorderStroke(1.dp, if (occ.done) WaTheme.colors.border else MaterialTheme.colorScheme.primary), RoundedCornerShape(10.dp))
                            .clickable { onOpenTask(occ.task.id) }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                occ.task.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (occ.done) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                                maxLines = if (height >= 56.dp) 2 else 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (height >= 44.dp) {
                                Text(
                                    if (b.hasEnd) timeRangeAr(occ.task, use24h) else "${timeRangeAr(occ.task, use24h)} · بلا وقت نهاية",
                                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, maxLines = 1,
                                )
                            }
                        }
                        if (height >= 40.dp) {
                            Box(Modifier.size(28.dp).clip(CircleShape).clickable { onToggle(occ) }, contentAlignment = Alignment.Center) {
                                Icon(
                                    if (occ.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = if (occ.done) "تم — اضغط لإعادة الفتح" else "اضغط عند الإنجاز",
                                    tint = if (occ.done) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Current time on today.
                if (isToday) {
                    val y = hourHeight * (nowMinute / 60f)
                    Box(Modifier.offset(x = labelWidth - 5.dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(WaTheme.colors.error))
                    Box(Modifier.offset(x = labelWidth, y = y - 1.dp).width(areaWidth).height(2.dp).background(WaTheme.colors.error))
                }
            }
        }
    }
}
