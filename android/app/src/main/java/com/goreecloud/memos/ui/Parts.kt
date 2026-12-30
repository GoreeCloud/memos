package com.goreecloud.memos.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Paper

@Composable
fun Symbol(symbol: ImageVector, size: Int = 24, tint: Color = colors.text, modifier: Modifier = Modifier) = Icon(symbol, contentDescription = null, modifier = modifier.size(size.dp), tint = tint)

@Composable
fun RoundButton(symbol: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean = false, size: Int = 22, tint: Color = colors.soft, enabled: Boolean = true) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled, onClickLabel = null, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(42.dp).background(if (on) colors.chosen else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            Symbol(symbol, size, if (on) colors.onChosen else if (enabled) tint else tint.copy(alpha = .4f))
        }
    }
}

@Composable
fun YellowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, height: Int = 44) {
    Box(
        modifier.heightIn(min = height.dp).clip(CircleShape).background(if (enabled) colors.brand else colors.tonal).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.button, color = if (enabled) colors.onBrand else colors.soft) }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = colors.text) {
    Box(modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text(text, style = Type.button, color = color) }
}

@Composable
fun Chip(text: String, on: Boolean = false, onClick: () -> Unit, count: Int? = null, symbol: ImageVector? = null, background: Color = colors.tonal, countColor: Color = colors.soft, tinted: Boolean = false) {
    // A label keeps its color when it is chosen. A line around it and a tick say so.
    val ink = if (on && !tinted) colors.onBrand else colors.text
    Row(
        Modifier.heightIn(min = 42.dp).clip(CircleShape).background(if (on && !tinted) colors.brand else background).then(if (on && tinted) Modifier.border(2.dp, colors.mark, CircleShape) else Modifier).selectable(on, role = Role.Button, onClick = onClick).padding(horizontal = 17.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (symbol != null) Symbol(symbol, 17, ink) else if (on && tinted) Symbol(Symbols.Check, 17, ink)
        Text(text, style = Type.section, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text("$count", style = Type.section.copy(fontWeight = FontWeight.Medium), color = if (on) ink else countColor)
    }
}

@Composable
fun Papers(chosen: Paper, onChoose: (Paper) -> Unit, modifier: Modifier = Modifier, size: Int = 46, together: Boolean = false, labels: Boolean = false) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (paper in Paper.entries) {
            val on = paper == chosen
            Box(
                // Side by side with a button, each one still takes a tap on all of its share.
                (if (together) Modifier.weight(1f).height(48.dp) else Modifier.size(maxOf(48, size).dp)).clip(CircleShape).selectable(on, role = Role.RadioButton) { onChoose(paper) }.semantics { contentDescription = paper.label },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(size.dp).background(if (labels) colors.tint(paper) else colors.paper(paper), CircleShape).border(if (on) 2.5.dp else 1.5.dp, if (on) colors.mark else colors.outline, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Symbol(Symbols.Check, 20, colors.mark)
                }
            }
        }
    }
}

/** A sheet from the bottom. Its first line says what it is about. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, background: Color = colors.surface, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = background, contentColor = colors.text,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 18.dp).size(38.dp, 4.5.dp).background(colors.soft.copy(alpha = .45f), CircleShape)) },
    ) { Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 14.dp), content = content) }
}

@Composable
fun SheetRow(symbol: ImageVector, text: String, onClick: () -> Unit, more: String? = null, danger: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Symbol(symbol, 23, if (danger) colors.danger else colors.soft)
        Spacer(Modifier.width(18.dp))
        Text(text, Modifier.weight(1f), style = Type.row, color = if (danger) colors.danger else colors.text)
        if (more != null) Text(more, Modifier.padding(start = 12.dp), style = Type.help, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One line of Settings, with a thin line below it. */
@Composable
fun SettingRow(title: String, help: String?, modifier: Modifier = Modifier, symbol: ImageVector? = null, lead: (@Composable () -> Unit)? = null, end: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (symbol != null) {
                Symbol(symbol, 22, colors.soft)
                Spacer(Modifier.width(18.dp))
            }
            if (lead != null) {
                lead()
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.row)
                if (help != null) Text(help, Modifier.padding(top = 2.dp), style = Type.help, color = colors.soft)
            }
            Spacer(Modifier.width(16.dp))
            end()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}

@Composable
fun SwitchRow(title: String, help: String, on: Boolean, onChange: (Boolean) -> Unit) = SettingRow(title, help, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
    Switch(
        on, onCheckedChange = null,
        colors = SwitchDefaults.colors(checkedThumbColor = colors.onMark, checkedTrackColor = colors.mark, uncheckedThumbColor = colors.soft, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = colors.soft),
    )
}

@Composable
fun LinkRow(title: String, help: String?, symbol: ImageVector? = null, onClick: () -> Unit) = SettingRow(title, help, Modifier.clickable(role = Role.Button, onClick = onClick), symbol) { Symbol(Symbols.ChevronRight, 20, colors.soft) }

/** Several answers, one of them chosen. */
@Composable
fun <T> Answers(options: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) = Column(Modifier.selectableGroup()) {
    for (option in options) {
        val on = option == chosen
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton) { onChoose(option) }, verticalAlignment = Alignment.CenterVertically) {
            Text(label(option), Modifier.weight(1f), style = Type.row)
            if (on) Symbol(Symbols.Check, 22, colors.mark)
        }
    }
}

/** One line to type in, for searches and names. */
@Composable
fun LineField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, action: ImeAction = ImeAction.Done, capitals: Boolean = false, onAction: () -> Unit = {}) {
    val text = remember { TextFieldState(value) }
    val change by rememberUpdatedState(onChange)
    // Cleared from outside, for example after a label was added.
    LaunchedEffect(value) { if (value != text.text.toString()) text.setTextAndPlaceCursorAtEnd(value) }
    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect { change(it) } }
    BasicTextField(
        text, modifier.semantics { contentDescription = hint }, inputTransformation = InputTransformation.maxLengthTrim(200), lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = Type.row.copy(color = colors.text, fontWeight = FontWeight.Normal), cursorBrush = SolidColor(colors.mark),
        keyboardOptions = KeyboardOptions(if (capitals) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, imeAction = action), onKeyboardAction = { onAction() },
        decorator = { field -> Box(contentAlignment = Alignment.CenterStart) { if (text.text.isEmpty()) Text(hint, style = Type.row.copy(fontWeight = FontWeight.Normal), color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis); field() } },
    )
}
