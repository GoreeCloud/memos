package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.Todo
import com.goreecloud.memos.core.firstItems
import com.goreecloud.memos.core.openItems
import com.goreecloud.memos.core.plainNames
import com.goreecloud.memos.core.recentMemos
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Look

private const val FEW = 5
private const val MANY = 60
private val huge = TextStyle(fontSize = 46.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.03).em)
private val middle = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)

/** The first page: the search, what is still to do, and what was not finished. */
@Composable
fun DashboardScreen(model: MemosModel, board: Board, choices: Choices, onSearch: (filters: Boolean) -> Unit, onPlace: (Place, pinned: Boolean) -> Unit) {
    // What was ticked here stays in sight, crossed out, until this page is left. A slip can be taken back with a second tap.
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    var all by rememberSaveable { mutableStateOf(false) }
    val titleOf = { id: String -> board.byId[id]?.takeIf { it.status != Status.Trashed }?.name }
    val active = remember(board.memos) { board.memos.filter { it.status == Status.Active } }
    val open = remember(active, ticked) { openItems(active, ticked) }
    val left = open.count { !it.item.done }
    val items = remember(active) { active.sumOf { memo -> memo.items.count { it.text.isNotBlank() } } }
    val recent = remember(active, board.drafts) { recentMemos(active, board.drafts, 8) }
    val spots = rememberSpots()
    val density = LocalDensity.current
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var head by remember { mutableIntStateOf(with(density) { (clock + 74.dp).roundToPx() }) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 150.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(colors.brand).padding(top = with(density) { head.toDp() }).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 26.dp)) {
                if (board.ready && !board.broken) {
                    // With large letters the three smaller numbers get a line of their own, so that no word breaks.
                    val large = density.fontScale > 1.2f
                    val first = @Composable { modifier: Modifier -> Number(left, if (left == 1) "thing to do" else "things to do", "Show everything to do", huge, modifier) { all = true } }
                    val others = @Composable {
                        Number(active.size, if (active.size == 1) "memo" else "memos", "Show all memos", middle, end = !large) { onPlace(Place.Memos, false) }
                        Number(active.count { it.pinned }, "pinned", "Show pinned memos", middle, end = !large) { onPlace(Place.Memos, true) }
                        Number(board.drafts.size, "unfinished", "Show unfinished memos", middle, end = !large) { onPlace(Place.Unfinished, false) }
                    }
                    if (large) { first(Modifier); Row(Modifier.padding(top = 6.dp)) { others() } } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) { first(Modifier.weight(1f)); others() }
                    if (items > 0) {
                        val share = (items - left).coerceIn(0, items).toFloat() / items
                        Box(Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.onBrand.copy(alpha = .18f)).semantics { contentDescription = "${items - left} of $items done"; progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f) }) {
                            Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(colors.onBrand, CircleShape))
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                when {
                    !board.ready -> Unit
                    board.broken -> Empty("Your memos could not be opened", "Nothing was deleted. Close Memos and open it again.", "Try again") { model.read() }
                    active.isEmpty() && board.drafts.isEmpty() -> Empty("Nothing here yet", "Write down the first thing on your mind.", "Write a memo", writing = true) { model.write() }
                    else -> {
                        if (open.isNotEmpty()) {
                            Head("Still to do")
                            val shown = if (all) open.take(MANY) else firstItems(open, FEW)
                            for ((_, some) in shown.groupBy { it.memo.id }) ToDos(some, titleOf, onOpen = { model.edit(some.first().memo) }) { todo, on ->
                                val key = "${todo.memo.id}/${todo.item.id}"
                                ticked = if (on) ticked + key else ticked - key
                                model.tick(todo.memo, todo.item.id)
                            }
                            if (open.size > shown.size && !all) QuietButton("Show ${open.size - shown.size} more", { all = true }, Modifier.offset(x = 40.dp), color = colors.mark)
                            else if (open.size > shown.size) Text("${open.size - shown.size} more are in your lists.", Modifier.padding(start = 58.dp, top = 8.dp, bottom = 10.dp), style = Type.help, color = colors.soft)
                            else if (all && open.size > FEW) QuietButton("Show fewer", { all = false }, Modifier.offset(x = 40.dp), color = colors.mark)
                        }
                        if (board.drafts.isNotEmpty() || recent.isNotEmpty()) {
                            Head("Carry on writing")
                            Row(Modifier.fillMaxWidth().edgeToEdge(16).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 3.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val day = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
                                for (kept in board.drafts.take(6)) Card(kept.draft, "Unfinished", titleOf) { model.resume(kept) }
                                for (memo in recent) Card(memo.draft, shortDate(memo.updatedAt, day), titleOf) { model.edit(memo) }
                            }
                        }
                    }
                }
            }
        }
        // It stays while the page moves below it. The yellow behind it keeps the clock readable.
        Box(Modifier.fillMaxWidth().onSizeChanged { head = it.height }.clip(RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)).background(colors.brand).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp)) {
            SearchFrame(false, Modifier.spot(spots, Tip.Search.name)) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { onSearch(false) }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Symbol(Symbols.Search, 22, colors.soft) }
                    Text("Search all memos", Modifier.padding(horizontal = 4.dp), style = Type.row.copy(fontWeight = FontWeight.Normal), color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                RoundButton(Symbols.Filter, "Search with filters", { onSearch(true) })
                RoundButton(if (colors.dark) Symbols.Sun else Symbols.Moon, if (colors.dark) "Use the light theme" else "Use the dark theme", colors.dark.let { dark -> { model.choose { it.copy(look = if (dark) Look.Light else Look.Dark) } } })
            }
        }
        val tip = Tip.Search.takeIf { board.ready && active.size >= 10 && model.guide.open(it, choices) }
        TipNote(tip, model.guide, tip?.let { spots[it.name] })
    }
}

/** Lets a row reach the edges of the screen, past the margin of the page. */
private fun Modifier.edgeToEdge(margin: Int) = layout { measurable, limits ->
    val more = margin.dp.roundToPx() * 2
    val placed = measurable.measure(limits.offset(horizontal = more))
    layout(placed.width - more, placed.height) { placed.place(-more / 2, 0) }
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(start = 8.dp, top = 24.dp, bottom = 10.dp).semantics { heading() }, style = Type.thought)

@Composable
private fun Number(number: Int, words: String, action: String, style: TextStyle, modifier: Modifier = Modifier, end: Boolean = false, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = action, role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "$number $words" }.padding(horizontal = 7.dp, vertical = 8.dp),
    horizontalAlignment = if (end) Alignment.End else Alignment.Start,
) {
    Text("$number", style = style, color = colors.onBrand, maxLines = 1, softWrap = false)
    Text(words, Modifier.padding(top = 3.dp), style = if (style == huge) Type.row.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold) else Type.small.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium), color = colors.onBrand, maxLines = 1, softWrap = false)
}

/** What is open in one memo, behind a line in its color. */
@Composable
private fun ToDos(some: List<Todo>, titleOf: (String) -> String?, onOpen: () -> Unit, onTick: (Todo, Boolean) -> Unit) = Row(Modifier.padding(start = 8.dp, bottom = 12.dp).height(IntrinsicSize.Min)) {
    val memo = some.first().memo
    Box(Modifier.padding(vertical = 6.dp).width(5.dp).fillMaxHeight().background(colors.tint(memo.color), CircleShape))
    Column(Modifier.padding(start = 4.dp)) {
        // The name leads to the memo.
        Text(memo.name, Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Open this memo", role = Role.Button, onClick = onOpen).heightIn(min = 32.dp).padding(horizontal = 7.dp, vertical = 6.dp), style = Type.section, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        for (todo in some) {
            val done = todo.item.done
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).toggleable(done, role = Role.Checkbox) { onTick(todo, it) }.padding(start = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Tick(done, 22)
                Text(plainNames(todo.item.text, titleOf), Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), style = Type.row.copy(fontWeight = FontWeight.Normal), color = if (done) colors.soft else colors.text, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Card(draft: Draft, time: String, titleOf: (String) -> String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val words = plainNames(listOf(draft.body.trim(), draft.items.filter { !it.done && it.text.isNotBlank() }.joinToString(", ") { it.text.trim() }).filter { it.isNotEmpty() }.joinToString("\n"), titleOf).replace(Regex("""(?m)^#{1,3}\s+|\*\*|~~"""), "")
    Column(
        Modifier.width(158.dp).fillMaxHeight().heightIn(min = 126.dp).shadow(if (colors.dark) 0.dp else 3.dp, shape, ambientColor = Color(0x5023200F), spotColor = Color(0x5023200F)).clip(shape).background(colors.paper(draft.color)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 14.dp),
    ) {
        if (draft.title.isNotBlank()) Text(draft.title.trim(), Modifier.padding(bottom = 3.dp), style = Type.tileTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (words.isNotBlank()) Text(words, style = Type.tile, maxLines = if (draft.title.isBlank()) 3 else 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
        Text(time, style = Type.small, color = colors.soft)
    }
}
