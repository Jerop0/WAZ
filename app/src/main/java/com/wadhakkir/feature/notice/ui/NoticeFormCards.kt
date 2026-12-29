package com.wadhakkir.feature.notice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.theme.RowShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.notice.domain.LineMarks
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.notice.domain.Sentence
import com.wadhakkir.feature.worship.data.WorshipLibraryStore

/** «شكل الإشعار»: «الطويل» or «القصير», and a real notification in the chosen form. */
@Composable
fun NoticeFormCards(selected: NoticeForm, onSelect: (NoticeForm) -> Unit, modifier: Modifier = Modifier) {
    val library by WorshipLibraryStore.library.collectAsStateWithLifecycle()
    val sample = remember(library) { library?.let(NoticeSample::of) }
    WaCard(modifier.testTag("notice_form"), label = "شكل الإشعار") {
        WaSegments(NoticeForm.entries.map { it.labelAr }, selected.ordinal, Modifier.padding(top = 9.dp, bottom = 7.dp).testTag("form_segments")) { onSelect(NoticeForm.entries[it]) }
        WaHint("الطويل: خمس جمل مرتبطة. القصير: ثلاث جمل كاملة.")
        sample?.let { NoticePreview(it.forms(selected).first(), Modifier.padding(top = 12.dp)) }
    }
}

/** A notification as it comes, drawn with the same words in the same colour. */
@Composable
fun NoticePreview(sentences: List<Sentence>, modifier: Modifier = Modifier) {
    val accent = WaTheme.colors.accent
    Column(
        modifier.fillMaxWidth().background(WaTheme.colors.page, RowShape).border(1.dp, WaTheme.colors.border, RowShape).padding(horizontal = 14.dp, vertical = 11.dp).testTag("notice_preview"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(NoticeSample.TITLE, style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary)
        sentences.forEach { s ->
            val text = remember(s, accent) {
                val place = LineMarks.place(s.text, s.mark)
                buildAnnotatedString {
                    if (place == null) append(s.text) else {
                        append(s.text.substring(0, place.first))
                        withStyle(SpanStyle(color = accent)) { append(s.text.substring(place)) }
                        append(s.text.substring(place.last + 1))
                    }
                }
            }
            Text(text, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}
