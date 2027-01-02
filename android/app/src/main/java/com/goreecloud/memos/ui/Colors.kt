package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Hsv
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Way
import com.goreecloud.memos.core.fromHsv
import com.goreecloud.memos.core.hex
import com.goreecloud.memos.core.nearby
import com.goreecloud.memos.core.readColor
import com.goreecloud.memos.core.shade
import com.goreecloud.memos.core.solid
import com.goreecloud.memos.core.toHsv
import com.goreecloud.memos.core.written
import kotlin.math.roundToInt

/** The colors used last, and how to remember one. */
class Recent(val colors: List<Paper>, val used: (Paper) -> Unit)
val LocalRecent = compositionLocalOf { Recent(emptyList()) {} }

private fun full(paper: Paper) = Color(solid(paper.source!!))
private val wheel = Brush.sweepGradient(listOf(Paper.Red, Paper.Orange, Paper.Yellow, Paper.Green, Paper.Teal, Paper.Sky, Paper.Indigo, Paper.Purple, Paper.Pink, Paper.Red).map(::full))

/** Six circles: the color now, the ones used last, and a plus for all others. [sample] shows above all colors what is being painted. */
@Composable
fun Papers(chosen: Paper, onChoose: (Paper) -> Unit, modifier: Modifier = Modifier, size: Int = 46, together: Boolean = false, labels: Boolean = false, sample: (@Composable () -> Unit)? = null) {
    val recent = LocalRecent.current
    val now = chosen.now
    // The circles keep their places. Only a color that is not among them takes the first one.
    var row by remember { mutableStateOf(nearby(now, recent.colors)) }
    LaunchedEffect(now) { if (now !in row) row = (listOf(now) + row).take(5) }
    var open by rememberSaveable { mutableStateOf(false) }
    val choose = { paper: Paper -> recent.used(paper); onChoose(paper) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        // Side by side with a button, each one still takes a tap on all of its share.
        val share = if (together) Modifier.weight(1f).height(48.dp) else Modifier.size(maxOf(48, size).dp)
        for (paper in row) {
            val on = paper == now
            Box(share.clip(CircleShape).selectable(on, role = Role.RadioButton) { choose(paper) }.semantics { contentDescription = paper.label }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(size.dp).background(if (labels) colors.tint(paper) else colors.paper(paper), CircleShape).border(if (on) 2.5.dp else 1.5.dp, if (on) colors.mark else colors.outline, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Symbol(Symbols.Check, 20, colors.mark)
                }
            }
        }
        Box(share.clip(CircleShape).clickable(role = Role.Button) { open = true }.semantics { contentDescription = "All colors" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(size.dp).background(wheel, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size((size * .74f).dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) { Symbol(Symbols.Plus, (size * .44f).roundToInt()) }
            }
        }
    }
    if (open) PaperSheet(chosen, choose, sample) { open = false }
}

/** All colors, and behind the last line one of your own. */
@Composable
fun PaperSheet(chosen: Paper, onChoose: (Paper) -> Unit, sample: (@Composable () -> Unit)? = null, onClose: () -> Unit) = Sheet(onClose) {
    var own by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        if (own) OwnColor(chosen.takeIf { it.isOwn }, { own = false }) { onChoose(it); onClose() }
        else AllColors(chosen.now, onChoose, sample) { own = true }
    }
}

@Composable
private fun ColumnScope.AllColors(now: Paper, onChoose: (Paper) -> Unit, sample: (@Composable () -> Unit)?, onOwn: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Color", Modifier.weight(1f).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        val on = now.shown == Paper.Neutral
        Row(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(colors.tonal).then(if (on) Modifier.border(2.dp, colors.mark, CircleShape) else Modifier).selectable(on, role = Role.RadioButton) { onChoose(Paper.Neutral) }.padding(start = 11.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(26.dp).background(colors.paper(Paper.Neutral), CircleShape).border(1.5.dp, colors.outline, CircleShape))
            Text("Plain", style = Type.section)
        }
    }
    if (sample != null) Box(Modifier.padding(bottom = 16.dp)) { sample() }
    for (row in Paper.entries.drop(1).chunked(5)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        for (paper in row) {
            val on = paper == now
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton) { onChoose(paper) }.padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).then(if (on) Modifier.border(2.5.dp, colors.mark, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(47.dp).background(full(paper), CircleShape), contentAlignment = Alignment.Center) { if (on) Symbol(Symbols.Check, 23, light.text) }
                }
                Text(paper.label, style = Type.small.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal), color = if (on) colors.text else colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(colors.line))
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onOwn), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).background(if (now.isOwn) SolidColor(full(now)) else wheel, CircleShape))
        Text("Your own color", Modifier.weight(1f).padding(start = 14.dp), style = Type.row)
        if (now.isOwn) Text(now.label, Modifier.padding(end = 10.dp), style = Type.help, color = colors.soft)
        Symbol(Symbols.ChevronRight, 20, colors.soft)
    }
}

/** The memo that is being painted, small. */
@Composable
fun MemoSample(color: Paper, title: String, text: String, labels: List<String>) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.paper(color)).border(1.dp, colors.edge, RoundedCornerShape(24.dp)).padding(horizontal = 20.dp, vertical = 15.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = Type.tileTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (text.isNotEmpty()) Text(text, Modifier.padding(top = 2.dp), style = Type.help, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    labels.firstOrNull()?.let { LabelSample(it, labelTint(it, colors.shade), Modifier.widthIn(max = 130.dp)) }
}

@Composable
fun LabelSample(name: String, background: Color, modifier: Modifier = Modifier, ink: Color = colors.text) =
    Text(name, modifier.background(background, CircleShape).padding(horizontal = 13.dp, vertical = 5.dp), style = Type.section, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun ColumnScope.OwnColor(start: Paper?, onBack: () -> Unit, onUse: (Paper) -> Unit) {
    val first = remember { toHsv(start?.source ?: 0x3E8FB0) }
    var h by rememberSaveable { mutableDoubleStateOf(first.h) }
    var s by rememberSaveable { mutableDoubleStateOf(first.s) }
    var v by rememberSaveable { mutableDoubleStateOf(first.v) }
    var way by rememberSaveable { mutableStateOf(Way.HEX) }
    // What somebody types stays as it is. Only a drag or another way of writing replaces it.
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    val rgb = fromHsv(Hsv(h, s, v))
    val shades = remember(rgb) { shade(rgb) }
    val wrong = typed?.let { readColor(it, way) == null } == true
    fun use() { if (!wrong) onUse(Paper.of(hex(rgb))!!) }

    Text("Your own color", Modifier.padding(bottom = 14.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((look, paper, label) in listOf(Triple(light, shades.paper, shades.label), Triple(night, shades.paperDark, shades.labelDark)))
            Column(Modifier.weight(1f).background(Color(paper), RoundedCornerShape(24.dp)).border(1.dp, look.edge, RoundedCornerShape(24.dp)).padding(horizontal = 15.dp, vertical = 12.dp)) {
                Text(if (look.dark) "In dark" else "In light", style = Type.small, color = look.soft)
                Text("Groceries", Modifier.padding(top = 2.dp, bottom = 7.dp), style = Type.tileTitle, color = look.text)
                LabelSample("Home", Color(label), ink = look.text)
            }
    }
    BoxWithConstraints(
        Modifier.padding(top = 18.dp).fillMaxWidth().height(156.dp).slides { x, y -> s = x; v = 1 - y; typed = null }.semantics {
            contentDescription = "Strength and brightness"
            stateDescription = "${(s * 100).roundToInt()}% strong, ${(v * 100).roundToInt()}% bright"
            fun step(name: String, change: () -> Unit) = CustomAccessibilityAction(name) { change(); typed = null; true }
            customActions = listOf(step("Stronger") { s = (s + .1).coerceAtMost(1.0) }, step("Paler") { s = (s - .1).coerceAtLeast(0.0) }, step("Brighter") { v = (v + .1).coerceAtMost(1.0) }, step("Darker") { v = (v - .1).coerceAtLeast(0.0) })
        },
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Color.White, hue(h)))).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))))
        Knob(Modifier.offset(maxWidth * s.toFloat() - 15.dp, maxHeight * (1 - v).toFloat() - 15.dp), Color(solid(rgb)), 30)
    }
    BoxWithConstraints(
        Modifier.padding(top = 14.dp).fillMaxWidth().height(48.dp).slides { x, _ -> h = (x * 360).coerceAtMost(359.9); typed = null }.semantics {
            contentDescription = "Hue"
            progressBarRangeInfo = ProgressBarRangeInfo(h.toFloat(), 0f..359f, 23)
            setProgress { h = it.toDouble().coerceIn(0.0, 359.0); typed = null; true }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(26.dp).background(Brush.horizontalGradient((0..6).map { hue(it * 60.0 % 360) }), CircleShape))
        Knob(Modifier.offset(x = (maxWidth - 34.dp) * (h / 360).toFloat()), hue(h), 34)
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.background(colors.tonal, CircleShape).padding(4.dp).selectableGroup()) {
            for (name in Way.entries) {
                val on = name == way
                Box(Modifier.clip(CircleShape).background(if (!on) Color.Transparent else if (colors.dark) colors.mark else Color.White).selectable(on, role = Role.RadioButton) { way = name; typed = null }.heightIn(min = 40.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(name.name, style = Type.section, color = if (!on) colors.soft else if (colors.dark) colors.onMark else colors.text, maxLines = 1)
                }
            }
        }
        Row(Modifier.weight(1f).heightIn(min = 48.dp).border(1.5.dp, if (wrong) colors.danger else colors.line, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(20.dp).background(Color(solid(rgb)), CircleShape))
            val field = remember { TextFieldState(typed ?: written(rgb, way)) }
            val shown = written(rgb, way)
            LaunchedEffect(shown, typed) { if (typed == null) field.setTextAndPlaceCursorAtEnd(shown) }
            val onType by rememberUpdatedState { text: String ->
                typed = text
                // Gray and black have no hue of their own, so the slider stays where it was.
                readColor(text, way)?.let { toHsv(it) }?.let { s = it.s; v = it.v; if (it.s > 0 && it.v > 0) h = it.h }
            }
            BasicTextField(
                field, Modifier.weight(1f).semantics { contentDescription = "Color as ${way.name}" }, lineLimits = TextFieldLineLimits.SingleLine,
                // Only what a person types passes through here, never what a drag writes into the field.
                inputTransformation = InputTransformation.maxLengthTrim(32).then { onType(asCharSequence().toString()) },
                textStyle = Type.section.copy(color = colors.text, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(colors.mark),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done), onKeyboardAction = { use() },
            )
        }
    }
    if (wrong) Text(way.hint, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.help, color = colors.danger)
    Row(Modifier.align(Alignment.End).padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietButton("Cancel", onBack)
        YellowButton("Use this color", ::use, enabled = !wrong, height = 50)
    }
}

private fun hue(h: Double) = Color(solid(fromHsv(Hsv(h, 1.0, 1.0))))

@Composable
private fun Knob(modifier: Modifier, color: Color, size: Int) = Box(modifier.size(size.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape).padding(3.dp).background(color, CircleShape))

/** Where a finger is, from 0 to 1 in both directions. The sheet below does not move with it. */
@Composable
private fun Modifier.slides(onMove: (Double, Double) -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    return pointerInput(Unit) {
        fun tell(at: Offset) = move((at.x / size.width).toDouble().coerceIn(0.0, 1.0), (at.y / size.height).toDouble().coerceIn(0.0, 1.0))
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume(); tell(down.position)
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume(); tell(change.position)
            }
        }
    }
}
