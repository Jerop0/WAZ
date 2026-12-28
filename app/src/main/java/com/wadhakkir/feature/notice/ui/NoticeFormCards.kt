package com.wadhakkir.feature.notice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.theme.RowShape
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
    val edge = if (selected) WaTheme.colors.accent else WaTheme.colors.border
    Column(
        Modifier.fillMaxWidth().clip(RowShape).background(if (selected) WaTheme.colors.soft else WaTheme.colors.card).border(1.dp, edge, RowShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).testTag("form_${form.name}").padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                form.labelAr, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                color = if (selected) WaTheme.colors.accent else WaTheme.colors.textPrimary,
            )
            if (selected) Icon(WaIcons.Check, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(22.dp))
        }
        Text(form.aboutAr, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        // The chosen form shows the whole notification as it will come; the other one its beginning.
        linesOf(form, sample, whole = selected).forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textPrimary) }
    }
}

private fun linesOf(form: NoticeForm, sample: Notice?, whole: Boolean): List<String> = when (form) {
    NoticeForm.SHORT -> sample?.short.orEmpty().let { if (whole) it else it.take(2) }.map { it.label + ": " + it.text }
    NoticeForm.FULL -> if (whole && sample != null) sample.sections.map { it.label + ": " + it.text } else listOf("النية، ثم الفائدة، ثم الاسم والآية")
}
