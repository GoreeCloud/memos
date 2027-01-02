package com.goreecloud.memos.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Category
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Slot
import com.goreecloud.memos.core.keepColumns
import com.goreecloud.memos.core.organize
import com.goreecloud.memos.core.usedColors
import com.goreecloud.memos.count
import com.goreecloud.memos.core.Feature
import com.goreecloud.memos.core.KeptDraft
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Speed
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.find
import com.goreecloud.memos.core.labelCounts
import com.goreecloud.memos.core.usedTips
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Columns
import com.goreecloud.memos.data.Look
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Place(val label: String, val symbol: ImageVector) {
    Dashboard("Dashboard", Symbols.Dashboard), Memos("Memos", Symbols.Memo), Labels("Labels", Symbols.Tag), Menu("Menu", Symbols.Menu),
    Search("Search", Symbols.Search), Unfinished("Unfinished", Symbols.Unfinished), Archive("Archive", Symbols.Archive), Trash("Trash", Symbols.Trash), Settings("Settings", Symbols.Settings), Analytics("Analytics", Symbols.Chart);

    /** Where the way back leads. */
    val parent get() = when (this) { Unfinished, Archive, Trash, Settings -> Menu; Analytics -> Settings; else -> Dashboard }
    val inBar: Place get() = when (this) { Dashboard, Memos, Labels, Menu -> this; else -> parent.inBar }
    val holdsMemos get() = this == Memos || this == Archive || this == Trash
    val status get() = when (this) { Archive -> Status.Archived; Trash -> Status.Trashed; else -> Status.Active }
}

private const val PINNED = "Pinned"

/** For a picture of a memo that nobody can tap. */
private fun still(board: Board) = TileActions({}, {}, {}, {}, { _, _ -> }, {}, { id -> board.byId[id]?.takeIf { it.status != Status.Trashed }?.name }, {}, {})

/** Where each memo stands while one of them is open. Without it, all memos below would look for new columns. */
private class Standing {
    val lanes = HashMap<String, Int>()
    val heights = HashMap<String, Int>()
    var held by mutableStateOf(false)
    var changed by mutableIntStateOf(0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardScreen(model: MemosModel, board: Board, choices: Choices, dark: Boolean, place: Place, label: String?, onLabel: (String?) -> Unit, page: @Composable () -> Unit, onPlace: (Place) -> Unit, notice: @Composable () -> Unit) {
    val landed by model.landing.collectAsState()
    // Only the board has a place for it to land on.
    LaunchedEffect(landed, place) { if (landed != null && place != Place.Memos) model.landed() }
    val landing = remember(landed, place) { landed?.takeIf { place == Place.Memos }?.let(::LandingState) }
    // Whoever goes on at once is not followed by a memo that still swings.
    DisposableEffect(landing) { onDispose { if (landing != null && model.landing.value === landing.landing) model.landed() } }
    var query by rememberSaveable(place) { mutableStateOf("") }
    var searching by rememberSaveable(place) { mutableStateOf(false) }
    var selection by rememberSaveable(place) { mutableStateOf<List<String>?>(null) }
    var category by rememberSaveable(place) { mutableStateOf(Category.All) }
    var color by rememberSaveable(place) { mutableStateOf<String?>(null) }
    var asking by rememberSaveable(place) { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf<String?>(null) }
    var labeling by rememberSaveable(place) { mutableStateOf(false) }
    var purging by rememberSaveable(place) { mutableStateOf(false) }
    var unfolded by rememberSaveable(place) { mutableStateOf<List<String>>(emptyList()) }
    var typedAt by remember { mutableLongStateOf(0L) }
    var counted by rememberSaveable(place) { mutableStateOf(false) }
    val typing = WindowInsets.isImeVisible
    val spots = rememberSpots()
    val chosen = selection?.mapNotNull { board.byId[it] }?.filter { it.status == place.status }
    // Memos can leave while they are selected, for example through a widget.
    LaunchedEffect(board.ready, chosen?.isEmpty()) { if (board.ready && chosen?.isEmpty() == true && !selection.isNullOrEmpty()) selection = null }
    val focus = LocalFocusManager.current

    fun choose(memo: Memo) { selection = (selection ?: emptyList()).let { if (memo.id in it) it - memo.id else it + memo.id }.ifEmpty { null } }
    fun leaveSearch() { searching = false; query = ""; focus.clearFocus() }
    BackHandler(place != Place.Dashboard) { onPlace(place.parent) }
    BackHandler(category != Category.All || color != null) { category = Category.All; color = null }
    BackHandler(label != null) { onLabel(null) }
    BackHandler(searching) { leaveSearch() }
    BackHandler(selection != null) { selection = null }

    val labels = remember(board.memos) { labelCounts(board.memos) }
    // A label that nobody uses any more would leave an empty board behind.
    LaunchedEffect(labels, board.ready) { if (label != null && board.ready && labels.none { it.first == label }) onLabel(null) }

    val onBoard = place == Place.Memos
    val paper = Paper.of(color)
    val shown = remember(board.memos, query, place, label, category, color, choices.memoOrder) { if (onBoard) organize(board.memos, choices.memoOrder, category, label = label, color = paper) else find(board.memos, query, place.status, label) }
    val filtered = onBoard && (label != null || category != Category.All || paper != null)

    Box(Modifier.fillMaxSize().background(colors.canvas)) {
        if (!place.holdsMemos) page() else Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (chosen != null) SelectionBar(
                chosen.size, onClose = { selection = null }, onAll = { selection = shown.map { it.id } },
            ) else if (onBoard) BoardTools(
                listOfNotNull(label, category.words.takeIf { category != Category.All }, paper?.label).joinToString(", ").ifEmpty { Category.All.words }, shown.size, filtered, paper != null, choices.columns,
                Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp), onOrganize = { asking = "organize" }, onAll = { onLabel(null); category = Category.All; color = null },
                onColumns = { model.choose { it.copy(columns = if (it.columns == Columns.Wide) Columns.Comfortable else Columns.Wide) } }, onColor = { asking = "color" }, onSelect = { selection = emptyList() },
            ) else SearchBar(query, searching, dark, place, Modifier, onQuery = { query = it; typedAt = System.nanoTime(); if (it.isBlank()) counted = false }, onStart = { searching = true }, onLeave = ::leaveSearch, onLook = { model.choose { it.copy(look = if (dark) Look.Light else Look.Dark) } })
            BoxWithConstraints(Modifier.weight(1f)) {
                val width = maxWidth
                val columns = when (choices.columns) {
                    Columns.Compact -> maxOf(3, (width / 190.dp).toInt())
                    Columns.Comfortable -> if (width < 560.dp) 2 else (width / 248.dp).toInt()
                    Columns.Wide -> maxOf(1, (width / 380.dp).toInt())
                }
                val grid = rememberLazyStaggeredGridState()
                // A new search begins at the top. Coming back from a memo, the board is where it was.
                val asked = listOf(query, label, searching, place, category, color, choices.memoOrder).toString()
                var answered by rememberSaveable(place) { mutableStateOf(asked) }
                LaunchedEffect(asked) { if (asked != answered) { grid.scrollToItem(0); answered = asked } }
                LaunchedEffect(shown, query) { if (typedAt > 0 && query.isNotBlank()) { withFrameNanos { }; model.counting.timed(Speed.Searching, (System.nanoTime() - typedAt) / 1e6) }; typedAt = 0 }
                // Typing and correcting is one search.
                LaunchedEffect(query.isBlank()) { if (query.isNotBlank() && !counted) { delay(1_000); counted = true; model.counting.counted(Feature.Searches) } }
                val standing = remember(place) { Standing() }
                val scope = rememberCoroutineScope()
                val ids = remember(shown) { shown.map { it.id } }
                LaunchedEffect(grid, ids, columns) {
                    standing.lanes.clear(); standing.heights.clear(); standing.held = false
                    snapshotFlow { grid.layoutInfo.visibleItemsInfo }.collect { seen ->
                        for (item in seen) {
                            val id = (item.key as? String)?.takeIf { item.contentType == "memo" } ?: continue
                            if (!standing.held || id !in standing.lanes) standing.lanes[id] = item.lane
                            if (standing.heights.put(id, item.size.height) != item.size.height && standing.held) standing.changed++
                        }
                    }
                }
                fun unfold(memo: Memo) {
                    standing.held = true
                    val closing = memo.id in unfolded
                    unfolded = if (closing) unfolded - memo.id else unfolded + memo.id
                    // A long memo that gets short again must not leave somebody further down the board.
                    val item = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == memo.id }
                    if (closing && item != null && item.offset.y < 0) scope.launch { grid.scrollToItem(item.index) }
                }
                val actions = remember(board, selection, unfolded) {
                    TileActions(
                        open = { memo -> if (selection == null) model.edit(memo, query.trim()) else choose(memo) },
                        // Holding a memo selects it right away.
                        hold = { memo -> focus.clearFocus(); choose(memo) },
                        menu = { memo -> if (selection == null) { focus.clearFocus(); menu = memo.id } },
                        pin = { memo -> if (!memo.pinned) model.guide.done(Tip.Pin); model.pin(memo) }, tick = model::tick, restore = { model.move(listOf(it), Status.Active) },
                        titleOf = { id -> board.byId[id]?.takeIf { it.status != Status.Trashed }?.name }, openById = { id -> board.byId[id]?.let { model.edit(it) } }, unfold = ::unfold,
                    )
                }
                // The tip about pins shows on the first memo that has room for it.
                val pinTip = onBoard && !filtered && model.guide.open(Tip.Pin, choices)
                val example by remember(shown, pinTip) { derivedStateOf { if (!pinTip) null else shown.firstOrNull { memo -> !memo.pinned && grid.layoutInfo.visibleItemsInfo.any { it.key == memo.id && it.offset.y >= 0 && it.offset.y + it.size.width / 3 < grid.layoutInfo.viewportEndOffset - grid.layoutInfo.afterContentPadding } }?.id } }
                LaunchedEffect(example) { if (example == null) { spots.remove(Tip.Pin.name); spots.remove("example") } }
                val tile = @Composable { memo: Memo, modifier: Modifier ->
                    val shownHere = memo.id == example
                    MemoTile(
                        memo, query.trim(), choices, selection != null, selection?.contains(memo.id) == true, actions,
                        (if (landing?.landing?.memo?.id == memo.id) modifier.lands(landing) else modifier).then(if (shownHere) Modifier.spot(spots, "example") else Modifier), if (shownHere) Modifier.spot(spots, Tip.Pin.name) else Modifier, memo.id in unfolded,
                    )
                }

                val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
                val pinned = if (place == Place.Memos) shown.takeWhile { it.pinned } else emptyList()
                val rest = shown.subList(pinned.size, shown.size)
                val order = @Composable { memos: List<Memo> -> remember(memos, standing.held, standing.changed, columns) { memos.map { it.id }.let { if (standing.held) keepColumns(it, standing.lanes, standing.heights, columns, gap) else it.map { id -> Slot(id) } } } }
                val pinnedOrder = order(pinned)
                val restOrder = order(rest)
                val byId = remember(shown) { shown.associateBy { it.id } }

                LazyVerticalStaggeredGrid(
                    StaggeredGridCells.Fixed(columns), Modifier.fillMaxSize().then(if (landing != null) Modifier.onGloballyPositioned { landing.window = it.boundsInRoot() } else Modifier), grid,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 150.dp), verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // The board holds on to its first row. Without this one, what arrives above the first memo would stay out of sight.
                    full("top") { Spacer(Modifier.height(1.dp)) }
                    if (choices.labelRow && place == Place.Memos && labels.isNotEmpty() && !searching) full("row") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("All", label == null, { onLabel(null) })
                            for ((name) in labels) Chip(name, label == name, { onLabel(name) }, background = labelTint(name), tinted = true)
                        }
                    }
                    // The board itself has no title, so that memos begin right below the search. A label and the other places say where you are.
                    if (!searching && !onBoard) full("title") {
                        Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundButton(Symbols.ArrowLeft, "Back to Menu", { onPlace(Place.Menu) }, Modifier.offset(x = (-8).dp), size = 24, tint = colors.text)
                            Text(place.label, Modifier.weight(1f).padding(start = 2.dp).semantics { heading() }, style = Type.page, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (place == Place.Trash && shown.isNotEmpty()) EmptyTrash(shown) { model.deleteForGood(shown) }
                        }
                    }
                    if (!board.ready) return@LazyVerticalStaggeredGrid
                    if (board.broken) {
                        full("broken") { Empty("Your memos could not be opened", "Nothing was deleted. Close Memos and open it again.", "Try again") { model.read() } }
                        return@LazyVerticalStaggeredGrid
                    }
                    fun memos(name: String, order: List<Slot>) = items(order, key = { it.id ?: "space-$name-${it.lane}" }, contentType = { if (it.id == null) "space" else "memo" }) { slot ->
                        val memo = byId[slot.id]
                        if (memo == null) Spacer(Modifier.height(with(LocalDensity.current) { slot.space.toDp() })) else tile(memo, Modifier.animateItem())
                    }
                    if (searching && shown.isNotEmpty()) full("found") { Section(if (query.isBlank()) "Memos" else if (shown.size == 1) "1 memo found" else "${shown.size} memos found") }
                    else if (pinned.isNotEmpty()) full("pinned") {
                        Row(
                            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { model.choose { it.copy(pinsFolded = !it.pinsFolded) } }.semantics { stateDescription = if (choices.pinsFolded) "Closed" else "Open" },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(PINNED, Modifier.padding(start = 2.dp), style = Type.section, color = colors.soft)
                            Text("${pinned.size}", style = Type.section.copy(fontWeight = FontWeight.Medium), color = colors.soft)
                            Symbol(if (choices.pinsFolded) Symbols.ChevronRight else Symbols.ChevronDown, 16, colors.soft)
                        }
                    }
                    if (searching || !choices.pinsFolded) memos("pinned", pinnedOrder)
                    if (pinned.isNotEmpty() && rest.isNotEmpty() && !searching) full("rest") { Section("Everything else") }
                    memos("rest", restOrder)
                    if (shown.isEmpty()) full("empty") {
                        when {
                            query.isNotBlank() -> Empty("Nothing matches", "Try fewer letters. The search looks in titles, text, lists and labels${if (place == Place.Memos) ", not in the archive or the trash" else ""}.")
                            filtered && board.memos.any { it.status == Status.Active } -> Empty("Nothing here", "No memo is both " + listOfNotNull(label?.let { "labeled “$it”" }, category.words.lowercase().takeIf { category != Category.All }, paper?.label?.lowercase()).joinToString(" and ") + ".", "Show all memos") { onLabel(null); category = Category.All; color = null }
                            place == Place.Archive -> Empty("The archive is empty", "Memos that you want to keep but not see every day go here.")
                            place == Place.Trash -> Empty("The trash is empty", "Deleted memos wait here until you delete them for good.")
                            else -> Empty("Nothing here yet", "Write down the first thing on your mind.", "Write a memo", writing = true) { model.write() }
                        }
                    }
                }
            }
        }
        // Below the bar, because that is where the memo ends.
        if (landing != null) Flight(landing, model::landed) { MemoTile(board.byId[landing.landing.memo.id] ?: landing.landing.memo, "", choices, false, false, still(board), Modifier, unfolded = landing.landing.memo.id in unfolded) }
        // The bar leaves while somebody types, so it never covers a memo.
        // Behind the three buttons of some phones, memos step back. With gestures there are none, and this has no height.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.tappableElement).background(colors.canvas.copy(alpha = .88f)))
        AnimatedVisibility(!typing && selection == null, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            BottomBar(place.inBar, Modifier.spot(spots, "bar"), onPlace = { if (it == place && it == Place.Memos) { leaveSearch(); onLabel(null) } else onPlace(it) }, onNew = { model.write(label = label) })
        }
        AnimatedVisibility(!typing && !selection.isNullOrEmpty(), Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            // While the bar leaves, it still says what it said.
            val pinned = remember { mutableStateOf(false) }.also { if (!chosen.isNullOrEmpty()) it.value = chosen.all(Memo::pinned) }.value
            fun done(action: (List<Memo>) -> Unit) = { if (!chosen.isNullOrEmpty()) { action(chosen); selection = null } }
            Floating {
                if (place == Place.Memos) Act(if (pinned) Symbols.Pinned else Symbols.Pin, if (pinned) "Unpin" else "Pin", done { model.pin(it, !pinned) })
                else Act(Symbols.Restore, "Restore", done { model.move(it, Status.Active) })
                if (place != Place.Trash) Act(Symbols.Tag, "Label", { labeling = true })
                if (place == Place.Memos) Act(Symbols.Archive, "Archive", done { model.move(it, Status.Archived) })
                Act(Symbols.Trash, "Delete", if (place == Place.Trash) ({ purging = true }) else done { model.move(it, Status.Trashed) }, danger = true)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (typing) 12.dp else 96.dp)) { notice() }
        val active = remember(board.memos) { board.memos.count { it.status == Status.Active } }
        val calm = onBoard && board.ready && !filtered && selection == null && menu == null && asking == null && landing == null
        val tip = when {
            !calm -> null
            // Without a pin in sight, the next tip has its turn.
            model.guide.open(Tip.Pin, choices) && active >= 2 && Tip.Pin.name in spots -> Tip.Pin
            else -> null
        }
        TipNote(tip, model.guide, tip?.let { spots[it.name] }, listOfNotNull(spots["bar"]), spots["example"].takeIf { tip == Tip.Pin })
    }

    // Somebody who already uses a feature does not need its tip.
    LaunchedEffect(board.memos, choices.tipsAgain, choices.tipsDone) { if (board.ready && !choices.tipsAgain) (usedTips(board.memos) - choices.tipsDone).let { used -> if (used.isNotEmpty()) model.choose { it.copy(tipsDone = it.tipsDone + used) } } }

    if (asking == "organize") OrganizeSheet(choices, category, { category = it }, model::choose) { asking = null }
    if (asking == "color") ColorFilter(remember(board.memos) { usedColors(board.memos.filter { it.status == Status.Active }) }, paper, { color = it?.id; asking = null }) { asking = null }
    if (labeling && !chosen.isNullOrEmpty()) LabelsForMany(chosen, board, { name, on -> model.label(chosen, name, on) }, model::colorLabel) { labeling = false; selection = null }
    if (purging && !chosen.isNullOrEmpty()) Sheet({ purging = false }) {
        Text("Delete ${count(chosen.size)} for good?", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        Text("Their earlier versions go too. This cannot be undone.", Modifier.padding(top = 8.dp, bottom = 18.dp), style = Type.help, color = colors.soft)
        Row(Modifier.align(Alignment.End)) {
            QuietButton(if (chosen.size == 1) "Keep it" else "Keep them", { purging = false })
            QuietButton("Delete for good", { purging = false; model.deleteForGood(chosen); selection = null }, color = colors.danger)
        }
    }
    menu?.let { id -> board.byId[id]?.let { memo -> MemoMenu(memo, model, board, onSelect = { selection = listOf(id) }, onClose = { menu = null }) } ?: run { menu = null } }
}

private fun LazyStaggeredGridScope.full(key: String, content: @Composable () -> Unit) = item(key, contentType = key, span = StaggeredGridItemSpan.FullLine) { content() }

@Composable
private fun Section(text: String) = Text(text, Modifier.padding(start = 2.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }, style = Type.section, color = colors.soft)

@Composable
private fun SearchBar(query: String, searching: Boolean, dark: Boolean, place: Place, spot: Modifier, onQuery: (String) -> Unit, onStart: () -> Unit, onLeave: () -> Unit, onLook: () -> Unit) {
    val focus = remember { FocusRequester() }
    val hint = "Search " + place.label.lowercase()
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp).then(spot).fillMaxWidth().heightIn(min = 56.dp)
            .shadow(if (dark) 0.dp else 4.dp, CircleShape, ambientColor = Color(0x4023200F), spotColor = Color(0x4023200F)).clip(CircleShape).background(colors.surface)
            .then(if (searching) Modifier.border(2.dp, colors.mark, CircleShape) else Modifier).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The field exists only during a search. Otherwise older phones put the cursor into it as soon as Memos opens.
        if (searching) {
            RoundButton(Symbols.ArrowLeft, "Leave the search", onLeave)
            LineField(query, onQuery, hint, Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 12.dp).focusRequester(focus), ImeAction.Search)
            LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
        } else Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onStart), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Symbol(Symbols.Search, 22, colors.soft) }
            Text(hint, Modifier.padding(horizontal = 4.dp), style = Type.row.copy(fontWeight = FontWeight.Normal), color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (query.isNotEmpty()) RoundButton(Symbols.Close, "Clear the search", { onQuery("") }, size = 20)
        else if (!searching) RoundButton(if (dark) Symbols.Sun else Symbols.Moon, if (dark) "Use the light theme" else "Use the dark theme", onLook)
    }
}

@Composable
private fun SelectionBar(chosen: Int, onClose: () -> Unit, onAll: () -> Unit) = Row(
    Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp).fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).background(colors.chosen).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton(Symbols.Close, "Stop selecting", onClose, tint = colors.onChosen)
    Text(if (chosen == 0) "Tap what you want" else "$chosen selected", Modifier.weight(1f).padding(start = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.row, color = colors.onChosen)
    QuietButton("All", onAll, Modifier.semantics { contentDescription = "Select all" }, color = colors.onChosen)
}

/** The bar that floats above the end of a page. */
@Composable
private fun Floating(spot: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 12.dp).widthIn(max = 440.dp).then(spot).fillMaxWidth()
        .shadow(if (colors.dark) 0.dp else if (Build.VERSION.SDK_INT < 28) 5.dp else 12.dp, CircleShape, ambientColor = Color(0x5023200F), spotColor = Color(0x7023200F)).clip(CircleShape).background(colors.bar).border(1.dp, colors.edge, CircleShape)
        .padding(horizontal = 6.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically, content = content,
)

/** Names in the bar grow with the letters of the phone only as far as every name still fits, as in the bars of Android itself. */
@Composable
private fun barLetters() = Type.small.copy(fontWeight = FontWeight.SemiBold, fontSize = Type.small.fontSize * .96f * LocalDensity.current.fontScale.let { if (it > 1.2f) 1.2f / it else 1f })

@Composable
private fun RowScope.Act(symbol: ImageVector, name: String, onClick: () -> Unit, danger: Boolean = false) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    Symbol(symbol, 23, if (danger) colors.danger else colors.text)
    Text(name, style = barLetters(), color = if (danger) colors.danger else colors.text, maxLines = 1, softWrap = false)
}

@Composable
private fun BottomBar(place: Place, spot: Modifier, onPlace: (Place) -> Unit, onNew: () -> Unit) = Floating(spot.selectableGroup()) {
    for (one in Place.entries.filter { it.inBar == it }) {
        if (one == Place.Labels) Column(
            Modifier.padding(horizontal = 2.dp).widthIn(min = 68.dp).clip(RoundedCornerShape(22.dp)).background(colors.brand).clickable(role = Role.Button, onClick = onNew).semantics { contentDescription = "New memo" }.padding(horizontal = 5.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Symbol(Symbols.Plus, 23, colors.onBrand)
            Text("New memo", Modifier.clearAndSetSemantics { }, style = barLetters(), color = colors.onBrand, maxLines = 1, softWrap = false)
        }
        val on = one == place
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) colors.chosen else Color.Transparent).selectable(on, role = Role.Tab) { onPlace(one) }.padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Symbol(one.symbol, 23, if (on) colors.onChosen else colors.soft)
            Text(one.label, style = barLetters(), color = if (on) colors.onChosen else colors.soft, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun Unfinished(kept: KeptDraft, model: MemosModel) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.chosen).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val name = kept.draft.title.ifBlank { kept.draft.body.trim().lineSequence().first().ifEmpty { kept.draft.items.firstOrNull { it.text.isNotBlank() }?.text ?: "Untitled memo" } }
    Column(Modifier.weight(1f)) {
        Text("You were not finished", style = Type.section, color = colors.onChosen)
        Text(name, style = Type.tile, color = colors.onChosen, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    QuietButton("Go on", { model.resume(kept) }, color = colors.onChosen)
    RoundButton(Symbols.Close, "Delete this draft", { model.discard(kept) }, size = 18, tint = colors.onChosen)
}

@Composable
private fun EmptyTrash(all: List<Memo>, onEmpty: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    QuietButton("Empty trash", { asking = true }, color = colors.danger)
    if (asking) Sheet({ asking = false }) {
        Text(if (all.size == 1) "Delete this memo for good?" else "Delete ${all.size} memos for good?", style = Type.title.copy(fontSize = Type.thought.fontSize * 1.2f))
        Text("They and their earlier versions cannot be brought back.", Modifier.padding(top = 8.dp, bottom = 18.dp), style = Type.help, color = colors.soft)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            QuietButton("Keep them", { asking = false })
            QuietButton("Delete for good", { asking = false; onEmpty() }, color = colors.danger)
        }
    }
}

@Composable
fun Empty(title: String, text: String, button: String? = null, writing: Boolean = false, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(top = 56.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    EmptyArt(writing)
    Spacer(Modifier.height(18.dp))
    Text(title, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f, lineHeight = Type.thought.lineHeight * 1.2f), textAlign = TextAlign.Center)
    Text(text, Modifier.padding(top = 6.dp).widthIn(max = 320.dp), style = Type.help, color = colors.soft, textAlign = TextAlign.Center)
    if (button != null) YellowButton(button, onClick, Modifier.padding(top = 20.dp), height = 48)
}
