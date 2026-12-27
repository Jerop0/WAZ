package com.wadhakkir.feature.ramadan.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow

private const val TITLE = "تدرّب على الصيام"
private const val DAYS = "اختر ما يناسبك من الاثنين والخميس أو الأيام البيض (١٣ و١٤ و١٥ هجريًا)، وتحقّق من تقويم بلدك. تجنّب العيدين وأيام التشريق."
private const val CONDUCT = "الصوم وقاية. جرّب أن تترك الكذب والخصام كما تترك الطعام والشراب، وإذا استفزّك أحد فتذكّر أنك صائم."
private const val SOURCE = "البخاري ١٩٠٣ و١٩٠٤ · الترمذي ٧٤٥ و٧٦١"

/** Advice before Ramadan. Apart from [RamadanHubScreen], whose checklist and notes are the user's own and are never shared. */
@Composable
internal fun FastingPracticeCard() {
    WaCard {
        Text(TITLE, style = MaterialTheme.typography.titleLarge)
        Text(DAYS, style = MaterialTheme.typography.bodyLarge)
        Text(CONDUCT, style = MaterialTheme.typography.bodyLarge)
        Text(SOURCE, style = MaterialTheme.typography.bodySmall)
        CopyShareRow(TITLE) { ShareText.of(TITLE, DAYS + "\n\n" + CONDUCT, listOf(SOURCE)) }
    }
}
