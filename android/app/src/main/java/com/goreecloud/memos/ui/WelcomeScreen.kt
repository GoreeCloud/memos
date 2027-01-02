package com.goreecloud.memos.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.R
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Columns
import com.goreecloud.memos.data.Look
import com.goreecloud.memos.widget.BoardWidget
import com.goreecloud.memos.widget.ListWidget
import com.goreecloud.memos.widget.WriteWidget
import kotlinx.coroutines.delay

const val SETUP_STEPS = 4

/** Whether the clock above the picture of this step needs light letters. */
fun lightClock(step: Int, dark: Boolean) = dark && step != 0 && step != 3

private val headline = TextStyle(fontSize = 31.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.025).em)
private val lead = TextStyle(fontSize = 16.5.sp, lineHeight = 24.sp)

/** Setup. It asks for nothing, can be left at once, and every choice shows in the picture above it. */
@Composable
fun WelcomeScreen(model: MemosModel, choices: Choices, step: Int, empty: Boolean, onStep: (Int) -> Unit) {
    fun end(writing: Boolean) { model.choose { it.copy(welcomed = true) }; onStep(0); if (writing && empty) model.write() }
    BackHandler(step > 0) { onStep(step - 1) }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.canvas)) {
        // On its side, a phone has no room for the picture above the words.
        val beside = maxWidth > maxHeight && maxHeight < 560.dp
        val picture = @Composable { modifier: Modifier ->
            AnimatedContent(step, modifier.clearAndSetSemantics { }, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "picture") { now -> if (now == 2) HomeScene() else BoardScene(now, choices.columns) }
        }
        val words = @Composable { modifier: Modifier ->
            Column(modifier.background(colors.canvas)) {
                Column(Modifier.weight(1f).verticalScroll(remember(step) { androidx.compose.foundation.ScrollState(0) }).padding(horizontal = 26.dp).padding(top = 30.dp, bottom = 16.dp)) {
                    when (step) {
                        0 -> Head("Capture everything.\nRemember effortlessly.", "Write a thought, a list or a link, and it takes its place on your board.")
                        1 -> {
                            Head("Make it yours", "The board changes as you choose. You can change it again in Settings.")
                            Choose("Look", listOf(Look.System to "Like the phone", Look.Light to "Light", Look.Dark to "Dark"), choices.look) { look -> model.choose { it.copy(look = look) } }
                            Choose("Memos", listOf(Columns.Compact to "Small", Columns.Comfortable to "Medium", Columns.Wide to "Wide"), choices.columns) { size -> model.choose { it.copy(columns = size) } }
                        }
                        2 -> {
                            Head("On your home screen", "Write and tick without opening Memos. They show nothing private until you choose.")
                            Widgets()
                        }
                        else -> {
                            Head("Your memos stay with you", null)
                            Known(Symbols.Lock, "Only on this phone", "No account and no permission. Memos cannot even reach the internet.")
                            Known(Symbols.Archive, "Save a backup now and then", "Without one, memos are gone when the phone is lost or Memos is removed.")
                            Restoring(model) { open ->
                                Row(Modifier.padding(top = 10.dp).offset(x = (-8).dp).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = open).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Symbol(Symbols.Restore, 23, colors.mark)
                                    Text("Bring in a backup", Modifier.padding(start = 16.dp), style = Type.row.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline), color = colors.mark)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.navigationBarsPadding().padding(start = 26.dp, end = 20.dp, top = 6.dp, bottom = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Step ${step + 1} of $SETUP_STEPS" }, verticalAlignment = Alignment.CenterVertically) {
                        for (i in 0 until SETUP_STEPS) Box(Modifier.padding(end = 4.dp).size(14.dp, 5.dp).background(if (i <= step) colors.mark else colors.line, CircleShape))
                        // The lines before it say the same, so very large letters leave the number out.
                        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.4f) Text("${step + 1} of $SETUP_STEPS", Modifier.padding(start = 6.dp).clearAndSetSemantics { }, style = Type.help.copy(fontSize = 14.sp), color = colors.soft, maxLines = 1)
                    }
                    QuietButton(if (step == 0) "Skip" else "Back", { if (step == 0) end(false) else onStep(step - 1) }, color = colors.soft)
                    YellowButton(if (step == SETUP_STEPS - 1) "Start writing" else "Next", { if (step == SETUP_STEPS - 1) end(true) else onStep(step + 1) }, height = 50)
                }
            }
        }
        if (beside) Row(Modifier.fillMaxSize()) { picture(Modifier.weight(.42f).fillMaxHeight()); words(Modifier.weight(.58f).fillMaxHeight().statusBarsPadding()) }
        // Large letters need the room more than the picture does.
        else Column(Modifier.fillMaxSize()) { val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f; picture(Modifier.weight(if (large) .26f else .46f).fillMaxWidth()); words(Modifier.weight(if (large) .74f else .54f).fillMaxWidth()) }
    }
}

@Composable
private fun Head(title: String, text: String?) {
    Text(title, Modifier.semantics { heading() }, style = headline)
    if (text != null) Text(text, Modifier.padding(top = 10.dp), style = lead, color = colors.soft)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choose(title: String, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    Text(title, Modifier.padding(top = 18.dp, bottom = 8.dp).semantics { heading() }, style = Type.section.copy(fontSize = 15.sp))
    FlowRow(Modifier.background(colors.tonal, RoundedCornerShape(26.dp)).padding(4.dp).selectableGroup()) {
        for ((value, name) in options) {
            val on = value == chosen
            Box(
                Modifier.then(if (on) Modifier.shadow(if (colors.dark) 0.dp else 2.dp, CircleShape) else Modifier).clip(CircleShape).background(if (on) if (colors.dark) colors.canvas else colors.surface else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.heightIn(min = 44.dp).padding(horizontal = 17.dp),
                contentAlignment = Alignment.Center,
            ) { Text(name, style = Type.section.copy(fontSize = 15.sp), color = if (on) colors.text else colors.soft) }
        }
    }
}

@Composable
private fun Known(symbol: ImageVector, title: String, text: String) = Row(Modifier.padding(top = 18.dp)) {
    Symbol(symbol, 23, colors.mark)
    Column(Modifier.padding(start = 16.dp)) {
        Text(title, style = Type.row.copy(fontWeight = FontWeight.SemiBold))
        Text(text, Modifier.padding(top = 1.dp), style = Type.help, color = colors.soft)
    }
}

// Widgets

private fun placed(context: Context, type: Class<*>) = AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, type))?.isNotEmpty() == true

@Composable
private fun Widgets() {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    val able = remember { manager?.isRequestPinAppWidgetSupported == true }
    val all = listOf(Triple(Symbols.Edit, "Quick capture", WriteWidget::class.java), Triple(Symbols.Checklist, "Checklist", ListWidget::class.java), Triple(Symbols.Memo, "Board", BoardWidget::class.java))
    var there by remember { mutableStateOf(all.map { placed(context, it.third) }) }
    // The home screen asks in a window of its own and does not say how it ended.
    LaunchedEffect(Unit) { while (true) { delay(800); there = all.map { placed(context, it.third) } } }
    Column(Modifier.padding(top = 8.dp)) {
        all.forEachIndexed { i, (symbol, name, type) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(symbol, 22, colors.mark)
                Text(name, Modifier.weight(1f).padding(horizontal = 14.dp), style = Type.row)
                if (there[i]) {
                    Symbol(Symbols.Check, 18, colors.soft)
                    Text("Added", Modifier.padding(start = 6.dp), style = Type.help, color = colors.soft)
                } else if (able) Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { manager?.requestPinAppWidget(ComponentName(context, type), null, null) }.semantics { contentDescription = "Add: $name" }, contentAlignment = Alignment.Center,
                ) { Box(Modifier.heightIn(min = 38.dp).background(colors.chosen, CircleShape).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text("Add", style = Type.button.copy(fontSize = 14.5.sp), color = colors.onChosen) } }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        }
        if (!able) Text("Touch and hold your home screen, then choose Widgets and Memos.", Modifier.padding(top = 12.dp), style = Type.help, color = colors.soft)
    }
}

// The pictures. They are made of the same papers and letters as the real board.

@Composable
private fun Note(paper: Paper, title: String, text: String = "", items: List<Pair<String, Boolean>> = emptyList(), top: Int = 14) = Column(
    Modifier.shadow(if (colors.dark) 0.dp else 5.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x593C2800), spotColor = Color(0x593C2800)).background(colors.paper(paper), RoundedCornerShape(20.dp)).fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = top.dp, bottom = 14.dp),
) {
    Text(title, style = if (text.isEmpty() && items.isEmpty() && top == 14) Type.thought else Type.tileTitle)
    if (text.isNotEmpty()) Text(text, Modifier.padding(top = 3.dp), style = Type.tile)
    for ((name, done) in items) Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Tick(done, 18)
        Text(name, Modifier.padding(start = 9.dp), style = Type.tile.copy(textDecoration = if (done) TextDecoration.LineThrough else null), color = if (done) colors.soft else colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BoardScene(step: Int, columns: Columns) {
    val width by animateDpAsState(when (columns) { Columns.Compact -> 132.dp; Columns.Comfortable -> 200.dp; Columns.Wide -> 340.dp }, label = "width")
    Box(Modifier.fillMaxSize().clipToBounds().background(if (step != 1) colors.brand else if (colors.dark) Color(0xFF0F0E0B) else colors.tonal)) {
        Row(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(x = 22.dp, y = (-26).dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.requiredWidth(width), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(Paper.Green, "Garden plan", top = 88)
                Box {
                    Note(Paper.Neutral, "Groceries", items = listOf("Eggs" to false, "Lemons" to false, "Coffee beans" to false, "Oat milk" to true))
                    Box(Modifier.align(Alignment.TopCenter).offset(y = (-13).dp).size(26.dp).drawBehind { drawCircle(Color(0x33501400), size.width / 2, center + Offset(0f, 3.dp.toPx())); drawCircle(pinRed); drawCircle(pinShine, size.width * .13f, Offset(size.width * .33f, size.height * .33f)) })
                }
                Note(Paper.Rose, "Ask Ana about the garden key")
                Note(Paper.Sand, "Tea", "Two boxes")
            }
            Column(Modifier.requiredWidth(width).offset(y = (-14).dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(Paper.Sky, "Cabin weekend", top = 82)
                Note(Paper.Neutral, "Call the dentist before Tuesday")
                Note(Paper.Lavender, "Podcast idea", "One object, one person who fixes it.")
                Note(Paper.Green, "Books", items = listOf("Piranesi" to false, "The Hobbit" to true))
            }
            Column(Modifier.requiredWidth(width).offset(y = (-34).dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(Paper.Sand, "Birthday", top = 90)
                Note(Paper.Rose, "Paint", "Two liters of white for the hall")
                Note(Paper.Neutral, "Packing", items = listOf("Rain shell" to false, "Headlamp" to false))
                Note(Paper.Sky, "Water the ferns on Sunday")
            }
        }
    }
}

@Composable
private fun HomeScene() = Box(Modifier.fillMaxSize().clipToBounds().background(Brush.verticalGradient(if (colors.dark) listOf(Color(0xFF10182B), Color(0xFF2A2F52), Color(0xFF554064)) else listOf(Color(0xFF9FD0EA), Color(0xFFD3E6E6), Color(0xFFFBE3BD))))) {
    Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().widthIn(max = 460.dp).padding(horizontal = 24.dp).padding(top = 18.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
        Row(Modifier.fillMaxWidth().height(72.dp).background(colors.brand, CircleShape).padding(start = 22.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(Symbols.Edit, 23, colors.onBrand)
            Text("Write a memo", Modifier.weight(1f).padding(start = 12.dp), style = Type.row.copy(fontSize = 17.5.sp, fontWeight = FontWeight.SemiBold), color = colors.onBrand, maxLines = 1)
            Box(Modifier.size(54.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { Symbol(Symbols.Checklist, 25, Color(0xFF3A2A00)) }
        }
        Row(Modifier.padding(top = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(.57f).requiredHeight(202.dp).background(colors.paper(Paper.Green), RoundedCornerShape(28.dp)).padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Groceries", Modifier.weight(1f), style = Type.thought, maxLines = 1)
                    Box(Modifier.size(36.dp).background(colors.shade, CircleShape), contentAlignment = Alignment.Center) { Symbol(Symbols.Plus, 21) }
                }
                Box(Modifier.padding(top = 9.dp, bottom = 4.dp).fillMaxWidth().height(5.dp).background(colors.shade, CircleShape)) { Box(Modifier.fillMaxWidth(.4f).height(5.dp).background(colors.mark, CircleShape)) }
                for (name in listOf("Eggs", "Lemons", "Olive oil")) Row(Modifier.height(38.dp), verticalAlignment = Alignment.CenterVertically) { Tick(false, 21); Text(name, Modifier.padding(start = 12.dp), style = Type.row.copy(fontWeight = FontWeight.Normal), maxLines = 1) }
            }
            Column(Modifier.weight(.43f).requiredHeight(202.dp).background(colors.canvas, RoundedCornerShape(28.dp)).padding(start = 10.dp, end = 10.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.padding(start = 4.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.logo), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Pinned", style = Type.section, maxLines = 1)
                }
                for ((paper, name) in listOf(Paper.Sky to "Cabin weekend", Paper.Sand to "Call the dentist", Paper.Lavender to "Books", Paper.Rose to "Birthday"))
                    Text(name, Modifier.fillMaxWidth().background(colors.paper(paper), RoundedCornerShape(12.dp)).padding(horizontal = 11.dp, vertical = 8.dp), style = Type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
