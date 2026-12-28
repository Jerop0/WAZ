@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.protectedday.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.protectedday.domain.CommitmentKind
import com.wadhakkir.feature.protectedday.domain.CommitmentUnit
import com.wadhakkir.feature.protectedday.domain.Requirement

private fun kindLabel(kind: CommitmentKind): String = when (kind) {
    CommitmentKind.PRAYER -> "صلاة"
    CommitmentKind.QURAN -> "قرآن"
    CommitmentKind.ADHKAR -> "أذكار"
    CommitmentKind.LEARNING -> "تعلم"
    CommitmentKind.READING -> "قراءة"
    CommitmentKind.TASK -> "مهمة"
    CommitmentKind.GOAL -> "هدف"
    CommitmentKind.REVIEW -> "مراجعة"
    CommitmentKind.CUSTOM -> "مخصص"
}

private fun unitLabel(unit: CommitmentUnit): String = when (unit) {
    CommitmentUnit.COUNT -> "مرة"
    CommitmentUnit.MINUTES -> "دقيقة"
    CommitmentUnit.PAGES -> "صفحة"
}

@Composable
fun TemplateEditorScreen(viewModel: TemplateEditorViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "قالب يومي في أمان",
        onBack = onBack,
        snackbarHostState = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::addCommitment,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("إضافة التزام") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "intro") {
                Text(
                    "حدّد الالتزامات اليومية التي تريد حماية يومك من أجلها. الالتزامات الإلزامية هي التي تُبقي التطبيقات المشتتة مغلقة حتى تُنجزها.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }

            items(state.commitments, key = { it.id }) { commitment ->
                CommitmentEditorCard(
                    commitment = commitment,
                    canMoveUp = state.commitments.firstOrNull()?.id != commitment.id,
                    canMoveDown = state.commitments.lastOrNull()?.id != commitment.id,
                    onTitleChange = { viewModel.setTitle(commitment.id, it) },
                    onKindChange = { viewModel.setKind(commitment.id, it) },
                    onRequirementChange = { viewModel.setRequirement(commitment.id, it) },
                    onUnitChange = { viewModel.setUnit(commitment.id, it) },
                    onTargetChange = { viewModel.setTarget(commitment.id, it) },
                    onDelete = { viewModel.removeCommitment(commitment.id) },
                    onMoveUp = { viewModel.moveUp(commitment.id) },
                    onMoveDown = { viewModel.moveDown(commitment.id) },
                )
            }

            item(key = "save") {
                WaPrimaryButton(
                    text = "حفظ القالب",
                    onClick = viewModel::save,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CommitmentEditorCard(
    commitment: com.wadhakkir.feature.protectedday.domain.Commitment,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onTitleChange: (String) -> Unit,
    onKindChange: (CommitmentKind) -> Unit,
    onRequirementChange: (Requirement) -> Unit,
    onUnitChange: (CommitmentUnit) -> Unit,
    onTargetChange: (Int) -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    WaCard {
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            OutlinedTextField(
                value = commitment.title,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("عنوان الالتزام") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                DropdownSelector(
                    label = "النوع",
                    options = CommitmentKind.entries,
                    selected = commitment.kind,
                    labelFor = ::kindLabel,
                    onSelect = onKindChange,
                    modifier = Modifier.weight(1.2f),
                )
                DropdownSelector(
                    label = "الوحدة",
                    options = CommitmentUnit.entries,
                    selected = commitment.unit,
                    labelFor = ::unitLabel,
                    onSelect = onUnitChange,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedTextField(
                    value = commitment.target.toString(),
                    onValueChange = { onTargetChange(it.toIntOrNull()?.coerceAtLeast(1) ?: 1) },
                    modifier = Modifier.weight(1f),
                    label = { Text("الهدف") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.medium,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1.2f)) {
                    Text(
                        if (commitment.requirement == Requirement.REQUIRED) "إلزامي" else "اختياري",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                    Spacer(Modifier.width(WaTheme.spacing.sm))
                    Switch(
                        checked = commitment.requirement == Requirement.REQUIRED,
                        onCheckedChange = { onRequirementChange(if (it) Requirement.REQUIRED else Requirement.OPTIONAL) },
                    )
                }
            }

            HorizontalDivider(color = WaTheme.colors.border)

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "للأعلى")
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "للأسفل")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = WaTheme.colors.error)
                }
            }
        }
    }
}

@Composable
private fun <T> DropdownSelector(
    label: String,
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        TextField(
            value = labelFor(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.textFieldColors(),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelFor(option)) },
                    onClick = { onSelect(option); expanded = false },
                )
            }
        }
    }
}
