@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.mytime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.tasks.ui.TaskRow

/**
 * وقتي — the weekly schedule: a week strip (previous/next week, today marked, first day
 * from settings), the selected day's agenda in time order, and unscheduled tasks.
 */
@Composable
fun MyTimeScreen(
    viewModel: MyTimeViewModel,
    onNewTask: (day: Long?) -> Unit,
    onNewTaskAt: (day: Long, startMinute: Int) -> Unit,
    onOpenTask: (taskId: Long, occurrenceDay: Long?) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditAvailability: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }
    val use24h = state.settings.use24hTime
    var timelineMode by rememberSaveable { mutableStateOf(true) }

    WaScreen(
        title = "وقتي",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = viewModel::goToToday) { Icon(Icons.Outlined.Today, contentDescription = "الذهاب إلى اليوم") }
            IconButton(onClick = onOpenArchive) { Icon(Icons.Outlined.Archive, contentDescription = "المهام المؤرشفة") }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("نشاط جديد") },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                onClick = { onNewTask(state.selectedDay) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            // Week navigation (in RTL, "previous" sits on the right, as Arabic reads).
            item(key = "weekNav") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.shiftWeek(-1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "الأسبوع السابق")
                    }
                    Text(
                        state.week.firstOrNull()?.let { "${WaDates.formatDayShort(it.epochDay)} – ${WaDates.formatDayShort(state.week.last().epochDay)}" } ?: "",
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.shiftWeek(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "الأسبوع التالي")
                    }
                }
            }
            item(key = "weekStrip") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.week.forEach { cell -> DayCellView(cell, Modifier.weight(1f)) { viewModel.selectDay(cell.epochDay) } }
                }
            }
            item(key = "dayTitle") {
                Column {
                    Text(WaDates.formatDayFull(state.selectedDay), style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Text(WaDates.relativeEpochDayLabel(state.selectedDay, state.today), style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
            }
            item(key = "availability") {
                fun fmtHour(h: Int) = if (use24h) WaDates.digits("%02d:00".format(h % 24)) else {
                    val hh = if (h % 12 == 0) 12 else h % 12; "${WaDates.formatNumber(hh.toLong())} ${if (h < 12 || h == 24) "ص" else "م"}"
                }
                WaCard(Modifier.clickable(onClick = onEditAvailability)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = WaTheme.colors.accent)
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("أوقات فراغي في هذا اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                            Text(
                                if (!state.hasDeclaredAvailabilityToday) "لم تحدّد أوقات فراغك — اضغط لتحديدها"
                                else state.availableRanges.joinToString("، ") {
                                    com.wadhakkir.feature.availability.domain.WeeklyAvailability.formatRange(it, ::fmtHour)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.hasDeclaredAvailabilityToday) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "تحديد أوقات فراغي", tint = WaTheme.colors.textSecondary)
                    }
                    if (state.outsideAvailabilityIds.isNotEmpty()) {
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(
                            "بعض الأنشطة المجدولة تقع خارج أوقات فراغك المحددة.",
                            style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.warning,
                        )
                    }
                }
            }
            item(key = "viewMode") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = timelineMode, onClick = { timelineMode = true }, label = { Text("الخط الزمني") })
                    FilterChip(selected = !timelineMode, onClick = { timelineMode = false }, label = { Text("القائمة") })
                }
            }
            item(key = "agenda") {
                val untimed = state.agenda.filter { !it.isTimed }
                if (timelineMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                        if (untimed.isNotEmpty()) {
                            WaCard {
                                Text("بدون وقت / طوال اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                                untimed.forEachIndexed { i, occ ->
                                    if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                                    TaskRow(
                                        task = occ.task, done = occ.done, use24h = use24h,
                                        onToggle = { viewModel.toggle(occ) }, onOpen = { onOpenTask(occ.task.id, occ.epochDay) },
                                        servesText = occ.task.purposeId?.let { state.goalText[it] },
                                    )
                                }
                            }
                        }
                        if (state.conflicts.isNotEmpty()) {
                            Text("بعض الأنشطة تتداخل في الوقت — تظهر متجاورة.", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.warning)
                        }
                        Text("اضغط على أي وقت فارغ لإضافة نشاط يبدأ فيه.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                        DayTimeline(
                            agenda = state.agenda,
                            isToday = state.selectedDay == state.today,
                            use24h = use24h,
                            onCreateAt = { minute -> onNewTaskAt(state.selectedDay, minute) },
                            onOpenTask = { id -> onOpenTask(id, state.selectedDay) },
                            onToggle = { viewModel.toggle(it) },
                        )
                    }
                } else if (state.agenda.isEmpty()) {
                    WaEmptyState(
                        icon = Icons.Outlined.EventAvailable,
                        title = "لا شيء مجدول في هذا اليوم",
                        body = "أضف نشاطًا بوقت محدد، أو بدون وقت ليظهر ضمن مهام اليوم.",
                        actionLabel = "أضف نشاطًا",
                        onAction = { onNewTask(state.selectedDay) },
                    )
                } else {
                    WaCard {
                        state.agenda.forEachIndexed { i, occ ->
                            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                            TaskRow(
                                task = occ.task, done = occ.done, use24h = use24h,
                                onToggle = { viewModel.toggle(occ) },
                                onOpen = { onOpenTask(occ.task.id, occ.epochDay) },
                                servesText = occ.task.purposeId?.let { state.goalText[it] },
                                conflict = occ.task.id in state.conflicts,
                            )
                        }
                    }
                }
            }
            item(key = "unscheduled") {
                Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                    SectionHeader("مهام غير مجدولة")
                    if (state.unscheduled.isEmpty()) {
                        Text("كل مهامك لها موعد. المهام بلا تاريخ تظهر هنا.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                    } else {
                        WaCard {
                            state.unscheduled.forEachIndexed { i, t ->
                                if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                                TaskRow(
                                    task = t, done = t.isCompleted, use24h = use24h, showTime = false,
                                    onToggle = { viewModel.toggleUnscheduled(t) },
                                    onOpen = { onOpenTask(t.id, null) },
                                    servesText = t.purposeId?.let { state.goalText[it] },
                                    extraMeta = "اضغط لتحديد موعد",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCellView(cell: DayCell, modifier: Modifier, onClick: () -> Unit) {
    val selected = cell.isSelected
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.primary else WaTheme.colors.surfaceSecondary)
            .then(if (cell.isToday && !selected) Modifier.border(BorderStroke(1.5.dp, WaTheme.colors.accent), MaterialTheme.shapes.medium) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val fg = if (selected) MaterialTheme.colorScheme.onPrimary else WaTheme.colors.textPrimary
        Text(WaDates.weekdayShortAr(cell.weekday), style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        Text(WaDates.dayOfMonth(cell.epochDay), style = MaterialTheme.typography.titleMedium, color = fg)
        Spacer(Modifier.height(2.dp))
        Box(Modifier.height(8.dp), contentAlignment = Alignment.Center) {
            if (cell.count > 0) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.onPrimary else if (cell.doneCount == cell.count) WaTheme.colors.accent else MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
