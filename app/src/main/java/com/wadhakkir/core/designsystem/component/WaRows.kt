package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.ChipShape
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme

/** Every row is at least this tall, so it can be tapped with a thumb. Rows stand in [WaRows], which draws the card and the lines. */
private val RowHeight = 52.dp

/** A row that opens a page: its name, what it is about, and a value or a number before the arrow. */
@Composable
fun WaLinkRow(
    title: String,
    modifier: Modifier = Modifier,
    about: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(23.dp))
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            if (value != null) {
                Text(value, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 12.dp))
            }
            Icon(WaIcons.Forward, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/** A setting: its name, and its present value in the accent. A tap changes it. */
@Composable
fun WaValueRow(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "تغيير", onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.accent, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** The switch alone; the row around it is what is tapped and read aloud. */
@Composable
fun WaSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val edge = if (on) WaTheme.colors.accent else WaTheme.colors.strong
    Box(
        modifier.size(46.dp, 27.dp).background(if (on) edge else Color.Transparent, CircleShape).border(1.5.dp, edge, CircleShape).padding(4.5.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).background(if (on) WaTheme.colors.onAccent else edge, CircleShape))
    }
}

@Composable
fun WaSwitchRow(title: String, checked: Boolean, modifier: Modifier = Modifier, about: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Column(modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary)
                if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            WaSwitch(checked)
        }
    }
}

/** One of several choices. [trailing] is an action of its own, such as listening. */
@Composable
fun WaRadioRow(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    about: String? = null,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {},
    onSelect: () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                    .heightIn(min = RowHeight).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(24.dp).border(if (selected) 8.dp else 1.5.dp, if (selected) WaTheme.colors.accent else WaTheme.colors.strong, CircleShape))
                Column(Modifier.weight(1f)) {
                    Text(
                        title, style = MaterialTheme.typography.bodyLarge,
                        color = when { selected -> WaTheme.colors.accent; enabled -> WaTheme.colors.textPrimary; else -> WaTheme.colors.textSecondary },
                    )
                    if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                }
            }
            trailing()
        }
    }
}

/** The square box of a step. */
@Composable
fun WaCheckBox(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(7.dp)
    val edge = if (checked) WaTheme.colors.accent else WaTheme.colors.strong
    Box(
        modifier.size(24.dp).background(if (checked) WaTheme.colors.accent else Color.Transparent, shape).border(1.5.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(WaIcons.CheckBold, contentDescription = null, tint = WaTheme.colors.onAccent, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun WaCheckRow(title: String, checked: Boolean, modifier: Modifier = Modifier, about: String? = null, trailing: @Composable () -> Unit = {}, onChange: (Boolean) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 50.dp).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WaCheckBox(checked)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = if (checked) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary)
                    if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                }
            }
            trailing()
        }
    }
}

/** Two or three choices side by side, one of them filled. */
@Composable
fun WaSegments(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().background(WaTheme.colors.page, shape).border(1.dp, WaTheme.colors.border, shape).padding(4.dp)
            .height(IntrinsicSize.Min).selectableGroup(),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(if (on) WaTheme.colors.accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(i) }.heightIn(min = 40.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = if (on) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                    color = if (on) WaTheme.colors.onAccent else WaTheme.colors.textPrimary, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** A few names that always stand in the same places. When the widest does not fit its part of the row, they stand in two rows. */
@Composable
fun WaTabBar(names: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(names, style, density) { with(density) { names.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val each = if ((maxWidth - 8.dp) / names.size >= widest + 8.dp) names.size else (names.size + 1) / 2
        Column(Modifier.fillMaxWidth().background(WaTheme.colors.page, shape).border(1.dp, WaTheme.colors.border, shape).padding(4.dp).selectableGroup()) {
            names.indices.chunked(each).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { i ->
                        val on = i == selected
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) WaTheme.colors.accent else Color.Transparent)
                                .selectable(selected = on, role = Role.Tab) { onSelect(i) }.heightIn(min = 48.dp).testTag("tab_$i"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(names[i], style = if (on) style else MaterialTheme.typography.bodyMedium, color = if (on) WaTheme.colors.onAccent else WaTheme.colors.textPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/** The parts of one page as chips, one of them chosen. Scrolls when the names do not fit. */
@Composable
fun WaTabs(names: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, name -> WaChip(name, i == selected, role = Role.Tab) { onSelect(i) } }
    }
}

/** A filter or a part of the page. The chosen one is soft with the accent around it. */
@Composable
fun WaChip(label: String, selected: Boolean, modifier: Modifier = Modifier, role: Role = Role.RadioButton, style: TextStyle? = null, onClick: () -> Unit) {
    // What is tapped is taller than what is seen.
    Box(
        modifier.clip(ChipShape).selectable(selected = selected, role = role, onClick = onClick).heightIn(min = 46.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.background(if (selected) WaTheme.colors.soft else WaTheme.colors.card, ChipShape)
                .border(1.dp, if (selected) WaTheme.colors.accent else WaTheme.colors.border, ChipShape)
                .heightIn(min = 38.dp).padding(horizontal = 15.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = style ?: MaterialTheme.typography.labelMedium, color = if (selected || style != null) WaTheme.colors.accent else WaTheme.colors.textPrimary)
        }
    }
}

/** The search field. [onSearch] runs from the keyboard's search key; [onClear] empties it. */
@Composable
fun WaSearchField(
    value: String,
    hint: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    onSearch: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().waCard(FieldShape).heightIn(min = 48.dp).padding(start = 15.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(WaIcons.Search, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value, onValueChange = onValue, singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = WaTheme.colors.textPrimary),
            cursorBrush = SolidColor(WaTheme.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).testTag("search_field").semantics { contentDescription = hint },
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    field()
                }
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onValue("") }) {
                Icon(WaIcons.Close, contentDescription = "مسح", tint = WaTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
            }
        } else {
            Spacer(Modifier.width(14.dp))
        }
    }
}

/** A thin line that fills from the right. */
@Composable
fun WaProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 5.dp) {
    Box(modifier.height(height).clip(CircleShape).background(WaTheme.colors.border)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(WaTheme.colors.accent, CircleShape))
    }
}

/** A small grey line of explanation. */
@Composable
fun WaHint(text: String, modifier: Modifier = Modifier, textAlign: androidx.compose.ui.text.style.TextAlign? = null) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = modifier, textAlign = textAlign)
}
