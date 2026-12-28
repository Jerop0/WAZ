package com.wadhakkir.feature.notice.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.notice.domain.Notice
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.worship.data.WorshipLibraryStore

/** «مختصر» and «كامل», one under the other, each with what it holds. One tap chooses. */
@Composable
fun NoticeFormCards(selected: NoticeForm, onSelect: (NoticeForm) -> Unit, modifier: Modifier = Modifier) {
    val library by WorshipLibraryStore.library.collectAsStateWithLifecycle()
    val sample = remember(library) { library?.let(NoticeSample::of) }
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NoticeForm.entries.forEach { form -> FormCard(form, form == selected, sample) { onSelect(form) } }
    }
}

@Composable
private fun FormCard(form: NoticeForm, selected: Boolean, sample: Notice?, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).testTag("form_${form.name}"),
        shape = shape, color = Color.Transparent, border = BorderStroke(1.5.dp, if (selected) WaTheme.colors.accent else WaTheme.colors.border),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    form.labelAr, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    color = if (selected) WaTheme.colors.accent else WaTheme.colors.textPrimary,
                )
                if (selected) Icon(WaIcons.Check, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(22.dp))
            }
            Text(form.aboutAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            linesOf(form, sample).forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textPrimary) }
        }
    }
}

/** The first two rows of a real notification in the short form, or the names of the sections of the full one. */
private fun linesOf(form: NoticeForm, sample: Notice?): List<String> = when (form) {
    NoticeForm.SHORT -> sample?.short.orEmpty().take(2).map { it.label + ": " + it.text }
    NoticeForm.FULL -> listOf("النية، ثم الفائدة، ثم الاسم والآية")
}
