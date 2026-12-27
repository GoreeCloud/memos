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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.MAX_LABELS
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.allLabels
import com.goreecloud.memos.core.cleanLabel
import com.goreecloud.memos.core.planLabel
import com.goreecloud.memos.count

/** The colors that somebody gave to labels. A label that is not in here is plain. */
val LocalLabelColors = compositionLocalOf<Map<String, Paper>> { emptyMap() }

/** What a label is painted with. On a memo, a plain label takes a shade of its paper. */
@Composable
fun labelTint(name: String, plain: Color? = null): Color {
    val color = LocalLabelColors.current[name] ?: Paper.Neutral
    return if (color == Paper.Neutral && plain != null) plain else colors.tint(color)
}

/** Which labels a memo has, a line for a new one, and the color of each. A change counts at once. */
@Composable
fun LabelSheet(start: List<String>, board: Board, onChange: (List<String>) -> Unit, onColor: (String, Paper) -> Unit, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(start) }
    var typed by rememberSaveable { mutableStateOf("") }
    var painting by rememberSaveable { mutableStateOf<String?>(null) }
    val known = remember(board.memos, chosen) { (board.memos.flatMap { it.labels } + chosen).distinct().sortedBy { it.lowercase() } }
    val name = cleanLabel(typed)
    fun set(next: List<String>) { if (next.size <= MAX_LABELS) { chosen = next; onChange(next) } }
    fun add() {
        if (name.isEmpty()) return
        // The same word in other letters is the label that already exists.
        val label = known.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
        if (label !in chosen) set(chosen + label)
        typed = ""
    }
    Sheet(onClose) {
        Text("Labels", Modifier.padding(bottom = 12.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).background(colors.tonal, CircleShape).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            LineField(typed, { typed = it }, "Find or add a label", Modifier.weight(1f), capitals = true, onAction = ::add)
            RoundButton(Symbols.Plus, "Add this label", ::add, enabled = name.isNotEmpty())
        }
        LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 420.dp)) {
            items(known.filter { name.isEmpty() || it.contains(name, ignoreCase = true) }, key = { it }) { label ->
                val on = label in chosen
                val color = LocalLabelColors.current[label] ?: Paper.Neutral
                Column(Modifier.animateItem()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Checkbox) { set(if (it) chosen + label else chosen - label) }, verticalAlignment = Alignment.CenterVertically) {
                            Tick(on, 22)
                            Text(label, Modifier.padding(start = 14.dp), style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { painting = if (painting == label) null else label }.semantics { contentDescription = "Color of $label"; stateDescription = color.label },
                            contentAlignment = Alignment.CenterEnd,
                        ) { Dot(color) }
                    }
                    if (painting == label) Box(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(colors.tonal, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) { Papers(color, { onColor(label, it) }, labels = true) }
                }
            }
        }
    }
}

@Composable
private fun Dot(color: Paper) = Box(Modifier.size(30.dp).background(colors.tint(color), CircleShape).border(1.dp, colors.outline, CircleShape))

/** Settings, Labels: every label with its color. A tap opens the sheet to change it. */
@Composable
fun LabelsPage(model: MemosModel, board: Board, onShow: (String) -> Unit) {
    val all = remember(board.memos) { allLabels(board.memos) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    if (all.isEmpty()) Text("You have no labels yet. Hold a memo and choose Labels to make the first one.", Modifier.padding(top = 6.dp), style = Type.help, color = colors.soft)
    for ((name, memos) in all) SettingRow(name, count(memos), Modifier.clickable(role = Role.Button) { open = name }, lead = { Dot(LocalLabelColors.current[name] ?: Paper.Neutral) }) { Symbol(Symbols.ChevronRight, 20, colors.soft) }
    open?.let { name -> if (all.any { it.first == name }) LabelEditor(name, model, board, { open = null; onShow(name) }) { open = null } else open = null }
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
    Papers(color, { model.colorLabel(name, it) }, Modifier.padding(top = 20.dp, bottom = 10.dp), labels = true)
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
