package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeTree

/** One visible row of the expandable goal tree. */
private data class TreeRow(val node: GoalNode, val indent: Int)

/**
 * غايتي — the MY PURPOSE hub. Life purpose, guided reflection, goals that need a next
 * step, and every goal branch as an expandable tree. All data is real and persisted.
 */
@Composable
fun PurposeHubScreen(
    viewModel: PurposeHubViewModel,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: (parentId: Long?, level: PurposeLevel?) -> Unit,
    onEditGoal: (Long) -> Unit,
    onOpenReflections: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }

    WaScreen(
        title = "غايتي",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = onOpenReflections) { Icon(Icons.Outlined.EditNote, contentDescription = "أسئلة: لماذا أنا هنا؟") }
            IconButton(onClick = onOpenArchive) { Icon(Icons.Outlined.Archive, contentDescription = "الأهداف المؤرشفة") }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("هدف جديد") },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                onClick = { onAddGoal(state.life?.goal?.id, null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }

        val rows = remember(state.branches, state.expanded) {
            val out = ArrayList<TreeRow>()
            fun addNode(n: GoalNode, indent: Int) {
                out.add(TreeRow(n, indent))
                if (n.goal.id in state.expanded) n.children.forEach { addNode(it, indent + 1) }
            }
            state.branches.forEach { addNode(it, 0) }
            out
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = WaTheme.spacing.sm, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            item(key = "life") {
                LifeCard(
                    life = state.life,
                    onWrite = { onAddGoal(null, PurposeLevel.LIFE) },
                    onEdit = { state.life?.let { onEditGoal(it.goal.id) } },
                )
            }
            item(key = "reflect") {
                WaCard {
                    Text("لماذا أنا هنا؟", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        if (state.reflectionsAnswered == 0) "أسئلة اختيارية تساعدك على وضوح الوجهة. جملة واحدة تكفي."
                        else "أجبت عن ${WaDates.formatNumber(state.reflectionsAnswered.toLong())} من ${WaDates.formatNumber(state.reflectionsTotal.toLong())} أسئلة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary,
                    )
                    TextButton(onClick = onOpenReflections) { Text(if (state.reflectionsAnswered == 0) "ابدأ التأمل" else "مراجعة إجاباتي") }
                }
            }
            if (state.needsNextStep.isNotEmpty()) {
                item(key = "needs") {
                    WaCard {
                        Text("أهداف تحتاج خطوة تالية", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                        Text(
                            "قسّم الهدف الكبير إلى خطوة صغيرة يمكنك فعلها.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WaTheme.colors.textSecondary,
                        )
                        state.needsNextStep.take(3).forEach { n ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(n.goal.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                TextButton(onClick = { onAddGoal(n.goal.id, PurposeTree.defaultChildLevel(n.goal.level)) }) { Text("أضف خطوة") }
                            }
                        }
                    }
                }
            }
            item(key = "branchesHeader") {
                SectionHeader("أهدافي", Modifier.padding(top = WaTheme.spacing.sm))
            }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        WaEmptyState(
                            icon = Icons.Outlined.Explore,
                            title = "لا توجد أهداف بعد",
                            body = "ابدأ بهدف بعيد المدى يخدم غايتك، ثم قسّمه تدريجيًا إلى أهداف أصغر وأنشطة يومية.",
                            actionLabel = "أضف أول هدف",
                            onAction = { onAddGoal(state.life?.goal?.id, PurposeLevel.LONG_TERM) },
                        )
                        TextButton(onClick = viewModel::applyLifeTemplate) {
                            Text("أو ابدأ من نموذج مجالات الحياة (٨ مجالات)")
                        }
                    }
                }
            }
            items(rows, key = { it.node.goal.id }) { row ->
                GoalRow(
                    node = row.node,
                    indentLevel = row.indent,
                    expanded = row.node.goal.id in state.expanded,
                    onToggleExpand = { viewModel.toggleExpanded(row.node.goal.id) },
                    onOpen = { onOpenGoal(row.node.goal.id) },
                    onToggleComplete = { viewModel.toggleComplete(row.node) },
                )
            }
        }
    }
}

@Composable
private fun LifeCard(life: GoalNode?, onWrite: () -> Unit, onEdit: () -> Unit) {
    WaCard {
        Text("غايتي في الحياة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        if (life == null) {
            Text("لماذا أنا هنا؟ وما الذي أريد أن أتركه خلفي؟", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(
                "اكتب غايتك بكلماتك. تبقى على جهازك فقط، ويمكنك تعديلها متى شئت.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(WaTheme.spacing.sm))
            WaPrimaryButton(text = "اكتب غايتي", onClick = onWrite)
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Text(life.goal.text, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل الغاية", tint = MaterialTheme.colorScheme.primary) }
            }
            if (life.isMeasured) {
                Spacer(Modifier.height(WaTheme.spacing.sm))
                WaStepsProgress(done = life.progress.done, total = life.progress.total, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
