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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.R
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.notice.domain.Notice
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.worship.data.WorshipLibraryStore

/** «مختصر» and «كامل», one under the other, each with the same notification as it looks in that form. One tap chooses. */
@Composable
fun NoticeFormCards(selected: NoticeForm, onSelect: (NoticeForm) -> Unit, modifier: Modifier = Modifier) {
    val library by WorshipLibraryStore.library.collectAsStateWithLifecycle()
    val sample = remember(library) { library?.let(NoticeSample::of) }
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md)) {
        NoticeForm.entries.forEach { form -> FormCard(form, form == selected, sample) { onSelect(form) } }
    }
}

@Composable
private fun FormCard(form: NoticeForm, selected: Boolean, sample: Notice?, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    val accent = if (selected) MaterialTheme.colorScheme.primary else WaTheme.colors.border
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).testTag("form_${form.name}"),
        shape = shape, color = MaterialTheme.colorScheme.surface, border = BorderStroke(if (selected) 2.dp else 1.dp, accent),
    ) {
        Column(Modifier.padding(WaTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(form.labelAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked, contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary, modifier = Modifier.size(28.dp),
                )
            }
            if (sample != null) Picture(form, sample)
            Text(form.aboutAr, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        }
    }
}

/** The notification as the phone draws it. */
@Composable
private fun Picture(form: NoticeForm, notice: Notice) {
    val text = WaTheme.colors.textPrimary
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = WaTheme.colors.surfaceSecondary) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_notification), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text("وَذَكِّر · الآن", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            Text(NoticeSample.TITLE, style = MaterialTheme.typography.titleSmall, color = text)
            if (form == NoticeForm.SHORT) {
                notice.short.forEach { row ->
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(row.label + ":") }
                            append(" " + row.text)
                        },
                        style = MaterialTheme.typography.bodySmall, color = text,
                    )
                }
            } else {
                notice.sections.forEach { section ->
                    Text(section.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = text)
                    Text(section.text, style = MaterialTheme.typography.bodySmall, color = text)
                }
            }
            Text("عرض المنشور", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
