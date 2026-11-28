package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.purpose.domain.GoalNode

/**
 * One goal in a list or tree. Completion toggle (48dp touch target), text, level,
 * honest progress for goals with steps, target date, and a "needs a next step" hint.
 * Indentation uses start padding, so it mirrors correctly in RTL.
 */
@Composable
fun GoalRow(
    node: GoalNode,
    onOpen: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier,
    indentLevel: Int = 0,
    expanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    nowMs: Long = System.currentTimeMillis(),
) {
    val g = node.goal
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = (indentLevel * 20).dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleComplete) {
            if (g.isCompleted) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = "تم الإنجاز — اضغط لإعادة الفتح", tint = WaTheme.colors.accent)
            } else {
                Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = "اضغط عند الإنجاز", tint = WaTheme.colors.textSecondary)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                g.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (g.isCompleted) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LevelBadge(g.level)
                PriorityMark(g.priority)
                g.targetDateMs?.let {
                    Text(WaDates.relativeDayLabel(it, nowMs), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                }
                if (node.children.isNotEmpty()) {
                    Text(
                        "أُنجز ${WaDates.formatNumber(node.progress.done.toLong())} من ${WaDates.formatNumber(node.progress.total.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WaTheme.colors.textSecondary,
                    )
                }
            }
            if (node.needsNextStep) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = WaTheme.colors.warning, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("يحتاج خطوة تالية", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.warning)
                }
            }
        }
        if (onToggleExpand != null && node.children.isNotEmpty()) {
            IconButton(onClick = onToggleExpand) {
                Icon(
                    if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = if (expanded) "إخفاء الخطوات" else "عرض الخطوات",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Reusable purpose picker. Shows the hierarchy (indented, with level badges) and returns
 * the chosen goal's stable id — or null for "no parent" when [allowNone]. Callers pass
 * the candidates already filtered (e.g. valid parents only). Any feature that links to
 * a purpose (activities, focus sessions, alarms, reminders) uses this same picker.
 */
@Composable
fun PurposePickerDialog(
    title: String,
    candidates: List<GoalNode>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
    allowNone: Boolean = true,
    noneLabel: String = "بدون — هدف رئيسي",
    emptyText: String = "لا توجد أهداف مناسبة بعد.",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (allowNone) {
                    item(key = "none") {
                        PickerRow(text = noneLabel, depth = 0, selected = selectedId == null, onClick = { onPick(null) })
                        HorizontalDivider(color = WaTheme.colors.border)
                    }
                }
                if (candidates.isEmpty()) {
                    item(key = "empty") {
                        Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(8.dp))
                    }
                }
                items(candidates, key = { it.goal.id }) { n ->
                    PickerRow(
                        text = n.goal.text,
                        depth = n.depth,
                        selected = n.goal.id == selectedId,
                        badge = { LevelBadge(n.goal.level) },
                        onClick = { onPick(n.goal.id) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun PickerRow(
    text: String,
    depth: Int,
    selected: Boolean,
    onClick: () -> Unit,
    badge: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = (depth * 16).dp + 4.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Outlined.CheckCircle, contentDescription = "محدد", tint = WaTheme.colors.accent)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        badge()
    }
}
