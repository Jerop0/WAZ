package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.RowShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates

/** Centered loading indicator for screens whose data is still arriving. */
@Composable
fun WaLoading(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/** First-use / empty state with an explanation and one clear action. */
@Composable
fun WaEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(WaTheme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
    ) {
        if (icon != null) {
            Box(
                Modifier.size(64.dp).clip(RowShape).background(WaTheme.colors.soft),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            WaPrimaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.padding(top = WaTheme.spacing.sm))
        }
    }
}

/** Friendly error with an optional retry. */
@Composable
fun WaErrorState(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    WaEmptyState(
        title = "حدث خطأ",
        body = message,
        modifier = modifier,
        actionLabel = if (onRetry != null) "إعادة المحاولة" else null,
        onAction = onRetry,
    )
}

/** Inline status line under a form (success or error). */
@Composable
fun WaInlineMessage(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) WaTheme.colors.error else WaTheme.colors.success,
        modifier = modifier,
    )
}

/** Yes/no confirmation. [destructive] colors the confirm action as a warning. */
@Composable
fun WaConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "إلغاء",
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (destructive) WaTheme.colors.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
        containerColor = WaTheme.colors.card,
    )
}

/** One labeled choice in a [WaChoiceDialog]. */
data class WaChoice(val label: String, val description: String? = null, val warning: Boolean = false, val onClick: () -> Unit)

/** A dialog offering several explicit choices (e.g. how to archive a goal with sub-goals). */
@Composable
fun WaChoiceDialog(title: String, body: String?, choices: List<WaChoice>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                choices.forEachIndexed { i, c ->
                    if (i > 0 || body != null) HorizontalDivider(color = WaTheme.colors.border)
                    TextButton(onClick = c.onClick, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(c.label, style = MaterialTheme.typography.labelLarge, color = if (c.warning) WaTheme.colors.error else MaterialTheme.colorScheme.primary)
                            if (c.description != null) {
                                Text(c.description, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        containerColor = WaTheme.colors.card,
    )
}

/**
 * Honest progress: "أُنجز x من y" with a thin bar. Never an invented percentage.
 * Hidden entirely when there is nothing to measure.
 */
@Composable
fun WaStepsProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    if (total <= 0) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
        LinearProgressIndicator(
            progress = { done.toFloat() / total.toFloat() },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            color = WaTheme.colors.accent,
            trackColor = WaTheme.colors.border,
            strokeCap = StrokeCap.Round,
        )
        Row {
            Text(
                "أُنجز ${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(total.toLong())}",
                style = MaterialTheme.typography.labelMedium,
                color = WaTheme.colors.textSecondary,
            )
        }
    }
}
