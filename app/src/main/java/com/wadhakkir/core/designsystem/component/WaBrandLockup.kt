package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.R
import com.wadhakkir.core.designsystem.theme.WaLatinTagline
import com.wadhakkir.core.designsystem.theme.WaLatinWordmark
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * The approved WaZaker brand lockup: standalone symbol + Arabic wordmark `وَذَكِّر` (IBM
 * Plex Sans Arabic) + Latin wordmark `WaZaker` (Inter) + optional Arabic tagline.
 *
 * Never squeeze the wordmark into a small icon — for icon-sized surfaces, use the drawable
 * `@drawable/wazaker_symbol` directly. This composable is for splash / onboarding / about
 * surfaces where the full lockup is readable.
 */
@Composable
fun WaBrandLockup(
    modifier: Modifier = Modifier,
    orientation: BrandLockupOrientation = BrandLockupOrientation.Vertical,
    symbolSize: Dp = 64.dp,
    showArabicWordmark: Boolean = true,
    showLatinWordmark: Boolean = true,
    showTagline: Boolean = true,
) {
    when (orientation) {
        BrandLockupOrientation.Vertical -> Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            Image(
                painter = painterResource(R.drawable.wazaker_symbol),
                contentDescription = null, // decorative; text labels carry meaning
                modifier = Modifier.size(symbolSize),
            )
            if (showArabicWordmark) {
                Text(
                    "وَذَكِّر",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
            }
            if (showLatinWordmark) {
                Text(
                    "WaZaker",
                    style = WaLatinWordmark,
                    color = WaTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
            }
            if (showTagline) {
                Text(
                    "تذكّر غايتك، واحفظ وقتك.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Remember your purpose, and protect your time.",
                    style = WaLatinTagline,
                    color = WaTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        BrandLockupOrientation.Horizontal -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            Image(
                painter = painterResource(R.drawable.wazaker_symbol),
                contentDescription = null,
                modifier = Modifier.size(symbolSize),
            )
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                if (showArabicWordmark) {
                    Text(
                        "وَذَكِّر",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (showLatinWordmark) {
                    Text(
                        "WaZaker",
                        style = WaLatinWordmark,
                        color = WaTheme.colors.textPrimary,
                    )
                }
                if (showTagline) {
                    Text(
                        "تذكّر غايتك، واحفظ وقتك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

enum class BrandLockupOrientation { Vertical, Horizontal }
