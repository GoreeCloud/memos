package com.goreecloud.memos.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MemoTile(memo: Memo, query: String, choices: Choices, selecting: Boolean, chosen: Boolean, actions: TileActions, modifier: Modifier = Modifier, pin: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    val active = memo.status == Status.Active
    val items = orderItems(memo.items, choices.tickedLast)
    val most = if (choices.preview == Preview.Full) items.size else maxOf(8, choices.preview.lines - 4)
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
            if (memo.body.isNotBlank()) Box(if (memo.title.isEmpty()) beside else Modifier) {
                RichText(memo.body, query, actions.titleOf, actions.openById.takeIf { !selecting }, if (memo.isShortThought) Type.thought else Type.tile, if (memo.isShortThought) Int.MAX_VALUE else choices.preview.lines)
            }
            if (items.isNotEmpty()) Column(if (memo.title.isEmpty() && memo.body.isBlank()) beside else Modifier) {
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
                if (items.size > most) Text("${items.size - most} more", Modifier.padding(start = 28.dp, top = 2.dp), style = Type.small, color = colors.soft)
            }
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

@Composable
fun Tick(done: Boolean, size: Int, some: Boolean = false) {
    val shape = RoundedCornerShape((size / 3.4f).dp)
    Box(Modifier.padding(top = 1.dp).size(size.dp).then(if (done || some) Modifier.background(colors.mark, shape) else Modifier.border(1.8.dp, colors.soft, shape)), contentAlignment = Alignment.Center) {
        if (done) Symbol(Symbols.Check, size * 3 / 4, colors.onMark)
        else if (some) Box(Modifier.size((size / 2).dp, 2.5.dp).background(colors.onMark, CircleShape))
    }
}
