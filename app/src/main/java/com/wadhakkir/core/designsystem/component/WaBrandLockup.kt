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

/** The mark and the name «وَذَكِّر», for the pages about the app. Icons use the drawables made from the same mark. */
@Composable
fun WaBrandLockup(
    modifier: Modifier = Modifier,
    logoSize: Dp = 96.dp,
    showTagline: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
    ) {
        Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.size(logoSize))
        Text("وَذَكِّر", style = MaterialTheme.typography.headlineLarge, color = WaTheme.colors.textPrimary)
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
