package com.goreecloud.memos.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.MAX_LABELS
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.cleanLabel
import com.goreecloud.memos.core.itemsToLines
import com.goreecloud.memos.core.plainNames

/** A memo as text for other apps. Links show the names of memos, never their codes. */
fun plainText(draft: Draft, titleOf: (String) -> String?) =
    plainNames(listOf(draft.title, draft.body.trimEnd(), itemsToLines(draft.items)).filter { it.isNotBlank() }.joinToString("\n\n"), titleOf)

fun copyText(context: Context, text: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Memo", text))
fun shareText(context: Context, text: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

@Composable
fun MemoMenu(memo: Memo, model: MemosModel, board: Board, onSelect: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var labels by rememberSaveable { mutableStateOf(false) }
    val text = { plainText(memo.draft) { board.byId[it]?.name } }
    if (labels) return LabelSheet(memo.labels, board, { model.label(memo, it) }, onClose)
    fun then(action: () -> Unit) = { onClose(); action() }

    Sheet(onClose) {
        Row(Modifier.padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(colors.paper(memo.color), RoundedCornerShape(12.dp)).border(1.dp, colors.outline, RoundedCornerShape(12.dp)))
            Spacer(Modifier.width(13.dp))
            Column {
                Text(memo.name, Modifier.semantics { heading() }, style = Type.thought, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (memo.items.isNotEmpty()) Text("${memo.done} of ${memo.items.size} done", style = Type.small, color = colors.soft)
            }
        }
        if (memo.status == Status.Active) Papers(memo.color, { model.paint(memo, it) })
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (memo.status == Status.Active) Quick(if (memo.pinned) Symbols.Pinned else Symbols.Pin, if (memo.pinned) "Unpin" else "Pin", then { model.pin(memo) })
            else Quick(Symbols.Restore, "Restore", then { model.move(listOf(memo), Status.Active) })
            Quick(Symbols.Copy, "Copy text", then { copyText(context, text()) })
            Quick(Symbols.Share, "Share", then { shareText(context, text()) })
            Quick(Symbols.Select, "Select", then(onSelect))
        }
        if (memo.status == Status.Active) {
            SheetRow(Symbols.Tag, "Labels", { labels = true }, memo.labels.joinToString(", ").ifEmpty { "None" })
            SheetRow(Symbols.Archive, "Archive", then { model.move(listOf(memo), Status.Archived) })
        }
        if (memo.status == Status.Trashed) DeleteForGood { onClose(); model.deleteForGood(listOf(memo)) }
        else SheetRow(Symbols.Trash, "Move to trash", then { model.move(listOf(memo), Status.Trashed) }, danger = true)
    }
}

@Composable
private fun DeleteForGood(onDelete: () -> Unit) {
    var sure by rememberSaveable { mutableStateOf(false) }
    SheetRow(Symbols.Trash, if (sure) "Tap again. It cannot be brought back." else "Delete for good", { if (sure) onDelete() else sure = true }, danger = true)
}

@Composable
private fun Quick(symbol: ImageVector, label: String, onClick: () -> Unit) = Column(
    Modifier.width(82.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
) {
    Box(Modifier.size(64.dp, 50.dp).background(colors.tonal, CircleShape), contentAlignment = Alignment.Center) { Symbol(symbol, 23) }
    Text(label, style = Type.small.copy(fontWeight = FontWeight.Medium, fontSize = Type.small.fontSize * 1.06f), maxLines = 1)
}

/** Which labels a memo has, and a line for a new one. A change counts at once. */
@Composable
fun LabelSheet(start: List<String>, board: Board, onChange: (List<String>) -> Unit, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(start) }
    var typed by rememberSaveable { mutableStateOf("") }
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
            BasicTextField(
                typed, { typed = it.take(100) }, Modifier.weight(1f).semantics { contentDescription = "New label" }, textStyle = Type.row.copy(color = colors.text, fontWeight = FontWeight.Normal), singleLine = true, cursorBrush = SolidColor(colors.mark),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
                decorationBox = { field -> Box { if (typed.isEmpty()) Text("New label", style = Type.row.copy(fontWeight = FontWeight.Normal), color = colors.soft); field() } },
            )
            RoundButton(Symbols.Plus, "Add this label", ::add, enabled = name.isNotEmpty())
        }
        LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 380.dp)) {
            items(known.filter { name.isEmpty() || it.contains(name, ignoreCase = true) }, key = { it }) { label ->
                val on = label in chosen
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Checkbox) { set(if (it) chosen + label else chosen - label) }, verticalAlignment = Alignment.CenterVertically) {
                    Tick(on, 22)
                    Text(label, Modifier.padding(start = 14.dp), style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun PaperSheet(chosen: Paper, onChoose: (Paper) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    Text("Color", Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Papers(chosen, onChoose, Modifier.padding(bottom = 12.dp))
}
