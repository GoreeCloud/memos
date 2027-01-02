package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.allLabels
import com.goreecloud.memos.core.cleanLabel
import com.goreecloud.memos.core.planLabel
import com.goreecloud.memos.core.sharedLabels
import com.goreecloud.memos.core.withLabel
import com.goreecloud.memos.count

/** The colors that somebody gave to labels. A label that is not in here is plain. */
val LocalLabelColors = compositionLocalOf<Map<String, Paper>> { emptyMap() }

/** What a label is painted with. On a memo, a plain label takes a shade of its paper. */
@Composable
fun labelTint(name: String, plain: Color? = null): Color {
    val color = LocalLabelColors.current[name] ?: Paper.Neutral
    return if (color.shown == Paper.Neutral && plain != null) plain else colors.tint(color)
}

/** Which labels a memo has, a line for a new one, and the color of each. A change counts at once. */
@Composable
fun LabelSheet(start: List<String>, board: Board, onChange: (List<String>) -> Unit, onColor: (String, Paper) -> Unit, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(start) }
    val known = remember(board.memos, board.labelColors, chosen) { (board.memos.flatMap { it.labels } + board.labelColors.keys + chosen).distinct().sortedBy { it.lowercase() } }
    Sheet(onClose) {
        LabelList("Labels", known, { ToggleableState(it in chosen) }, { null }, onColor) { label, on ->
            val next = withLabel(chosen, label, on)
            if (next != chosen) { chosen = next; onChange(next) }
        }
    }
}

/** The same for several memos. A line in the box says that only some of them have a label. */
@Composable
fun LabelsForMany(memos: List<Memo>, board: Board, onLabel: (String, Boolean) -> Unit, onColor: (String, Paper) -> Unit, onDone: () -> Unit) {
    val shared = remember(memos) { sharedLabels(memos) }
    val known = remember(board.memos, board.labelColors) { (board.memos.flatMap { it.labels } + board.labelColors.keys).distinct().sortedBy { it.lowercase() } }
    fun state(label: String) = when (shared[label] ?: 0) { 0 -> ToggleableState.Off; memos.size -> ToggleableState.On; else -> ToggleableState.Indeterminate }
    Sheet(onDone) {
        LabelList("Labels for ${count(memos.size)}", known, ::state, { label ->
            when (state(label)) {
                ToggleableState.Off -> null
                ToggleableState.On -> if (memos.size == 1) null else "All ${memos.size} memos"
                ToggleableState.Indeterminate -> "${shared[label]} of ${memos.size} memos"
            }
        }, onColor, onLabel)
        YellowButton("Done", onDone, Modifier.align(Alignment.End).padding(top = 12.dp), height = 48)
    }
}

/** A tap on a label that only some have gives it to all of them. */
@Composable
private fun ColumnScope.LabelList(title: String, known: List<String>, state: (String) -> ToggleableState, note: (String) -> String?, onColor: (String, Paper) -> Unit, onLabel: (String, Boolean) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var painting by rememberSaveable { mutableStateOf<String?>(null) }
    val name = cleanLabel(typed)
    fun add() {
        if (name.isEmpty()) return
        // The same word in other letters is the label that already exists.
        onLabel(known.firstOrNull { it.equals(name, ignoreCase = true) } ?: name, true)
        typed = ""
    }
    Text(title, Modifier.padding(bottom = 12.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).background(colors.tonal, CircleShape).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        LineField(typed, { typed = it }, "Find or add a label", Modifier.weight(1f), capitals = true, onAction = ::add)
        RoundButton(Symbols.Plus, "Add this label", ::add, enabled = name.isNotEmpty())
    }
    LazyColumn(Modifier.padding(top = 8.dp).weight(1f, fill = false).heightIn(max = 420.dp)) {
        items(known.filter { name.isEmpty() || it.contains(name, ignoreCase = true) }, key = { it }) { label ->
            val has = state(label)
            val color = LocalLabelColors.current[label] ?: Paper.Neutral
            Column(Modifier.animateItem()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp)).triStateToggleable(has, role = Role.Checkbox) { onLabel(label, has != ToggleableState.On) }, verticalAlignment = Alignment.CenterVertically) {
                        Tick(has == ToggleableState.On, 22, some = has == ToggleableState.Indeterminate)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(label, style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            note(label)?.let { Text(it, style = Type.small, color = colors.soft) }
                        }
                    }
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { painting = if (painting == label) null else label }.semantics { contentDescription = "Color of $label"; stateDescription = color.label },
                        contentAlignment = Alignment.CenterEnd,
                    ) { Dot(color) }
                }
                if (painting == label) Box(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(colors.tonal, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) { Papers(color, { onColor(label, it) }, labels = true) { LabelSample(label, colors.tint(color)) } }
            }
        }
    }
}

@Composable
private fun Dot(color: Paper) = Box(Modifier.size(30.dp).background(colors.tint(color), CircleShape).border(1.dp, colors.outline, CircleShape))

/** Every label with its color, and what is in it. A tap shows its memos, the dots change it. */
@Composable
fun LabelsScreen(model: MemosModel, board: Board, onShow: (String) -> Unit) {
    val used = remember(board.memos) { allLabels(board.memos).toMap() }
    val all = remember(used, board.labelColors) { (used.keys + board.labelColors.keys).distinct().sortedBy { it.lowercase() } }
    val names = remember(board.memos) { board.memos.filter { it.status == Status.Active }.flatMap { memo -> memo.labels.map { it to memo.name } }.groupBy({ it.first }, { it.second }) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var making by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 22.dp).padding(bottom = 150.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 32.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Labels", Modifier.weight(1f).semantics { heading() }, style = Type.page)
            Row(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(colors.tonal).clickable(role = Role.Button) { making = true }.padding(start = 13.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Symbol(Symbols.Plus, 20)
                Text("New label", style = Type.section)
            }
        }
        if (board.ready && all.isEmpty()) Empty("No labels yet", "A label keeps memos together that belong together. A memo can have several.", "Make the first one") { making = true }
        for (name in all) Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 82.dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Show these memos", role = Role.Button) { onShow(name) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Row(Modifier.clip(CircleShape).background(labelTint(name)).padding(horizontal = 15.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f, fill = false), style = Type.row.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${names[name]?.size ?: 0}", style = Type.row)
                    }
                    val inside = names[name].orEmpty()
                    Text(if (inside.isNotEmpty()) inside.take(5).joinToString(", ") else if ((used[name] ?: 0) > 0) "Only in the archive" else "No memo has it yet", Modifier.padding(top = 7.dp), style = Type.help, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                RoundButton(Symbols.More, "Change $name", { open = name })
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        }
    }
    open?.let { name -> if (name in all) LabelEditor(name, model, board, { open = null; onShow(name) }) { open = null } else open = null }
    if (making) NewLabel(all, onMake = { name, color -> model.colorLabel(name, color); making = false }) { making = false }
}

@Composable
private fun NewLabel(all: List<String>, onMake: (String, Paper) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    var typed by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(Paper.Neutral.id) }
    val name = cleanLabel(typed)
    val there = all.firstOrNull { it.equals(name, ignoreCase = true) }
    val paper = Paper.of(color) ?: Paper.Neutral
    fun make() { if (name.isNotEmpty() && there == null) onMake(name, paper) }
    Text("New label", Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Column(Modifier.fillMaxWidth().border(1.5.dp, colors.line, RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 11.dp)) {
        Text("Name", style = Type.small, color = colors.soft)
        LineField(typed, { typed = it }, "Name of the new label", Modifier.fillMaxWidth(), capitals = true, onAction = ::make)
    }
    if (there != null) Text("“$there” is there already.", Modifier.padding(top = 8.dp), style = Type.help, color = colors.danger)
    Papers(paper, { color = it.id }, Modifier.padding(top = 18.dp, bottom = 16.dp), labels = true) { LabelSample(name.ifEmpty { "New label" }, colors.tint(paper)) }
    YellowButton("Make this label", ::make, Modifier.align(Alignment.End), enabled = name.isNotEmpty() && there == null, height = 50)
}

@Composable
private fun LabelEditor(name: String, model: MemosModel, board: Board, onShow: () -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    var typed by rememberSaveable { mutableStateOf(name) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val color = LocalLabelColors.current[name] ?: Paper.Neutral
    val plan = remember(board.memos, typed) { planLabel(board.memos, name, typed) }
    val shown = remember(board.memos) { board.memos.count { it.status == Status.Active && name in it.labels } }
    if (removing) return@Sheet Remove(name, board.memos.count { name in it.labels }, { removing = false }) { model.changeLabel(name, null); onClose() }

    Text(cleanLabel(typed).ifEmpty { name }, Modifier.clip(CircleShape).background(colors.tint(color)).padding(horizontal = 18.dp, vertical = 8.dp).semantics { heading() }, style = Type.thought, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(16.dp))
    fun rename() { if (plan != null) { model.changeLabel(name, plan.to, plan.merges); onClose() } }
    Column(Modifier.fillMaxWidth().border(1.5.dp, colors.line, RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 11.dp)) {
        Text("Name", style = Type.small, color = colors.soft)
        LineField(typed, { typed = it }, "Name of this label", Modifier.fillMaxWidth(), capitals = true, onAction = ::rename)
    }
    if (plan != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (plan.merges) "“${plan.to}” is there already. Both become one label." else "Changes ${count(plan.memos)}.", Modifier.weight(1f).padding(end = 12.dp), style = Type.help, color = colors.soft)
        YellowButton(if (plan.merges) "Join them" else "Rename", ::rename, height = 48)
    }
    Papers(color, { model.colorLabel(name, it) }, Modifier.padding(top = 20.dp, bottom = 10.dp), labels = true) { LabelSample(name, colors.tint(color)) }
    if (shown > 0) SheetRow(Symbols.Memo, "See these memos", onShow, "$shown")
    SheetRow(Symbols.TagOff, "Remove this label", { removing = true }, danger = true)
}

@Composable
private fun ColumnScope.Remove(name: String, memos: Int, onKeep: () -> Unit, onRemove: () -> Unit) {
    Text("Remove the label “$name”?", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Text(if (memos == 1) "It is on 1 memo. The memo stays." else "It is on $memos memos. The memos stay.", Modifier.padding(top = 8.dp, bottom = 18.dp), style = Type.help, color = colors.soft)
    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        QuietButton("Keep it", onKeep)
        QuietButton("Remove", onRemove, color = colors.danger)
    }
}
