package com.goreecloud.memos.ui

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.Writing
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.MAX_TITLE
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.looksLikeList
import com.goreecloud.memos.core.matches
import com.goreecloud.memos.core.orderItems
import com.goreecloud.memos.core.plainNames
import com.goreecloud.memos.core.suggestLinks
import com.goreecloud.memos.data.Choices
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(model: MemosModel, session: Writing, board: Board, choices: Choices) {
    val state = remember(session.key) { model.editorFor(session) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val recent = LocalRecent.current
    val scroll = rememberScrollState()
    val latest by rememberUpdatedState(session)
    var saved by remember { mutableStateOf<Boolean?>(if (session.target != null || session.generation > 0) true else null) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    // What just came out of a photo. The line about it goes when something else is done.
    var added by remember { mutableStateOf<Pair<String, Draft>?>(null) }
    val photo = model.photo
    val ways = rememberPhotoWays(state, photo)
    val finish = { focus.clearFocus(); model.finish(latest, state.draft(), state.pinned, shown = true) }
    var toEnd by remember { mutableIntStateOf(0) }
    val spots = rememberSpots()
    val archived = session.target?.let { board.byId[it.id]?.status } == Status.Archived

    LaunchedEffect(state) { snapshotFlow { state.draft() }.drop(1).collect { saved = false; model.keep(latest, it) { done -> saved = done } } }
    LaunchedEffect(state) { snapshotFlow { state.written() }.collect { state.note(it, SystemClock.uptimeMillis()); if (added?.second != it) added = null } }
    LaunchedEffect(added) { if (added != null) { delay(9_000); added = null } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.keepNow(latest, state.draft()) }
    BackHandler { if (state.finding != null) state.finding = null else finish() }

    // Every place where the searched words stand: the field, and which match in that field.
    val query = state.finding.orEmpty()
    val places = remember(query, state.title.text, state.body.text, state.items.map { it.text.text }) {
        buildList { matches(state.title.text.toString(), query).indices.forEach { add(TITLE to it) }; matches(state.body.text.toString(), query).indices.forEach { add(BODY to it) }; for (item in state.items) matches(item.text.text.toString(), query).indices.forEach { add(item.id to it) } }
    }
    val at = places.getOrNull(state.current.coerceIn(0, maxOf(0, places.size - 1)))

    Box(Modifier.fillMaxSize().background(colors.paper(state.color)).clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().align(Alignment.TopCenter).widthIn(max = 760.dp)) {
            if (state.finding != null) FindBar(state, places.size)
            else Row(Modifier.spot(spots, "top").fillMaxWidth().padding(start = 4.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Symbols.ArrowLeft, "Save and go back", finish, size = 24, tint = colors.text)
                Text(when (saved) { true -> "Saved"; false -> "Saving"; null -> "" },
                    // On a narrow phone there is no room for the word. Half of it would only look broken.
                    Modifier.weight(1f).graphicsLayer { alpha = if (size.width < 46.dp.toPx()) 0f else 1f }.padding(start = 2.dp), style = Type.help, color = colors.soft, maxLines = 1, softWrap = false)
                RoundButton(Symbols.Undo, "Undo", { state.undo(SystemClock.uptimeMillis()) }, tint = colors.text, enabled = state.canUndo)
                RoundButton(Symbols.Redo, "Redo", { state.redo(SystemClock.uptimeMillis()) }, tint = colors.text, enabled = state.canRedo)
                RoundButton(Symbols.Search, "Find in this memo", { state.current = 0; state.finding = "" })
                RoundButton(Symbols.More, "More actions", { focus.clearFocus(); sheet = "more" })
                Spacer(Modifier.size(6.dp))
                YellowButton("Done", finish)
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 24.dp).padding(top = 14.dp, bottom = 24.dp)) {
                if (archived) Text("This memo is in the archive.", Modifier.padding(bottom = 10.dp), style = Type.help, color = colors.soft)
                Field(state, TITLE, state.title, Type.title, "Title", query, at?.takeIf { it.first == TITLE }?.second, MAX_TITLE, onEnter = { state.wanted = if (state.isList) state.items.firstOrNull()?.id else BODY })
                Spacer(Modifier.height(10.dp))
                if (!state.isList || state.body.text.isNotEmpty()) Field(
                    state, BODY, state.body, Type.writing, if (state.isList) "Text" else "Write something", query, at?.takeIf { it.first == BODY }?.second, MAX_BODY,
                    Modifier.heightIn(min = if (state.isList) 0.dp else 140.dp), words = Modifier.spot(spots, "words"),
                )
                if (state.isList) {
                    val open = if (choices.tickedLast) state.items.filter { !it.done } else state.items.toList()
                    for (item in open) key(item.id) { ItemRow(state, item, query, at) }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { state.addItem() }, verticalAlignment = Alignment.CenterVertically) {
                        Symbol(Symbols.Plus, 22, colors.soft)
                        Text("Add item", Modifier.padding(start = 14.dp), style = Type.writing, color = colors.soft)
                    }
                    if (choices.tickedLast) for (item in state.items.filter { it.done }) key(item.id) { ItemRow(state, item, query, at) }
                }
                if (state.labels.isNotEmpty()) FlowRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (label in state.labels) Chip(label, onClick = { sheet = "labels" }, background = labelTint(label, colors.shade))
                }
                // The rest of the page takes a tap as well.
                Box(Modifier.fillMaxWidth().height(120.dp).clickable(remember { MutableInteractionSource() }, null) { state.wanted = if (state.isList) state.items.lastOrNull { !it.done }?.id else BODY })
            }
            val linking = state.linking
            if (linking != null) LinkPicker(suggestLinks(board.memos, linking.query, session.target?.id), board) { state.link(it); model.guide.done(Tip.Link) }
            added?.let { (text, _) -> Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) { Message(text, "Undo") { added = null; state.undo(SystemClock.uptimeMillis()) } } }
            Tools(state, linking != null, spots, onPhoto = { focus.clearFocus(); photo.start() }, onList = { if (!state.toggleList()) model.tell("This text is too long for a checklist. An item can hold 1,000 characters.") else if (state.isList) model.guide.done(Tip.Checklist) }, onSheet = { sheet = it })
        }
        val body = state.body.text
        val calm = sheet == null && !photo.open && photo.found == null && state.finding == null && state.linking == null && !state.isList && body.isNotBlank()
        val tip = when {
            !calm -> null
            model.guide.open(Tip.Checklist, choices) && looksLikeList(body.toString()) -> Tip.Checklist
            model.guide.open(Tip.Link, choices) && state.canLink && board.memos.count { it.status == Status.Active && it.id != session.target?.id } >= 2 -> Tip.Link
            else -> null
        }
        TipNote(tip, model.guide, tip?.let { spots[it.name] }, listOfNotNull(spots["top"], spots["words"]))
        photo.found?.let { found -> FoundScreen(state, photo, found) { next, text ->
            state.take(next, SystemClock.uptimeMillis()); added = text to state.written(); photo.end()
            toEnd++
        } }
    }

    LaunchedEffect(toEnd) { if (toEnd > 0) { withFrameNanos { }; withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue) } }
    if (photo.open) PhotoSheet(photo, ways)
    when (sheet) {
        "color" -> PaperSheet(state.color, { recent.used(it); state.color = it }, { MemoSample(state.draft()) { board.byId[it]?.name } }) { sheet = null }
        "labels" -> LabelSheet(state.labels, board, { state.labels = it }, model::colorLabel) { sheet = null }
        "history" -> session.target?.let { target -> History(model, target.id, board, onRestore = { version -> sheet = null; model.finish(latest, state.draft(), state.pinned) { memo -> if (memo != null) model.goBackTo(memo, version) } }) { sheet = null } }
        "more" -> Sheet({ sheet = null }) {
            val text = { plainText(state.draft()) { board.byId[it]?.name } }
            SheetRow(if (state.pinned) Symbols.Pinned else Symbols.Pin, if (state.pinned) "Unpin" else "Pin", { state.pinned = !state.pinned; sheet = null })
            SheetRow(Symbols.Copy, "Copy text", { sheet = null; copyText(context, text()) })
            SheetRow(Symbols.Share, "Share", { sheet = null; shareText(context, text()) })
            if (session.target != null) {
                SheetRow(Symbols.Clock, "Earlier versions", { sheet = "history" })
                if (!archived) SheetRow(Symbols.Archive, "Archive", { sheet = null; model.finish(latest, state.draft(), state.pinned) { memo -> if (memo != null) model.move(listOf(memo), Status.Archived) } })
                SheetRow(Symbols.Trash, "Move to trash", { sheet = null; model.finish(latest, state.draft(), state.pinned) { memo -> if (memo != null) model.move(listOf(memo), Status.Trashed) } }, danger = true)
            }
        }
    }
}

/** Keeps a text within its limit. With [onEnter], the text stays one paragraph and Enter goes on elsewhere. */
internal class Limit(private val most: Int, private val onEnter: (() -> Unit)?) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (onEnter != null && '\n' in asCharSequence()) {
            if (length == originalText.length + 1) { revertAllChanges(); onEnter() } else for (i in length - 1 downTo 0) if (asCharSequence()[i] == '\n') replace(i, i + 1, " ")
        }
        if (length > most && length > originalText.length) revertAllChanges()
    }
}

@Composable
internal fun Field(
    state: EditorState, id: String, text: TextFieldState, style: TextStyle, hint: String, query: String, match: Int?, most: Int, modifier: Modifier = Modifier, struck: Boolean = false, words: Modifier = Modifier, onEnter: (() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val view = remember { BringIntoViewRequester() }
    var layout by remember { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    val look = colors
    val here = state.cursorIn == id
    val paint = remember(text, here, query, match, look) { Paint(text, here, query, match, look) }
    val enter by rememberUpdatedState(onEnter)
    val limit = remember(most, onEnter == null) { Limit(most, if (onEnter == null) null else { -> enter?.invoke() }) }
    LaunchedEffect(state.wanted) { if (state.wanted == id) { focus.requestFocus(); state.wanted = null } }
    LaunchedEffect(match, query, layout == null) {
        val range = match?.let { matches(text.text.toString(), query).getOrNull(it) } ?: return@LaunchedEffect
        val lines = layout?.invoke() ?: return@LaunchedEffect
        view.bringIntoView(lines.getCursorRect(paint.painting().shown(range.first).coerceAtMost(lines.layoutInput.text.length)).inflate(80f))
    }
    BasicTextField(
        text, modifier.fillMaxWidth().bringIntoViewRequester(view).focusRequester(focus).onFocusChanged { if (it.isFocused) state.cursorIn = id else if (state.cursorIn == id) state.cursorIn = null }.semantics { contentDescription = hint },
        inputTransformation = limit, outputTransformation = paint, onTextLayout = { result -> layout = result }, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
        textStyle = style.copy(color = if (struck) look.soft else look.text, textDecoration = if (struck) TextDecoration.LineThrough else null), cursorBrush = SolidColor(look.mark),
        decorator = { field -> Box { if (text.text.isEmpty()) Text(hint, style = style, color = look.soft.copy(alpha = .8f)); Box(words) { field() } } },
    )
}

@Composable
internal fun ItemRow(state: EditorState, item: EditItem, query: String = "", at: Pair<String, Int>? = null) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    LaunchedEffect(item) { snapshotFlow { '\n' in item.text.text }.collect { if (it) state.split(item) } }
    Box(Modifier.size(36.dp, 48.dp).clip(RoundedCornerShape(10.dp)).toggleable(item.done, role = Role.Checkbox) { item.done = it }.semantics { contentDescription = item.text.text.toString().ifBlank { "Empty item" } }, contentAlignment = Alignment.CenterStart) { Tick(item.done, 22) }
    Field(
        state, item.id, item.text, Type.writing, "Item", query, at?.takeIf { it.first == item.id }?.second, Int.MAX_VALUE, struck = item.done,
        modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
            if (event.key == Key.Backspace && event.type == KeyEventType.KeyDown && item.text.text.isEmpty() && state.items.size > 1) { state.remove(item); true } else false
        },
    )
    if (state.cursorIn == item.id) RoundButton(Symbols.Close, "Remove this item", { state.remove(item) }, size = 18)
}

@Composable
private fun Tools(state: EditorState, linking: Boolean, spots: Spots, onPhoto: () -> Unit, onList: () -> Unit, onSheet: (String) -> Unit) = Row(
    Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().shadow(if (colors.dark) 0.dp else 6.dp, CircleShape, ambientColor = Color(0x4023200F), spotColor = Color(0x5023200F)).clip(CircleShape).background(colors.bar).border(1.dp, colors.edge, CircleShape).padding(horizontal = 3.dp, vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
) {
    // Nine tools share the width of any phone.
    val each = Modifier.weight(1f)
    RoundButton(Symbols.Checklist, if (state.isList) "Turn the list into text" else "Turn the text into a list", onList, each.spot(spots, Tip.Checklist.name), on = state.isList)
    RoundButton(Symbols.Bold, "Bold", { state.wrap("**") }, each, enabled = state.canFormat)
    RoundButton(Symbols.Italic, "Italic", { state.wrap("*") }, each, enabled = state.canFormat)
    RoundButton(Symbols.Heading, "Heading", { state.prefix("# ") }, each, enabled = state.canFormat)
    RoundButton(Symbols.Bullets, "Bullets", { state.prefix("- ") }, each, enabled = state.canFormat)
    RoundButton(Symbols.Link, "Link to a memo", { state.startLink() }, each.spot(spots, Tip.Link.name), on = linking, enabled = state.canLink)
    RoundButton(Symbols.Scan, "Text from a photo", onPhoto, each)
    RoundButton(Symbols.Palette, "Color", { onSheet("color") }, each)
    RoundButton(Symbols.Tag, "Labels", { onSheet("labels") }, each)
}

@Composable
private fun LinkPicker(memos: List<Memo>, board: Board, onPick: (Memo) -> Unit) = Column(
    Modifier.padding(horizontal = 10.dp).fillMaxWidth().shadow(if (colors.dark) 0.dp else 10.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x5023200F), spotColor = Color(0x7023200F)).clip(RoundedCornerShape(28.dp)).background(colors.surface).border(1.dp, colors.edge, RoundedCornerShape(28.dp)).padding(8.dp),
) {
    if (memos.isEmpty()) Text("No memo has this name.", Modifier.padding(14.dp), style = Type.help, color = colors.soft)
    memos.forEachIndexed { i, memo ->
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(if (i == 0) colors.chosen else Color.Transparent).clickable(role = Role.Button) { onPick(memo) }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(colors.paper(memo.color), RoundedCornerShape(11.dp)).border(1.3.dp, colors.outline, RoundedCornerShape(11.dp)))
            Column(Modifier.padding(start = 14.dp)) {
                Text(memo.name, style = Type.tileTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val about = plainNames(memo.body.ifBlank { memo.items.joinToString(", ") { it.text } }, { board.byId[it]?.name }).replace(Regex("[#*_~`>\\n]+"), " ").trim()
                if (about.isNotEmpty() && about != memo.name) Text(about, style = Type.small.copy(fontSize = Type.small.fontSize * 1.08f), color = if (i == 0) colors.onChosen else colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FindBar(state: EditorState, count: Int) {
    val focus = remember { FocusRequester() }
    val query = state.finding.orEmpty()
    val now = state.current.coerceIn(0, maxOf(0, count - 1))
    fun step(by: Int) { if (count > 0) state.current = (now + by + count) % count }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth().heightIn(min = 54.dp).clip(CircleShape).background(colors.bar).border(2.dp, colors.mark, CircleShape).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Symbols.Close, "Close the search", { state.finding = null }, size = 20)
        LineField(query, { state.finding = it; state.current = 0 }, "Find in this memo", Modifier.weight(1f).focusRequester(focus), ImeAction.Search) { step(1) }
        if (query.isNotBlank()) Text(if (count == 0) "None" else "${now + 1} of $count", Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small, color = colors.soft)
        RoundButton(Symbols.ChevronUp, "Previous", { step(-1) }, enabled = count > 1, size = 20)
        RoundButton(Symbols.ChevronDown, "Next", { step(1) }, enabled = count > 1, size = 20)
    }
}

@Composable
private fun History(model: MemosModel, id: String, board: Board, onRestore: (Memo) -> Unit, onClose: () -> Unit) {
    val versions by produceState<List<Memo>?>(null, id) { value = model.history(id) }
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    Sheet(onClose) {
        Text("Earlier versions", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        val past = versions?.drop(1) ?: return@Sheet
        Text(if (past.isEmpty()) "This memo has not changed since it was written." else "Nothing is lost when you go back. The version you have now stays in this list.", Modifier.padding(top = 4.dp, bottom = 10.dp), style = Type.help, color = colors.soft)
        LazyColumn(Modifier.heightIn(max = 460.dp)) {
            items(past, key = { it.revision }) { version ->
                val open = chosen == version.revision
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(if (open) colors.paper(version.color) else Color.Transparent).border(if (open) 1.dp else 0.dp, if (open) colors.outline else Color.Transparent, RoundedCornerShape(18.dp)).clickable(role = Role.Button) { chosen = if (open) null else version.revision }.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Text("Version ${version.revision}, " + shortDate(version.updatedAt, clock24), style = Type.section, color = colors.soft)
                    Text(preview(version.draft, board), Modifier.padding(top = 2.dp), style = Type.tile, maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
                    if (open) YellowButton("Go back to this version", { onRestore(version) }, Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

private fun preview(draft: Draft, board: Board) = plainNames(
    (listOf(draft.title, draft.body) + orderItems(draft.items, false).map { (if (it.done) "✓ " else "– ") + it.text }).filter { it.isNotBlank() }.joinToString("\n"), { board.byId[it]?.name },
)
