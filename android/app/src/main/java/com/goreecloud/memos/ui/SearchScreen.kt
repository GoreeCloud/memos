package com.goreecloud.memos.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Feature
import com.goreecloud.memos.core.Filter
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Speed
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.excerpt
import com.goreecloud.memos.core.labelCounts
import com.goreecloud.memos.core.search
import com.goreecloud.memos.core.usedColors
import com.goreecloud.memos.count
import kotlinx.coroutines.delay

/** The white bar that the Dashboard and the search share. */
@Composable
fun SearchFrame(active: Boolean, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).shadow(if (colors.dark) 0.dp else 5.dp, CircleShape, ambientColor = Color(0x5023200F), spotColor = Color(0x5023200F)).clip(CircleShape).background(colors.surface)
        .then(if (active) Modifier.border(2.dp, colors.mark, CircleShape) else Modifier).padding(horizontal = 6.dp),
    verticalAlignment = Alignment.CenterVertically, content = content,
)

/** Looks through all memos. Filters help when a word is not enough. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(model: MemosModel, board: Board, filters: Boolean, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf<String?>(null) }
    var color by rememberSaveable { mutableStateOf<String?>(null) }
    var lists by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(filters) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    var typedAt by remember { mutableLongStateOf(0L) }
    var counted by rememberSaveable { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val filter = Filter(label, Paper.of(color), lists, archived)
    val found = remember(board.memos, query, filter) { search(board.memos, query, filter) }
    val titleOf = { id: String -> board.byId[id]?.takeIf { it.status != Status.Trashed }?.name }
    val place = if (archived) Status.Archived else Status.Active
    val labels = remember(board.memos, place) { labelCounts(board.memos.filter { it.status == place }.map { it.copy(status = Status.Active) }) }

    LaunchedEffect(Unit) { if (query.isEmpty() && !filters) field.requestFocus() }
    LaunchedEffect(found, query) { if (typedAt > 0 && query.isNotBlank()) { withFrameNanos { }; model.counting.timed(Speed.Searching, (System.nanoTime() - typedAt) / 1e6) }; typedAt = 0 }
    // Typing and correcting is one search.
    LaunchedEffect(query.isBlank()) { if (query.isBlank()) counted = false else if (!counted) { delay(1_000); counted = true; model.counting.counted(Feature.Searches) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        SearchFrame(true, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
            RoundButton(Symbols.ArrowLeft, "Leave the search", { focus.clearFocus(); onBack() })
            LineField(query, { query = it; typedAt = System.nanoTime(); if (it.isNotBlank()) model.guide.done(Tip.Search) }, "Search all memos", Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 12.dp).focusRequester(field), ImeAction.Search) { focus.clearFocus() }
            if (query.isNotEmpty()) RoundButton(Symbols.Close, "Clear the search", { query = "" }, size = 20)
            RoundButton(Symbols.Filter, if (open) "Hide the filters" else "Show the filters", { open = !open; if (!open) { label = null; color = null; lists = false; archived = false } }, on = open)
        }
        if (open) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(label ?: "Label", label != null, { if (label != null) label = null else asking = "label" }, symbol = Symbols.Tag, end = Symbols.Close.takeIf { label != null })
            Chip(filter.color?.label ?: "Color", color != null, { if (color != null) color = null else asking = "color" }, symbol = Symbols.Palette, end = Symbols.Close.takeIf { color != null })
            Chip("Lists", lists, { lists = !lists }, symbol = Symbols.Checklist, end = Symbols.Close.takeIf { lists })
            Chip("Archive", archived, { archived = !archived }, symbol = Symbols.Archive, end = Symbols.Close.takeIf { archived })
        }
        val list = rememberLazyListState()
        LaunchedEffect(query, filter) { list.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 150.dp)) {
            if (query.isBlank() && !filter.any && labels.isNotEmpty()) item("labels") {
                Column(Modifier.padding(bottom = 18.dp)) {
                    Text("Labels", Modifier.padding(bottom = 10.dp).semantics { heading() }, style = Type.section, color = colors.soft)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        for ((name, many) in labels) Chip(name, onClick = { label = name; open = true; focus.clearFocus() }, count = many, background = labelTint(name), countColor = colors.text)
                    }
                }
            }
            if (found.isNotEmpty()) item("count") { Text(count(found.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.help, color = colors.soft) }
            items(found, key = { it.id }) { memo -> Hit(memo, query, titleOf) { focus.clearFocus(); model.edit(memo, query.trim()) } }
            if (found.isEmpty() && board.ready) item("none") { Empty("Nothing matches", if (filter.any) "Try fewer letters, or take a filter away." else "Try fewer letters. The search looks in titles, text, lists and labels, not in the archive or the trash.") }
        }
    }
    if (asking == "label") Sheet({ asking = null }) {
        Text("Only with this label", Modifier.padding(bottom = 14.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        if (labels.isEmpty()) Text("No memo here has a label.", style = Type.help, color = colors.soft)
        FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for ((name, many) in labels) Chip(name, onClick = { label = name; asking = null }, count = many, background = labelTint(name), countColor = colors.text)
        }
    }
    if (asking == "color") ColorFilter(remember(board.memos, place) { usedColors(board.memos.filter { it.status == place }) }, null, { color = it?.id; asking = null }) { asking = null }
}

/** Only colors that some memo has, so that no choice leads to an empty board. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorFilter(used: List<Pair<Paper, Int>>, chosen: Paper?, onChoose: (Paper?) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    Text("Find by color", Modifier.padding(bottom = 14.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        for ((paper, many) in used) Chip(paper.label, paper == chosen, { onChoose(if (paper == chosen) null else paper) }, count = many, background = colors.tint(paper), countColor = colors.text, tinted = true)
    }
}

@Composable
private fun Hit(memo: Memo, query: String, titleOf: (String) -> String?, onOpen: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        Box(Modifier.size(44.dp).background(colors.paper(memo.color), RoundedCornerShape(14.dp)).border(1.dp, colors.outline, RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f)) {
            val words = remember(memo, query) { excerpt(memo, query, titleOf) }
            Text(marked(AnnotatedString(memo.name), query, colors), style = Type.row.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (words.isNotEmpty()) Text(marked(AnnotatedString(words), query, colors), style = Type.help, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(shortDate(memo.updatedAt, DateFormat.is24HourFormat(LocalContext.current)), style = Type.small, color = colors.soft, maxLines = 1)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
}
