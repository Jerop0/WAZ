package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme

/** Every row is at least this tall, so it can be tapped with a thumb. */
private val RowHeight = 54.dp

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
                Icon(icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            if (value != null) {
                Text(value, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 12.dp))
            }
            Icon(WaIcons.Forward, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
        }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** A setting: its name, and its present value in the action colour. A tap changes it. */
@Composable
fun WaValueRow(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "تغيير", onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.accent, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
        }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** The switch alone; the row around it is what is tapped and read aloud. */
@Composable
fun WaSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val edge = if (on) WaTheme.colors.accent else WaTheme.colors.strong
    Box(
        modifier.size(46.dp, 28.dp).background(if (on) WaTheme.colors.accent else Color.Transparent, CircleShape).border(1.dp, edge, CircleShape).padding(5.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).background(if (on) WaTheme.colors.onAccent else WaTheme.colors.textSecondary, CircleShape))
    }
}

@Composable
fun WaSwitchRow(title: String, checked: Boolean, modifier: Modifier = Modifier, about: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Column(modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary)
                if (about != null) Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
            }
            WaSwitch(checked)
        }
        HorizontalDivider(color = WaTheme.colors.border)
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
                        title, style = MaterialTheme.typography.titleMedium,
                        color = when { selected -> WaTheme.colors.accent; enabled -> WaTheme.colors.textPrimary; else -> WaTheme.colors.textSecondary },
                    )
                    if (about != null) Text(about, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
            }
            trailing()
        }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** The square box of a step. */
@Composable
fun WaCheckBox(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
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
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** Two or three choices side by side, one of them filled. */
@Composable
fun WaSegments(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().border(1.dp, WaTheme.colors.strong, RoundedCornerShape(26.dp)).padding(4.dp).height(IntrinsicSize.Min).selectableGroup()) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(if (on) WaTheme.colors.accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(i) }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = if (on) WaTheme.colors.onAccent else WaTheme.colors.textPrimary, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Names over a thin line; the chosen one has a line of its own under it. Scrolls when the names do not fit. */
@Composable
fun WaTabs(names: List<String>, selected: Int, modifier: Modifier = Modifier, spread: Boolean = false, onSelect: (Int) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Row(
            (if (spread) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())).selectableGroup(),
            horizontalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(26.dp),
        ) {
            names.forEachIndexed { i, name ->
                val on = i == selected
                Column(
                    Modifier.width(IntrinsicSize.Max).selectable(selected = on, role = Role.Tab) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.heightIn(min = 46.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, color = if (on) WaTheme.colors.accent else WaTheme.colors.textSecondary, maxLines = 1)
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) WaTheme.colors.accent else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = WaTheme.colors.border)
    }
}

/** A filter: filled when it is on. */
@Composable
fun WaChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.clip(shape).background(if (selected) WaTheme.colors.accent else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(BorderStroke(1.dp, WaTheme.colors.strong), shape))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = if (selected) WaTheme.colors.onAccent else WaTheme.colors.textPrimary)
    }
}

/** A round search field. [onSearch] runs from the keyboard's search key; [onClear] empties it. */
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
        modifier.fillMaxWidth().border(1.dp, WaTheme.colors.strong, RoundedCornerShape(26.dp)).heightIn(min = 54.dp).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(WaIcons.Search, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value, onValueChange = onValue, singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = WaTheme.colors.textPrimary),
            cursorBrush = SolidColor(WaTheme.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).testTag("search_field").semantics { contentDescription = hint },
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textSecondary)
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
fun WaProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(modifier.height(height).clip(CircleShape).background(WaTheme.colors.border)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(WaTheme.colors.accent, CircleShape))
    }
}

/** A small grey line of explanation. */
@Composable
fun WaHint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = modifier)
}
