package com.goreecloud.memos.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Bar
import com.goreecloud.memos.core.Feature
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Period
import com.goreecloud.memos.core.Speed
import com.goreecloud.memos.core.Trouble
import com.goreecloud.memos.core.summarize
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

private val short = DateTimeFormatter.ofPattern("MMM d")
private val long = DateTimeFormatter.ofPattern("EEEE, MMMM d")
private val full = DateTimeFormatter.ofPattern("MMMM d, yyyy")
private fun number(value: Long) = NumberFormat.getIntegerInstance().format(value)
private fun named(bar: Bar) = if (bar.from == bar.to) long.format(bar.from) else "${short.format(bar.from)} to ${short.format(bar.to)}"

private val uses = listOf(Feature.Ticked to "Items ticked off", Feature.Searches to "Searches", Feature.Checklists to "Checklists made", Feature.Pinned to "Memos pinned", Feature.Links to "Links added", Feature.Files to "Backups")
private val troubles = mapOf(Trouble.Saving to "while saving", Trouble.Opening to "while opening your memos", Trouble.Files to "with a backup", Trouble.Other to "elsewhere in the app")
private val meanings = listOf(
    "Memos written" to "New memos. Changes to a memo and restored backups are not counted.",
    "Items ticked off" to "Checklist items marked as done, here or in a widget. Taking a tick back changes nothing.",
    "Searches" to "Times you searched your memos. Typing and correcting is one search. The words are never kept.",
    "Checklists made" to "Memos that got their first checklist items.",
    "Memos pinned" to "Times a memo was pinned.",
    "Links added" to "Links to another memo that were saved.",
    "Backups" to "Backups that were saved. The numbers are not part of them.",
    "Opening" to "From opening Memos until your first page is there.",
    "Saving" to "From saving or changing a memo until the board has it.",
    "Searching" to "From the last letter until the matches are there.",
    "Problems" to "Times a save, an opening, a backup or something else failed. Only the kind is kept.",
)

private fun says(ms: Double?, seconds: Boolean): Pair<String, String> = when {
    ms == null -> "–" to ""
    ms >= if (seconds) 95 else 1000 -> NumberFormat.getNumberInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 }.format(ms / 1000) to "s"
    ms >= 100 -> "${(ms / 10).roundToLong() * 10}" to "ms"
    else -> "${maxOf(1, ms.roundToLong())}" to "ms"
}

private val huge = TextStyle(fontSize = 52.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.04).em)
private val yellow = Color(0xFFFFC21A)
private val onYellow = Color(0xFF3A2A00)

/** How somebody uses Memos. Off until they say yes, and only for their own eyes. */
@Composable
fun AnalyticsScreen(model: MemosModel, onBack: () -> Unit) {
    val (consent, days) = model.numbers.collectAsState().value
    Box(Modifier.fillMaxSize()) {
        if (!consent.on && days.isEmpty()) Before(onBack) { model.counting.turn(true) } else Numbers(model, onBack)
        // The clock stays readable on the same yellow while the page moves below it.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(yellow))
    }
}

@Composable
private fun Title(onBack: () -> Unit) {
    RoundButton(Symbols.ArrowLeft, "Back to Settings", onBack, Modifier.padding(top = 10.dp).offset(x = (-12).dp), size = 24, tint = onYellow)
    Text("Analytics", Modifier.padding(start = 2.dp, top = 8.dp).semantics { heading() }, style = Type.page, color = onYellow)
}

@Composable
private fun Before(onBack: () -> Unit, onStart: () -> Unit) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
    Column(Modifier.fillMaxWidth().background(yellow).statusBarsPadding().padding(horizontal = 22.dp)) {
        Title(onBack)
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 76.dp).height(120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            val papers = listOf(Paper.Lavender, Paper.Green, Paper.Neutral, Paper.Sky, Paper.Rose).map { light.paper(it) } + Color(0xFF3A2A00) + Color.White
            for ((i, height) in listOf(34, 62, 46, 88, 70, 120, 98).withIndex()) Box(Modifier.weight(1f).height(height.dp).background(papers[i], RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)))
        }
    }
    Column(Modifier.padding(horizontal = 26.dp).padding(top = 26.dp, bottom = 150.dp)) {
        Text("See how you use Memos", Modifier.semantics { heading() }, style = Type.title)
        Text("It is off, and nothing is counted until you turn it on.", Modifier.padding(top = 8.dp, bottom = 12.dp), style = Type.help.copy(fontSize = 16.sp, lineHeight = 23.sp), color = colors.soft)
        Point(Symbols.Check, "Memos, lists, searches and ticks for each day", colors.mark)
        Point(Symbols.Check, "How quick Memos opens and saves", colors.mark)
        Point(Symbols.Close, "Never your words, labels or the time of day", colors.soft)
        Point(Symbols.Close, "Never sent to anybody else", colors.soft)
        YellowButton("Start counting", onStart, Modifier.padding(top = 20.dp), height = 52)
    }
}

@Composable
private fun Point(symbol: ImageVector, text: String, tint: Color) = Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
    Symbol(symbol, 20, tint, Modifier.padding(top = 1.dp))
    Text(text, style = Type.row.copy(fontWeight = FontWeight.Normal))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(model: MemosModel, onBack: () -> Unit) {
    val (consent, days) = model.numbers.collectAsState().value
    var period by rememberSaveable { mutableStateOf(Period.Month) }
    var at by remember(period) { mutableIntStateOf(-1) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var explained by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val all = remember(days, period, today) { summarize(days, period, today) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { to -> if (to != null) model.saveNumbers(to) }
    val begun = consent.since?.let(full::format)
    val written = all.counts.getValue(Feature.Memos)
    val span = consent.since?.takeIf { it > all.from }?.let { "since ${full.format(it)}" } ?: period.words

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(yellow).statusBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 20.dp)) {
            Title(onBack)
            Row(Modifier.padding(top = 14.dp).background(Color(0x1F3A2A00), CircleShape).padding(4.dp).selectableGroup()) {
                for (one in Period.entries) Box(
                    Modifier.clip(CircleShape).background(if (one == period) Color(0xFFFFF7DF) else Color.Transparent).selectable(one == period, role = Role.RadioButton) { period = one }.heightIn(min = 40.dp).padding(horizontal = 17.dp), contentAlignment = Alignment.Center,
                ) { Text(one.label, style = Type.section, color = onYellow) }
            }
            val bar = all.bars.getOrNull(at)
            val count = bar?.count ?: written
            Row(Modifier.padding(start = 2.dp, top = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(number(count), style = huge, color = onYellow, maxLines = 1, softWrap = false)
                Column(Modifier.padding(bottom = 5.dp)) {
                    Text(if (count == 1L) "memo written" else "memos written", style = Type.section, color = onYellow)
                    Text(bar?.let(::named) ?: span, style = Type.section.copy(fontWeight = FontWeight.Medium), color = onYellow)
                }
            }
            Columns(all.bars, at, "${number(written)} ${if (written == 1L) "memo" else "memos"} written $span, by ${if (period == Period.Year) "week" else "day"}. " + (all.bars.maxByOrNull { it.count }?.takeIf { it.count > 0 }?.let { "Most: ${it.count}, ${named(it)}." } ?: "")) { at = if (it == at) -1 else it }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for (text in listOf(short.format(all.from), short.format(all.bars[(all.bars.size - 1) / 2].from), if (period == Period.Year) "This week" else "Today")) Text(text, style = Type.small.copy(fontWeight = FontWeight.Medium), color = onYellow)
            }
        }
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 150.dp)) {
            Head("What you use")
            val ranked = uses.map { (one, name) -> name to all.counts.getValue(one) }.sortedByDescending { it.second }
            val most = maxOf(1L, ranked.first().second)
            for ((name, used) in ranked) Column(Modifier.padding(bottom = 12.dp).semantics(mergeDescendants = true) { }) {
                Row(Modifier.fillMaxWidth()) { Text(name, Modifier.weight(1f), style = Type.tile.copy(fontSize = 15.5.sp)); Text(number(used), style = Type.tileTitle) }
                Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(7.dp).background(colors.tonal, CircleShape)) { if (used > 0) Box(Modifier.fillMaxWidth(maxOf(.02f, used.toFloat() / most)).fillMaxHeight().background(colors.mark, CircleShape)) }
            }
            Head("How Memos is doing")
            val values = listOf("Opening" to Speed.Opening, "Saving" to Speed.Saving, "Searching" to Speed.Searching).map { (name, speed) -> says(all.typical[speed], speed == Speed.Opening).let { (value, unit) -> Triple(name, value, unit) } } + Triple("Problems", number(all.troubles.values.sum()), "")
            // Four in a row, or two and two with large letters.
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for (some in values.chunked(if (LocalDensity.current.fontScale > 1.2f) 2 else 4)) Row(Modifier.fillMaxWidth()) { for ((name, value, unit) in some) Value(name, value, unit, Modifier.weight(1f)) }
            }
            if (all.troubles.isNotEmpty()) Text("Problems: " + all.troubles.entries.joinToString(", ") { "${number(it.value)} ${troubles[it.key]}" } + ".", Modifier.padding(top = 10.dp), style = Type.help, color = colors.soft)
            Text("Typical times: half were quicker, half were slower.", Modifier.padding(top = 10.dp), style = Type.help, color = colors.soft)
            Row(
                Modifier.padding(top = 6.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { explained = !explained }.semantics { stateDescription = if (explained) "Open" else "Closed" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) { Text("What each number means", style = Type.section, color = colors.mark); Symbol(if (explained) Symbols.ChevronUp else Symbols.ChevronDown, 18, colors.mark) }
            if (explained) for ((name, meaning) in meanings) Column(Modifier.padding(vertical = 6.dp)) { Text(name, style = Type.section); Text(meaning, style = Type.help, color = colors.soft) }
            Spacer(Modifier.height(10.dp))
            SwitchRow("Count how I use Memos", if (consent.on) "Since $begun" else "Off. The numbers so far are still here.", consent.on) { model.counting.turn(it) }
            FlowRow(Modifier.padding(top = 8.dp)) {
                if (days.isNotEmpty()) { QuietButton("Save as a file", { save.launch("memos-analytics-$today.csv") }, color = colors.mark); QuietButton("Delete the numbers", { asking = true }, color = colors.danger) }
            }
            Text("Kept on this phone for one year, never sent, and not part of your backups.", Modifier.padding(top = 6.dp), style = Type.help, color = colors.soft)
        }
    }
    if (asking) Sheet({ asking = false }) {
        Text("Delete these numbers?", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        Text("Everything counted since ${begun ?: "the start"} is removed. Your memos stay. This cannot be undone." + if (consent.on) " Counting stays on and starts again from zero." else "", Modifier.padding(top = 8.dp, bottom = 18.dp), style = Type.help, color = colors.soft)
        Row(Modifier.align(Alignment.End)) {
            QuietButton("Keep them", { asking = false })
            QuietButton("Delete", { asking = false; model.counting.delete(); model.tell("Numbers deleted") }, color = colors.danger)
        }
    }
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(top = 22.dp, bottom = 14.dp).semantics { heading() }, style = Type.thought)

@Composable
private fun Value(name: String, value: String, unit: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) { }) {
    Text(name, style = Type.help.copy(fontSize = 13.5.sp), color = colors.soft)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, Modifier.alignByBaseline(), style = Type.thought.copy(fontSize = 23.sp, lineHeight = 28.sp), maxLines = 1)
        if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline(), style = Type.section.copy(fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

/** One column for each day or week. A tap or a finger that moves along shows its number above. */
@Composable
private fun Columns(bars: List<Bar>, at: Int, label: String, onPoint: (Int) -> Unit) {
    val most = maxOf(1L, bars.maxOf { it.count })
    var last by remember(bars) { mutableIntStateOf(-1) }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(92.dp).semantics { contentDescription = label }
                .pointerInput(bars) { detectTapGestures { onPoint((it.x / size.width * bars.size).toInt().coerceIn(bars.indices)) } }
                .pointerInput(bars) {
                    detectHorizontalDragGestures(onDragStart = { last = -1 }) { change, _ ->
                        val one = (change.position.x / size.width * bars.size).toInt().coerceIn(bars.indices)
                        if (one != last) { last = one; onPoint(one) }
                        change.consume()
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(if (bars.size > 40) 1.5.dp else if (bars.size > 10) 3.dp else 8.dp), verticalAlignment = Alignment.Bottom,
        ) {
            for ((i, bar) in bars.withIndex()) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                if (i == at) Box(Modifier.fillMaxSize().background(Color(0x263A2A00), RoundedCornerShape(4.dp)))
                if (bar.count > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(maxOf(.05f, bar.count.toFloat() / most * .96f)).background(onYellow, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(Color(0x593A2A00)))
    }
}
