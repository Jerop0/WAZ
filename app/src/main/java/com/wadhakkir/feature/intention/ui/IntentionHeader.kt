package com.wadhakkir.feature.intention.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * Static concept header for النية. These are the *concept* and neutral examples — not a
 * fabricated religious article. Final wording is owner-refinable (see tasks/V1-05). There is
 * NO personal-purpose editor here.
 */
@Composable
fun IntentionHeader() {
    WaCard {
        Text("النية", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "حوّل كل عادة إلى عبادة بتغيير النية",
            style = MaterialTheme.typography.titleLarge,
            color = WaTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text(
            "حتى العبادات والأعمال اليومية قد تتحوّل إلى عادة يغفل فيها القلب عن النية، فجدِّد نيتك بين الحين والآخر.",
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text(
            "بالنية الصادقة المشروعة يتحول المباح اليومي إلى عبادة تُثاب عليها. من أمثلة ذلك:",
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            listOf(
                "الأكل لتقوى على طاعة الله.",
                "العمل لكسب الرزق الحلال وكفاية النفس.",
                "الزواج للعفاف وبناء أسرة صالحة.",
                "النوم للراحة والاستعداد لعبادة الله.",
                "تعلّم العلم النافع لنفع النفس والناس.",
            ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary) }
        }
    }
}
