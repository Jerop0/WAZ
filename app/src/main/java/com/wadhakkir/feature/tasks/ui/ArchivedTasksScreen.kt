package com.wadhakkir.feature.tasks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Icon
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ArchivedTasksViewModel(private val tasks: TaskRepository) : ViewModel() {
    val archived: StateFlow<List<TaskEntity>?> = tasks.observeArchived()
        .map<List<TaskEntity>, List<TaskEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun restore(id: Long) {
        viewModelScope.launch {
            _message.value = try { tasks.restore(id); "تمت استعادة المهمة" } catch (e: Exception) { taskErrorAr(e) }
        }
    }
}

@Composable
fun ArchivedTasksScreen(viewModel: ArchivedTasksViewModel, onBack: () -> Unit) {
    val archived by viewModel.archived.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(title = "المهام المؤرشفة", onBack = onBack, snackbarHostState = snackbar) { padding ->
        val list = archived
        when {
            list == null -> Unit
            list.isEmpty() -> WaEmptyState(
                icon = Icons.Outlined.Archive,
                title = "لا توجد مهام مؤرشفة",
                body = "المهام التي تؤرشفها تظهر هنا، ويمكنك استعادتها في أي وقت.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(WaTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
            ) {
                items(list, key = { it.id }) { t ->
                    WaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(t.title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                                Text(
                                    (t.dateEpochDay?.let { WaDates.formatDayShort(it) } ?: "غير مجدولة") + " · " + t.category.labelAr(),
                                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                                )
                            }
                            TextButton(onClick = { viewModel.restore(t.id) }) {
                                Icon(Icons.Outlined.Restore, contentDescription = null)
                                Text(" استعادة")
                            }
                        }
                    }
                }
            }
        }
    }
}
