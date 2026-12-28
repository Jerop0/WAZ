package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * The one structure of every page: the way back, the title and the actions in a line that grows with the phone's text size,
 * then the content. The line handles the status bar; the app shell handles the bottom, so the Scaffold adds nothing.
 */
@Composable
fun WaScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = { WaTopLine(title, onBack, actions = actions) },
        floatingActionButton = floatingActionButton,
        snackbarHost = { if (snackbarHostState != null) SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        content = content,
    )
}

/** Without [onBack] it is the title of a tab, which is larger and starts where the cards do. */
@Composable
fun WaTopLine(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = if (onBack == null) 18.dp else 8.dp, end = 6.dp, top = 6.dp, bottom = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("back")) { Icon(WaIcons.Back, contentDescription = "رجوع", tint = WaTheme.colors.textSecondary, modifier = Modifier.size(23.dp)) }
        }
        Text(
            title, style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            color = WaTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** An action in the top line. */
@Composable
fun WaTopAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = WaTheme.colors.textSecondary, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp)) }
}

/** The page of cards: 18 dp at the sides and 12 dp between two cards. */
@Composable
fun WaCards(padding: PaddingValues, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards), content = content,
    )
}

/** Where words stand beside each other in columns, the phone's text size grows them only up to [most]; everything else grows with it. */
@Composable
fun LimitedTextSize(most: Float, content: @Composable () -> Unit) {
    val now = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(now.density, now.fontScale.coerceAtMost(most)), content = content)
}
