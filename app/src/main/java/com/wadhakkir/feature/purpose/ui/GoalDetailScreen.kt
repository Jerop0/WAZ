package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChoice
import com.wadhakkir.core.designsystem.component.WaChoiceDialog
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.tasks.ui.TaskRow

@Composable
fun GoalDetailScreen(
    viewModel: GoalDetailViewModel,
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onAddStep: (parentId: Long, level: PurposeLevel?) -> Unit,
    onNewTask: (purposeId: Long) -> Unit,
    onOpenTask: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val closed by viewModel.closed.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showArchive by remember { mutableStateOf(false) }
    var showMove by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }
    LaunchedEffect(closed) { if (closed) onBack() }

    val node = state.node
    WaScreen(
        title = node?.goal?.level?.labelAr() ?: "الهدف",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            if (node != null) {
                IconButton(onClick = { onEdit(node.goal.id) }) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل") }
            }
        },
    ) { padding ->
        when {
            state.loading -> WaLoading(Modifier.fillMaxSize().padding(padding))
            state.notFound -> WaEmptyState(
                title = "الهدف غير موجود",
                body = "ربما نُقل أو لم يعد متاحًا.",
                actionLabel = "رجوع",
                onAction = onBack,
                modifier = Modifier.padding(padding),
            )
            state.archivedGoal != null -> WaEmptyState(
                icon = Icons.Outlined.Archive,
                title = "هذا الهدف مؤرشف",
                body = state.archivedGoal!!.text,
                actionLabel = "استعادة الهدف",
                onAction = viewModel::restore,
                modifier = Modifier.padding(padding),
            )
            node != null -> {
                val g = node.goal
                val childLevels = PurposeTree.allowedChildLevels(g.level)
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
                ) {
                    // Main card
                    WaCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LevelBadge(g.level)
                            PriorityMark(g.priority)
                            if (g.isPrimaryDaily) {
                                Icon(Icons.Outlined.Star, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(16.dp))
                                Text("هدف اليوم", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent)
                            }
                        }
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        Text(g.text, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary)
                        g.targetDateMs?.let {
                            Spacer(Modifier.height(WaTheme.spacing.xs))
                            Text(
                                "الموعد المستهدف: ${WaDates.formatShortDate(it)} (${WaDates.relativeDayLabel(it, System.currentTimeMillis())})",
                                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                            )
                        }
                        if (g.isCompleted) {
                            Spacer(Modifier.height(WaTheme.spacing.xs))
                            Text(
                                "تم الإنجاز" + (g.completedAtMs?.let { " — ${WaDates.formatShortDate(it)}" } ?: ""),
                                style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent,
                            )
                        }
                        if (node.isMeasured) {
                            Spacer(Modifier.height(WaTheme.spacing.sm))
                            WaStepsProgress(node.progress.done, node.progress.total, Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(WaTheme.spacing.md))
                        if (g.isCompleted) {
                            WaSecondaryButton(text = "إعادة فتح الهدف", onClick = viewModel::toggleComplete, modifier = Modifier.fillMaxWidth())
                        } else {
                            WaPrimaryButton(text = "تم الإنجاز", onClick = viewModel::toggleComplete, modifier = Modifier.fillMaxWidth())
                        }
                        if (g.level == PurposeLevel.DAILY && !g.isPrimaryDaily && !g.isCompleted) {
                            TextButton(onClick = viewModel::makeTodaysGoal, modifier = Modifier.fillMaxWidth()) {
                                Text("اجعله هدف اليوم الرئيسي")
                            }
                        }
                    }

                    // Why this matters: the chain up to the life purpose
                    if (state.whyChain.isNotEmpty()) {
                        WaCard {
                            Text("لماذا هذا الهدف؟", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("يخدم هذه الأهداف الأكبر:", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            Spacer(Modifier.height(WaTheme.spacing.xs))
                            state.whyChain.forEach { a ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { onOpenGoal(a.id) }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.KeyboardArrowUp, contentDescription = null,
                                        tint = WaTheme.colors.accent, modifier = Modifier.size(16.dp),
                                    )
                                    LevelBadge(a.level)
                                    Text(a.text, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Steps
                    if (childLevels.isNotEmpty()) {
                        WaCard {
                            SectionHeader("الخطوات")
                            if (node.children.isEmpty()) {
                                Text(
                                    if (node.needsNextStep) "هذا الهدف بلا خطوة قابلة للتنفيذ بعد. قسّمه إلى خطوة أصغر."
                                    else "لا توجد خطوات بعد.",
                                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                                )
                            }
                            node.children.forEachIndexed { i, child ->
                                if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                                GoalRow(
                                    node = child,
                                    onOpen = { onOpenGoal(child.goal.id) },
                                    onToggleComplete = { viewModel.setGoalCompleted(child.goal.id, !child.goal.isCompleted) },
                                )
                            }
                            TextButton(onClick = { onAddStep(g.id, PurposeTree.defaultChildLevel(g.level)) }) {
                                Icon(Icons.Outlined.Add, contentDescription = null)
                                Text(" إضافة خطوة")
                            }
                        }
                    }

                    // Linked tasks (scheduled work that serves this goal)
                    WaCard {
                        SectionHeader("المهام المرتبطة")
                        if (state.linkedTasks.isEmpty()) {
                            Text(
                                "لا توجد مهام مرتبطة بعد. أضف مهمة بموعد ووقت تخدم هذا الهدف.",
                                style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                            )
                        }
                        state.linkedTasks.forEachIndexed { i, (task, done) ->
                            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                            TaskRow(
                                task = task, done = done, use24h = state.use24h,
                                onToggle = { viewModel.toggleTask(task, done) },
                                onOpen = { onOpenTask(task.id) },
                                extraMeta = task.dateEpochDay?.let { WaDates.relativeEpochDayLabel(it, state.today) } ?: "غير مجدولة",
                            )
                        }
                        TextButton(onClick = { onNewTask(g.id) }) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Text(" مهمة مرتبطة جديدة")
                        }
                    }

                    // Organize
                    WaCard {
                        SectionHeader("تنظيم")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("الترتيب بين الأهداف المجاورة", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.move(-1) }, enabled = state.canMoveUp) {
                                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "تقديم")
                            }
                            IconButton(onClick = { viewModel.move(1) }, enabled = state.canMoveDown) {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "تأخير")
                            }
                        }
                        TextButton(onClick = { showMove = true }) {
                            Icon(Icons.Outlined.AccountTree, contentDescription = null)
                            Text(" نقل تحت هدف آخر")
                        }
                        TextButton(onClick = { showArchive = true }) {
                            Icon(Icons.Outlined.Archive, contentDescription = null, tint = WaTheme.colors.error)
                            Text(" أرشفة", color = WaTheme.colors.error)
                        }
                    }
                }

                if (showMove) {
                    PurposePickerDialog(
                        title = "انقل «${g.text.take(40)}» تحت…",
                        candidates = state.parentCandidates,
                        selectedId = g.parentId,
                        onPick = { showMove = false; viewModel.reparent(it) },
                        onDismiss = { showMove = false },
                        emptyText = "لا يوجد هدف بمستوى أعلى يمكن النقل تحته.",
                    )
                }
                if (showArchive) {
                    if (node.children.isEmpty()) {
                        WaConfirmDialog(
                            title = "أرشفة الهدف؟",
                            body = "لن يُحذف. يمكنك استعادته في أي وقت من الأرشيف.",
                            confirmLabel = "أرشفة",
                            onConfirm = { showArchive = false; viewModel.archiveKeepChildren() },
                            onDismiss = { showArchive = false },
                            destructive = true,
                        )
                    } else {
                        WaChoiceDialog(
                            title = "أرشفة هدف له خطوات",
                            body = "لا يُحذف شيء؛ كل ما يُؤرشف يمكن استعادته. اختر ما يحدث للخطوات:",
                            choices = listOf(
                                WaChoice(
                                    label = "أرشفة هذا الهدف فقط",
                                    description = "تنتقل خطواته لتصبح تحت الهدف الأعلى منه.",
                                    onClick = { showArchive = false; viewModel.archiveKeepChildren() },
                                ),
                                WaChoice(
                                    label = "أرشفة الهدف مع كل خطواته",
                                    description = "يُؤرشف الفرع كاملًا.",
                                    warning = true,
                                    onClick = { showArchive = false; viewModel.archiveWithBranch() },
                                ),
                            ),
                            onDismiss = { showArchive = false },
                        )
                    }
                }
            }
        }
    }
}
