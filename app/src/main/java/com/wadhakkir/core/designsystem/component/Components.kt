package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * Shared Atlantic Fresh building blocks. Reuse these instead of re-styling Cards
 * and Buttons per screen — that is how the identity stays consistent app-wide.
 */

@Composable
fun WaCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, WaTheme.colors.border),
        content = { Column(Modifier.padding(WaTheme.spacing.md)) { content() } },
    )
}

@Composable
fun WaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun WaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = WaTheme.colors.textPrimary,
        modifier = modifier,
    )
}

/**
 * Honest placeholder for a section that is not built yet: says plainly what is missing
 * and which backlog task builds it. Never pretends to work.
 */
@Composable
fun ComingSoonScreen(
    title: String,
    description: String,
    plannedTask: String,
    onOpenSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    WaScreen(
        title = title,
        onBack = onBack,
        actions = {
            androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.Settings,
                    contentDescription = "الإعدادات",
                )
            }
        },
    ) { padding ->
        WaEmptyState(
            icon = androidx.compose.material.icons.Icons.Outlined.Construction,
            title = "هذا القسم لم يُبنَ بعد",
            body = "$description\n\nمخطط له في المهمة $plannedTask.",
            modifier = Modifier.padding(padding),
        )
    }
}
