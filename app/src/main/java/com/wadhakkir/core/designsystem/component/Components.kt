package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.ButtonShape
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.IconShape
import com.wadhakkir.core.designsystem.theme.RowShape
import com.wadhakkir.core.designsystem.theme.WaTheme

/** The look of every card: its colour, a thin edge and round corners. No shadow. */
@Composable
fun Modifier.waCard(shape: Shape = CardShape): Modifier =
    clip(shape).background(WaTheme.colors.card).border(1.dp, WaTheme.colors.border, shape)

/** Inside a card: 16 dp at the sides and 14 above and below. */
val CardPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)

/** Under the last row of a card is a line of actions, which is tall by itself. */
val CardPaddingWithActions = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)

/** One part of a page: a card with its small title [label], and [aside] at the other end of that line. The page leaves 12 dp between two. */
@Composable
fun WaCard(
    modifier: Modifier = Modifier,
    label: String? = null,
    aside: String? = null,
    padding: PaddingValues = CardPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().waCard().padding(padding)) {
        if (label != null) CardLabel(label, aside)
        content()
    }
}

/** The small title of a card, with a count or a time at its end. */
@Composable
fun CardLabel(label: String, aside: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.label, modifier = Modifier.weight(1f).semantics { heading() })
        if (aside != null) Text(aside, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textSecondary)
    }
}

/** Rows that belong together, in one card with a thin line between them. A row that is not shown leaves no line. */
@Composable
fun WaRows(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    WaLines(modifier.fillMaxWidth().waCard().padding(horizontal = 16.dp, vertical = 2.dp), content)

/** Rows with a thin line between them, inside a card that something else draws. */
@Composable
fun WaLines(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val line = WaTheme.colors.border
    var lines by remember { mutableStateOf(emptyList<Int>()) }
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth().drawBehind {
            lines.forEach { y -> drawLine(line, Offset(0f, y + 0.5.dp.toPx()), Offset(size.width, y + 0.5.dp.toPx()), 1.dp.toPx()) }
        },
    ) { children, constraints ->
        val rows = children.map { it.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }.filter { it.height > 0 }
        val between = 1.dp.roundToPx()
        val tops = ArrayList<Int>(rows.size)
        var y = 0
        rows.forEachIndexed { i, row ->
            if (i > 0) y += between
            tops.add(y)
            y += row.height
        }
        lines = tops.drop(1).map { it - between }
        layout(constraints.maxWidth, y.coerceAtLeast(constraints.minHeight)) { rows.forEachIndexed { i, row -> row.placeRelative(0, tops[i]) } }
    }
}

/** The same card for the rows of a long list, which are made one by one: each row draws its own piece of it. */
@Composable
fun Modifier.waCardPart(first: Boolean, last: Boolean): Modifier {
    val fill = WaTheme.colors.card
    val line = WaTheme.colors.border
    return this.drawBehind {
        val round = 20.dp.toPx()
        val edge = 1.dp.toPx()
        val top = if (first) 0f else -round * 2
        val bottom = if (last) size.height else size.height + round * 2
        clipRect {
            drawRoundRect(fill, Offset(0f, top), Size(size.width, bottom - top), CornerRadius(round))
            drawRoundRect(line, Offset(edge / 2, top + edge / 2), Size(size.width - edge, bottom - top - edge), CornerRadius(round - edge / 2), style = Stroke(edge))
            if (!first) drawLine(line, Offset(16.dp.toPx(), edge / 2), Offset(size.width - 16.dp.toPx(), edge / 2), edge)
        }
    }.padding(horizontal = 16.dp, vertical = 2.dp)
}

/** An icon on its soft square. */
@Composable
fun WaIconSquare(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier.size(42.dp).background(WaTheme.colors.soft, IconShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
    }
}

/** A door to a part of the app, a card of its own: the icon, the name, a line about it, and a count at the end. */
@Composable
fun WaLinkCard(title: String, icon: ImageVector, modifier: Modifier = Modifier, about: String? = null, value: String? = null, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().waCard(RowShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        WaIconSquare(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
        if (value != null) Text(value, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
    }
}

/** Half of a line: the icon above the name. */
@Composable
fun WaTile(title: String, about: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.waCard(RowShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp)) {
        WaIconSquare(icon)
        Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
        Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
    }
}

/** A small square card: an icon and one word. */
@Composable
fun WaSmallTile(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.waCard(FieldShape).clickable(role = Role.Button, onClick = onClick).padding(top = 10.dp, bottom = 7.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
        Text(title, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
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
        onClick = onClick, modifier = modifier.heightIn(min = 46.dp), enabled = enabled, shape = ButtonShape, contentPadding = ButtonPadding,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** The action beside the main one. */
@Composable
fun WaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 46.dp), enabled = enabled, shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) WaTheme.colors.accent else WaTheme.colors.border), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (enabled) WaTheme.colors.accent else WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** An action that is only a word, under a line or beside a title. */
@Composable
fun WaTextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Row(
        modifier.clip(IconShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 46.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val color: Color = if (enabled) WaTheme.colors.accent else WaTheme.colors.textSecondary
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** The name of a group of cards, above them. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = WaTheme.colors.label,
        modifier = modifier.padding(top = 4.dp).semantics { heading() },
    )
}
