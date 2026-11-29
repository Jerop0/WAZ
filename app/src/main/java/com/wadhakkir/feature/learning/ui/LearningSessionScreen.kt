package com.wadhakkir.feature.learning.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChoice
import com.wadhakkir.core.designsystem.component.WaChoiceDialog
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.learning.data.LearningResourceEntity
import com.wadhakkir.feature.learning.data.LearningResourceRepository
import com.wadhakkir.feature.learning.data.LearningResourceType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LearningSessionState(
    val resources: List<LearningResourceEntity> = emptyList(),
    val selectedGoalId: Long? = null,
)

class LearningSessionViewModel(
    private val repository: LearningResourceRepository,
    private val goalId: Long? = null,
) : ViewModel() {

    val state: StateFlow<LearningSessionState> = (goalId?.let { repository.observeByGoal(it) } ?: repository.observeAll())
        .map { LearningSessionState(resources = it, selectedGoalId = goalId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearningSessionState())

    fun save(id: Long, title: String, type: LearningResourceType, url: String?, filePath: String?, targetMinutes: Int) {
        viewModelScope.launch {
            repository.save(id, state.value.selectedGoalId, title, type, url, filePath, targetMinutes)
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}

@Composable
fun LearningSessionScreen(
    viewModel: LearningSessionViewModel,
    onBack: () -> Unit,
    onStartFocus: (resourceId: Long, title: String, minutes: Int) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var resourceToDelete by remember { mutableStateOf<LearningResourceEntity?>(null) }

    WaScreen(
        title = "مصادر التعلم",
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "header") {
                WaCard {
                    Text("مصادر مرتبطة بالهدف", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "أضف فيديو، دورة، كتاب، ملف PDF أو موقع. ابدأ جلسة تركيز مدتها ٥/١٠/١٥/٣٠ دقيقة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    WaPrimaryButton(text = "مصدر جديد", onClick = { showAdd = true })
                }
            }

            if (state.resources.isEmpty()) {
                item(key = "empty") {
                    WaCard {
                        Text(
                            "لا توجد مصادر تعلم مرتبطة. أضف مصدرًا لتبدأ جلسة دراسة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaTheme.colors.textSecondary,
                        )
                    }
                }
            }

            items(state.resources.size, key = { state.resources[it].id }) { index ->
                val resource = state.resources[index]
                ResourceCard(
                    resource = resource,
                    onStart = { onStartFocus(resource.id, resource.title, resource.targetMinutes) },
                    onDelete = { resourceToDelete = resource },
                )
            }
        }
    }

    if (showAdd) {
        AddResourceDialog(
            onConfirm = { title, type, url, filePath, target ->
                viewModel.save(0L, title, type, url, filePath, target)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }

    resourceToDelete?.let { r ->
        WaConfirmDialog(
            title = "حذف المصدر",
            body = "حذف «${r.title}»؟ لن يُحذف سجلّ جلسات التركيز.",
            confirmLabel = "حذف",
            destructive = true,
            onConfirm = { viewModel.delete(r.id); resourceToDelete = null },
            onDismiss = { resourceToDelete = null },
        )
    }
}

@Composable
private fun ResourceCard(
    resource: LearningResourceEntity,
    onStart: () -> Unit,
    onDelete: () -> Unit,
) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (LearningResourceType.valueOf(resource.type)) {
                    LearningResourceType.VIDEO -> Icons.Outlined.PlayArrow
                    LearningResourceType.COURSE -> Icons.Outlined.School
                    LearningResourceType.PDF -> Icons.Outlined.Book
                    LearningResourceType.BOOK -> Icons.Outlined.Book
                    LearningResourceType.WEBSITE -> Icons.Outlined.School
                },
                contentDescription = null,
                tint = WaTheme.colors.accent,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.size(WaTheme.spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(resource.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(
                    typeLabel(resource.type) + " · ${resource.targetMinutes} دقيقة",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaTheme.colors.textSecondary,
                )
                resource.url?.let {
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Close, contentDescription = "حذف") }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            WaPrimaryButton(text = "بدء جلسة", onClick = onStart, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AddResourceDialog(
    onConfirm: (String, LearningResourceType, String?, String?, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(LearningResourceType.VIDEO) }
    var url by remember { mutableStateOf("") }
    var filePath by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("15") }
    var showTypePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مصدر جديد", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().clickable { showTypePicker = true }.padding(vertical = WaTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("النوع:", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(typeLabel(type.name), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("الرابط") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = filePath, onValueChange = { filePath = it }, label = { Text("مسار الملف") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("الهدف اليومي (دقائق)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val t = target.toIntOrNull() ?: 15
                    if (title.isNotBlank()) onConfirm(title, type, url.takeIf { it.isNotBlank() }, filePath.takeIf { it.isNotBlank() }, t)
                },
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )

    if (showTypePicker) {
        WaChoiceDialog(
            title = "نوع المصدر",
            body = null,
            choices = LearningResourceType.entries.map { t ->
                WaChoice(
                    label = typeLabel(t.name),
                    onClick = { type = t; showTypePicker = false },
                )
            },
            onDismiss = { showTypePicker = false },
        )
    }
}

private fun typeLabel(typeName: String): String = when (typeName) {
    LearningResourceType.VIDEO.name -> "فيديو"
    LearningResourceType.COURSE.name -> "دورة"
    LearningResourceType.BOOK.name -> "كتاب"
    LearningResourceType.PDF.name -> "PDF"
    LearningResourceType.WEBSITE.name -> "موقع"
    else -> typeName
}
