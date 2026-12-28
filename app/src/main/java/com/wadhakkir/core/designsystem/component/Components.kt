package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme

/** One part of a page. It has no box: a thin line under it separates it from the next part. */
@Composable
fun WaCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.smd)) { content() }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

private val ButtonPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)

/** The one main action of a page. */
@Composable
fun WaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 56.dp), enabled = enabled, shape = CircleShape, contentPadding = ButtonPadding,
    ) { Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

/** An action beside the main one, in its colour. */
@Composable
fun WaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = Outlined(text, onClick, modifier, enabled, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary)

/** An action that does not ask for attention, for example «نسخ». */
@Composable
fun WaQuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = Outlined(text, onClick, modifier, enabled, WaTheme.colors.strong, WaTheme.colors.textPrimary)

@Composable
private fun Outlined(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, line: Color, letters: Color) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp), enabled = enabled, shape = CircleShape,
        border = BorderStroke(1.dp, if (enabled) line else WaTheme.colors.border), contentPadding = ButtonPadding,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) letters else WaTheme.colors.textSecondary, textAlign = TextAlign.Center) }
}

/** The name of a part of the page, in the action colour. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = WaTheme.colors.accent,
        modifier = modifier.semantics { heading() },
    )
}
