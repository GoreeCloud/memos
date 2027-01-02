package com.goreecloud.memos.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.orderItems
import com.goreecloud.memos.core.plainNames
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Preview
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayName
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** 8:05 AM, Yesterday, Monday, Dec 3, or Dec 3, 2025. */
fun shortDate(value: String, clock24: Boolean, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone), locale: Locale = Locale.getDefault()): String {
    val moment = Instant.parse(value).atZone(zone)
    val date = moment.toLocalDate()
    return when (ChronoUnit.DAYS.between(date, today)) {
        0L -> DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm a", locale).format(moment)
        1L -> "Yesterday"
        in 2..6 -> date.dayOfWeek.getDisplayName(DayName.FULL_STANDALONE, locale)
        else -> DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (date.year == today.year) "MMMd" else "yMMMd"), locale).format(date)
    }
}

class TileActions(
    val open: (Memo) -> Unit, val hold: (Memo) -> Unit, val menu: (Memo) -> Unit, val pin: (Memo) -> Unit, val tick: (Memo, String) -> Unit, val restore: (Memo) -> Unit,
    val titleOf: (String) -> String?, val openById: (String) -> Unit,
    /** Shows a long memo in full on the board, or shortens it again. */
    val unfold: (Memo) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MemoTile(memo: Memo, query: String, choices: Choices, selecting: Boolean, chosen: Boolean, actions: TileActions, modifier: Modifier = Modifier, pin: Modifier = Modifier, unfolded: Boolean = false) {
    val shape = RoundedCornerShape(20.dp)
    val active = memo.status == Status.Active
    val items = orderItems(memo.items, choices.tickedLast)
    val folds = choices.preview != Preview.Full
    val few = if (!folds || unfolded) items.size else maxOf(8, choices.preview.lines - 4)
    // A button that only brings one or two lines more would be longer than what it hides.
    val most = if (items.size <= few + SPARE) items.size else few
    // Words beside the pin keep clear of it.
    val beside = if (active) Modifier.padding(end = 26.dp) else Modifier
    Box(
        modifier.fillMaxWidth()
            .shadow(if (colors.dark) 0.dp else 3.dp, shape, ambientColor = Color(0x5023200F), spotColor = Color(0x5023200F))
            .clip(shape).background(colors.paper(memo.color))
            .then(if (chosen) Modifier.border(3.dp, colors.mark, shape) else Modifier)
            .combinedClickable(onLongClickLabel = if (chosen) "Leave out" else "Select", onLongClick = { actions.hold(memo) }) { actions.open(memo) }
            .semantics { if (selecting) selected = chosen },
    ) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (memo.title.isNotEmpty()) Text(marked(AnnotatedString(memo.title), query, colors), beside, style = Type.tileTitle)
            val whole = !folds || unfolded || memo.isShortThought
            if (memo.body.isNotBlank() || items.isNotEmpty()) Folding(if (whole) null else choices.preview.lines, colors.paper(memo.color), hidden = items.size - most, unfolded = unfolded && folds, memo.name, { actions.unfold(memo) }, {
                if (memo.body.isNotBlank()) Box(if (memo.title.isEmpty()) beside else Modifier) {
                    RichText(memo.body, query, actions.titleOf, actions.openById.takeIf { !selecting }, if (memo.isShortThought) Type.thought else Type.tile, if (whole) Int.MAX_VALUE else choices.preview.lines + SPARE + 2)
                }
            }) { if (items.isNotEmpty()) Column(if (memo.title.isEmpty() && memo.body.isBlank()) beside else Modifier) {
                for (item in items.take(most)) {
                    val words = plainNames(item.text, actions.titleOf)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            // Holding works on the whole memo, also on a line of its list.
                            .then(
                                if (active && !selecting) Modifier.combinedClickable(role = Role.Checkbox, onLongClickLabel = "Select", onLongClick = { actions.hold(memo) }) { actions.tick(memo, item.id) }
                                    .semantics { toggleableState = ToggleableState(item.done) } else Modifier,
                            )
                            .padding(vertical = 4.5.dp),
                    ) {
                        Tick(item.done, 19)
                        Text(
                            marked(AnnotatedString(words), query, colors), Modifier.padding(start = 9.dp), style = Type.tile,
                            color = if (item.done) colors.soft else colors.text, textDecoration = if (item.done) TextDecoration.LineThrough else null, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } }
            if (memo.labels.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (label in memo.labels) Text(marked(AnnotatedString(label), query, colors), Modifier.background(labelTint(label, colors.shade), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp), style = Type.small.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                val date = shortDate(memo.updatedAt, DateFormat.is24HourFormat(LocalContext.current))
                Text(if (memo.items.isEmpty()) date else "${memo.done} of ${memo.items.size} done", Modifier.weight(1f), style = Type.small, color = colors.soft, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(11.sp, Type.small.fontSize))
                if (!selecting) {
                    if (!active) RoundButton(Symbols.Restore, "Restore: ${memo.name}", { actions.restore(memo) }, Modifier.offset(x = 8.dp), size = 19)
                    RoundButton(Symbols.More, "More actions: ${memo.name}", { actions.menu(memo) }, Modifier.offset(x = 14.dp), size = 20)
                }
            }
        }
        if (active && !selecting) RoundButton(if (memo.pinned) Symbols.Pinned else Symbols.Pin, (if (memo.pinned) "Unpin: " else "Pin: ") + memo.name, { actions.pin(memo) }, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-1).dp).then(pin), size = 18, tint = if (memo.pinned) colors.mark else colors.soft)
        if (chosen) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(26.dp).background(colors.mark, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Symbol(Symbols.Check, 16, colors.onMark) }
    }
}

private const val SPARE = 2
private val Cut = HorizontalAlignmentLine(::maxOf)

/**
 * The words of a memo up to this many [lines], its list, and the button when something is hidden.
 * All of it is decided while the memo is measured. A memo that got its button later would push the others around.
 */
@Composable
private fun Folding(lines: Int?, paper: Color, hidden: Int, unfolded: Boolean, name: String, onFold: () -> Unit, words: @Composable () -> Unit, list: @Composable () -> Unit) {
    var cut by remember { mutableStateOf(false) }
    val fold = if (lines == null) Modifier else Modifier.clipToBounds().drawWithContent {
        drawContent()
        // The last lines fade into the paper, so it is clear that more follows.
        val from = size.height - 40.dp.toPx()
        if (cut) drawRect(Brush.verticalGradient(listOf(paper.copy(alpha = 0f), paper), from, size.height), Offset(0f, from), Size(size.width, size.height - from))
    }.layout { measurable, room ->
        val whole = measurable.measure(room.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val line = Type.tile.lineHeight.toPx()
        val long = whole.height > (lines + SPARE) * line + 1
        cut = long
        layout(whole.width, if (long) (lines * line).roundToInt() else whole.height, mapOf(Cut to if (long) 1 else 0)) { whole.place(0, 0) }
    }
    SubcomposeLayout(Modifier.fillMaxWidth()) { room ->
        val free = room.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val top = subcompose("words") { Box(fold) { words() } }.map { it.measure(free) }
        val middle = subcompose("list", list).map { it.measure(free) }
        val short = top.any { it[Cut] == 1 }
        val button = if (!short && hidden <= 0 && !unfolded) emptyList() else subcompose("more") { FoldButton(if (unfolded) "See less" else if (short) "See more" else "See $hidden more", name, unfolded, onFold) }.map { it.measure(free) }
        val gap = 6.dp.roundToPx()
        val parts = (top + middle).filter { it.height > 0 }
        val height = parts.sumOf { it.height } + gap * maxOf(0, parts.size - 1) + button.sumOf { it.height }
        layout(room.maxWidth, height) {
            var y = 0
            for (part in parts) { part.place(0, y); y += part.height + gap }
            if (parts.isNotEmpty()) y -= gap
            for (part in button) part.place(-4.dp.roundToPx(), y)
        }
    }
}

@Composable
private fun FoldButton(text: String, name: String, open: Boolean, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 46.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "$text: $name" }, contentAlignment = Alignment.CenterStart,
) {
    Row(Modifier.background(colors.shade, CircleShape).padding(start = 14.dp, end = 11.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(text, style = Type.section, color = colors.mark, maxLines = 1)
        Symbol(if (open) Symbols.ChevronUp else Symbols.ChevronDown, 16, colors.mark)
    }
}

@Composable
fun Tick(done: Boolean, size: Int, some: Boolean = false) {
    val shape = RoundedCornerShape((size / 3.4f).dp)
    Box(Modifier.padding(top = 1.dp).size(size.dp).then(if (done || some) Modifier.background(colors.mark, shape) else Modifier.border(1.8.dp, colors.soft, shape)), contentAlignment = Alignment.Center) {
        if (done) Symbol(Symbols.Check, size * 3 / 4, colors.onMark)
        else if (some) Box(Modifier.size((size / 2).dp, 2.5.dp).background(colors.onMark, CircleShape))
    }
}
