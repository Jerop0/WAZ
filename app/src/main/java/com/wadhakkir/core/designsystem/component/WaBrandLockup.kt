package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * The approved WaZaker brand lockup — the exact supplied artwork
 * (`design/brand/source/wazaker_sunrise_road_logo.png`, Sunrise Road): turquoise arch, rising sun,
 * teal-to-blue road with its white path, Arabic `وَذَكِّر` and Latin `WaZaker`.
 *
 * This is the full complete lockup; use it on splash / onboarding / about surfaces where the
 * wordmark is readable. For icon-sized surfaces use the launcher/notification symbol derivatives
 * (`@mipmap/ic_launcher_foreground`, `@drawable/ic_notification`), never this full lockup.
 */
@Composable
fun WaBrandLockup(
    modifier: Modifier = Modifier,
    logoSize: Dp = 200.dp,
    showTagline: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
    ) {
        Image(
            painter = painterResource(R.drawable.wazaker_logo_full),
            contentDescription = "وَذَكِّر WaZaker",
            modifier = Modifier.size(logoSize),
        )
        if (showTagline) {
            Text(
                "ذَكِّر قلبك بالله، وجدِّد نيتك، واستعد للآخرة.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
