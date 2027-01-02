package com.goreecloud.memos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.core.Category
import com.goreecloud.memos.core.MemoOrder
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Columns

/** Above the memos, and always in sight: what shows, in which order and how large, one color, and selecting several. */
@Composable
fun BoardTools(showing: String, many: Int, filtered: Boolean, colored: Boolean, columns: Columns, modifier: Modifier, onOrganize: () -> Unit, onAll: () -> Unit, onColumns: () -> Unit, onColor: () -> Unit, onSelect: () -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val narrow = maxWidth < 356.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).shadow(if (colors.dark) 0.dp else 4.dp, CircleShape, ambientColor = Color(0x4023200F), spotColor = Color(0x4023200F)).clip(CircleShape).background(colors.surface).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clip(CircleShape).background(colors.chosen), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clickable(onClickLabel = "Choose what shows", role = Role.Button, onClick = onOrganize).padding(start = 15.dp, end = if (filtered) 4.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(showing, Modifier.weight(1f, fill = false), style = Type.section.copy(fontSize = Type.section.fontSize * 1.07f), color = colors.onChosen, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!narrow) Text("$many", style = Type.section.copy(fontWeight = FontWeight.Medium), color = colors.onChosen, maxLines = 1)
                if (!filtered) Symbol(Symbols.ChevronDown, 16, colors.onChosen)
            }
            if (filtered) RoundButton(Symbols.Close, "Show all memos", onAll, size = 16, tint = colors.onChosen)
        }
        Spacer(Modifier.weight(.001f))
        RoundButton(Symbols.Sort, "Order", onOrganize)
        RoundButton(if (columns == Columns.Wide) Symbols.Columns else Symbols.OneWide, if (columns == Columns.Wide) "Show two beside each other" else "Show one wide", onColumns)
        RoundButton(Symbols.Palette, "Find by color", onColor, on = colored)
        RoundButton(Symbols.Select, "Select several", onSelect)
    }
}

val Category.words get() = when (this) { Category.All -> "All memos"; Category.Pinned -> "Pinned"; Category.Notes -> "Notes"; Category.Checklists -> "Lists"; Category.Unlabeled -> "No label" }
private val MemoOrder.words get() = when (this) { MemoOrder.Newest -> "Newest first"; MemoOrder.Oldest -> "Oldest first"; MemoOrder.Title -> "By name" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrganizeSheet(choices: Choices, category: Category, onCategory: (Category) -> Unit, onChoose: ((Choices) -> Choices) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
        Text("Organize", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
        Part("Show")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (one in Category.entries) Chip(if (one == Category.All) "All" else one.words, one == category, { onCategory(one) }, symbol = Symbols.Check.takeIf { one == category })
        }
        Part("Order")
        Answers(MemoOrder.entries, choices.memoOrder, { it.words }) { order -> onChoose { it.copy(memoOrder = order) } }
        Part("Size")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((one, name) in listOf(Columns.Comfortable to "Two beside each other", Columns.Wide to "One wide", Columns.Compact to "Three small ones")) Chip(name, one == choices.columns, { onChoose { it.copy(columns = one) } }, symbol = if (one == Columns.Wide) Symbols.OneWide else Symbols.Columns)
        }
    }
}

@Composable
private fun Part(text: String) = Text(text, Modifier.padding(top = 20.dp, bottom = 11.dp).semantics { heading() }, style = Type.section, color = colors.soft)

/** Memos that somebody began and did not finish. */
@Composable
fun UnfinishedScreen(model: MemosModel, board: Board, onBack: () -> Unit) = Paged("Unfinished", "Back to Menu", onBack) {
    if (board.ready && board.drafts.isEmpty()) Empty("Nothing is unfinished", "When you leave a memo before it is done, it waits for you here.")
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { for (kept in board.drafts) Unfinished(kept, model) }
}

/** A page with a title. Without [onBack] it is one of the places in the bar. */
@Composable
fun Paged(title: String, back: String = "", onBack: (() -> Unit)? = null, key: Any = title, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(androidx.compose.runtime.remember(key) { androidx.compose.foundation.ScrollState(0) }).statusBarsPadding().padding(horizontal = 22.dp).padding(bottom = 150.dp),
) {
    if (onBack != null) RoundButton(Symbols.ArrowLeft, back, onBack, Modifier.padding(top = 10.dp).offset(x = (-12).dp), size = 24, tint = colors.text) else Spacer(Modifier.padding(top = 30.dp))
    Text(title, Modifier.padding(start = 2.dp, top = 8.dp, bottom = 10.dp).semantics { heading() }, style = Type.page)
    content()
}

/** One line of the menu, with how many memos wait behind it. */
@Composable
fun MenuRow(title: String, help: String, symbol: androidx.compose.ui.graphics.vector.ImageVector, many: Int? = null, onClick: () -> Unit) =
    SettingRow(title, help, Modifier.clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { if (many != null && many > 0) contentDescription = "$title, $many" }, symbol) {
        if (many != null && many > 0) Text("$many", Modifier.padding(end = 14.dp), style = Type.section, color = colors.soft)
        Symbol(Symbols.ChevronRight, 20, colors.soft)
    }
