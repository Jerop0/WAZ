package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.R
import com.wadhakkir.core.designsystem.theme.WaTheme

/** The logo with the name, for the pages about the app: its letters are white on a dark page. Icons use the mark alone. */
@Composable
fun WaBrandLockup(
    modifier: Modifier = Modifier,
    logoSize: Dp = 132.dp,
    showTagline: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
    ) {
        Image(
            painterResource(if (WaTheme.colors.page.luminance() < 0.5f) R.drawable.logo_dark else R.drawable.logo_light), contentDescription = "WaZaker",
            modifier = Modifier.width(logoSize).aspectRatio(854f / 1160f),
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
