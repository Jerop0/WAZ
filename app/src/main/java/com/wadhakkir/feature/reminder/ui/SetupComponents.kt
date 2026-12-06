package com.wadhakkir.feature.reminder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme

/** Real state of one capability, always re-read from the system - never inferred from navigation. */
enum class PermissionRowState { GRANTED, NOT_GRANTED, UNAVAILABLE }

/**
 * One capability in the setup flow and in the notification settings: what it is, whether it is
 * essential or optional, its true current state, and a direct shortcut to the matching system screen.
 */
@Composable
fun PermissionRow(
    title: String,
    essential: Boolean,
    state: PermissionRowState,
    stateText: String,
    description: String,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    /** When true the action is rendered as the prominent button (first-launch setup). */
    prominent: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val (icon, tint) = when (state) {
        PermissionRowState.GRANTED -> Icons.Outlined.CheckCircle to WaTheme.colors.success
        PermissionRowState.NOT_GRANTED -> Icons.Outlined.Warning to WaTheme.colors.warning
        PermissionRowState.UNAVAILABLE -> Icons.Outlined.Info to WaTheme.colors.textSecondary
    }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(start = WaTheme.spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                    Text(
                        if (essential) "  •  أساسي" else "  •  اختياري",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (essential) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
                Text(stateText, style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = WaTheme.colors.textSecondary,
            modifier = Modifier.padding(top = WaTheme.spacing.xs),
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(WaTheme.spacing.xs))
            if (prominent && state != PermissionRowState.GRANTED) {
                WaPrimaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth())
            } else {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
        if (secondaryLabel != null && onSecondary != null) {
            TextButton(onClick = onSecondary) { Text(secondaryLabel) }
        }
    }
}
