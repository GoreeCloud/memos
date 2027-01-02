package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Todo
import com.goreecloud.memos.core.firstItems
import com.goreecloud.memos.core.labelCounts
import com.goreecloud.memos.core.openItems
import com.goreecloud.memos.core.plainNames
import com.goreecloud.memos.core.recentMemos

private const val FEW = 4
private const val MANY = 60

/** The first page: what is still to do, what was not finished, and the way to everything else. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(model: MemosModel, board: Board, onBoard: (label: String?) -> Unit) {
    // What was ticked here stays in sight, crossed out, until this page is left. A slip can be taken back with a second tap.
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    var all by rememberSaveable { mutableStateOf(false) }
    val titleOf = { id: String -> board.byId[id]?.takeIf { it.status != Status.Trashed }?.name }
    val active = remember(board.memos) { board.memos.filter { it.status == Status.Active } }
    val open = remember(active, ticked) { openItems(active, ticked) }
    val left = open.count { !it.item.done }
    val recent = remember(active, board.drafts) { recentMemos(active, board.drafts, 8) }
    val labels = remember(active) { labelCounts(active) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = 150.dp)) {
        Text("Dashboard", Modifier.padding(start = 6.dp, top = 38.dp, bottom = 12.dp).semantics { heading() }, style = Type.page)
        if (!board.ready) return@Column
        if (board.broken) return@Column Empty("Your memos could not be opened", "Nothing was deleted. Close Memos and open it again.", "Try again") { model.read() }
        if (active.isEmpty() && board.drafts.isEmpty()) return@Column Empty("Nothing here yet", "Write down the first thing on your mind.", "Write a memo", writing = true) { model.write() }

        // Four in a row. With large letters two and two, so that no word breaks.
        val large = LocalDensity.current.fontScale > 1.2f
        val numbers = listOf<@Composable RowScope.() -> Unit>(
            { Number(active.size, if (active.size == 1) "memo" else "memos", "Show all memos", Modifier.weight(1f)) { onBoard(null) } },
            { Number(active.count { it.pinned }, "pinned", "Show pinned memos", Modifier.weight(1f)) { model.choose { it.copy(pinsFolded = false) }; onBoard(null) } },
            { Number(left, if (left == 1) "thing to do" else "things to do", "Show everything to do", Modifier.weight(if (large) 1f else 1.24f)) { all = true } },
            { Number(board.drafts.size, "unfinished", "Show unfinished memos", Modifier.weight(if (large) 1f else 1.1f)) { onBoard(null) } },
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(colors.brand).padding(horizontal = 6.dp, vertical = 5.dp)) {
            for (some in numbers.chunked(if (large) 2 else 4)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) { for (one in some) one() }
        }

        if (open.isNotEmpty()) {
            Head("Still to do")
            val shown = if (all) open.take(MANY) else firstItems(open, FEW)
            Column(Modifier.fillMaxWidth().shadow(if (colors.dark) 0.dp else 3.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x5023200F), spotColor = Color(0x5023200F)).clip(RoundedCornerShape(24.dp)).background(colors.surface).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)) {
                for (todo in shown) ToDo(todo, titleOf, onOpen = { model.edit(todo.memo) }) { on ->
                    val key = "${todo.memo.id}/${todo.item.id}"
                    ticked = if (on) ticked + key else ticked - key
                    model.tick(todo.memo, todo.item.id)
                }
                if (open.size > shown.size && !all) QuietButton("Show ${open.size - shown.size} more", { all = true }, Modifier.offset(x = 16.dp), color = colors.mark)
                else if (open.size > shown.size) Text("${open.size - shown.size} more are in your lists.", Modifier.padding(start = 34.dp, top = 8.dp, bottom = 10.dp), style = Type.help, color = colors.soft)
                else if (all && open.size > FEW) QuietButton("Show fewer", { all = false }, Modifier.offset(x = 16.dp), color = colors.mark)
            }
        }

        if (board.drafts.isNotEmpty() || recent.isNotEmpty()) {
            Head("Carry on writing")
            Row(Modifier.fillMaxWidth().edgeToEdge(16).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 3.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val clock = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
                for (kept in board.drafts.take(6)) Card(kept.draft, "Unfinished", titleOf) { model.resume(kept) }
                for (memo in recent) Card(memo.draft, shortDate(memo.updatedAt, clock), titleOf) { model.edit(memo) }
            }
        }

        if (labels.isNotEmpty()) {
            Head("Labels")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((name, count) in labels) Chip(name, onClick = { onBoard(name) }, count = count, background = labelTint(name), countColor = colors.text)
            }
        }
    }
}

/** Lets a row reach the edges of the screen, past the margin of the page. */
private fun Modifier.edgeToEdge(margin: Int) = layout { measurable, limits ->
    val more = margin.dp.roundToPx() * 2
    val placed = measurable.measure(limits.offset(horizontal = more))
    layout(placed.width - more, placed.height) { placed.place(-more / 2, 0) }
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(start = 6.dp, top = 24.dp, bottom = 10.dp).semantics { heading() }, style = Type.tileTitle)

@Composable
private fun Number(number: Int, words: String, action: String, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.fillMaxHeight().clip(RoundedCornerShape(21.dp)).clickable(onClickLabel = action, role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "$number $words" }.padding(horizontal = 10.dp, vertical = 12.dp),
) {
    Text("$number", style = Type.page, color = colors.onBrand, maxLines = 1, softWrap = false)
    Text(words, style = Type.small.copy(fontWeight = FontWeight.Medium, fontSize = Type.small.fontSize * 1.06f), color = colors.onBrand)
}

@Composable
private fun ToDo(todo: Todo, titleOf: (String) -> String?, onOpen: () -> Unit, onTick: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val done = todo.item.done
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).toggleable(done, role = Role.Checkbox, onValueChange = onTick), verticalAlignment = Alignment.CenterVertically) {
        Tick(done, 21)
        Text(plainNames(todo.item.text, titleOf), Modifier.padding(start = 13.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), style = Type.row.copy(fontWeight = FontWeight.Normal), color = if (done) colors.soft else colors.text, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    // The name of the list leads to the list.
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Open this list", role = Role.Button, onClick = onOpen).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        val plain = todo.memo.color.shown == Paper.Neutral
        Text(todo.memo.name, Modifier.widthIn(max = 120.dp).background(if (plain) colors.tonal else colors.paper(todo.memo.color), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp), style = Type.small.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Card(draft: Draft, time: String, titleOf: (String) -> String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val words = plainNames(listOf(draft.body.trim(), draft.items.filter { !it.done && it.text.isNotBlank() }.joinToString(", ") { it.text.trim() }).filter { it.isNotEmpty() }.joinToString("\n"), titleOf).replace(Regex("""(?m)^#{1,3}\s+|\*\*|~~"""), "")
    Column(
        Modifier.width(176.dp).fillMaxHeight().heightIn(min = 118.dp).shadow(if (colors.dark) 0.dp else 3.dp, shape, ambientColor = Color(0x5023200F), spotColor = Color(0x5023200F)).clip(shape).background(colors.paper(draft.color)).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
    ) {
        if (draft.title.isNotBlank()) Text(draft.title.trim(), Modifier.padding(bottom = 3.dp), style = Type.tileTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (words.isNotBlank()) Text(words, style = Type.tile, maxLines = if (draft.title.isBlank()) 3 else 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
        Text(time, style = Type.small, color = colors.soft)
    }
}
