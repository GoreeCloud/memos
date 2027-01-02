package com.goreecloud.memos.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.Found
import com.goreecloud.memos.core.Line
import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.MAX_ITEM
import com.goreecloud.memos.core.MAX_ITEMS
import com.goreecloud.memos.core.addItems
import com.goreecloud.memos.core.addText
import com.goreecloud.memos.core.asLines
import com.goreecloud.memos.core.asText
import com.goreecloud.memos.core.looksLikeList
import com.goreecloud.memos.core.offered
import com.goreecloud.memos.data.PhotoProblem
import com.goreecloud.memos.data.PhotoRead
import com.goreecloud.memos.data.PhotoReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class FoundLine(val goesOn: Boolean, text: String) { val field = TextFieldState(text); val text get() = field.text.toString() }

/** What was found in a photo, before any of it goes into the memo. */
class PhotoFound(val picture: Bitmap, val turns: Int, val all: List<Found>, lines: List<Line>, asList: Boolean) {
    val lines = mutableStateListOf<FoundLine>().apply { addAll(lines.map { FoundLine(it.goesOn, it.text) }) }
    val field = TextFieldState(asText(lines))
    private val text get() = field.text.toString()
    var asList by mutableStateOf(asList)
        private set

    private fun now() = lines.map { Line(it.text, it.goesOn) }

    /** Both ways of keeping it show the same words, also after a correction. */
    fun keepAs(list: Boolean) {
        if (list == asList) return
        if (!list) field.setTextAndPlaceCursorAtEnd(asText(now()))
        else if (text != asText(now())) { lines.clear(); lines.addAll(asLines(text).map { FoundLine(it.goesOn, it.text) }) }
        asList = list
    }

    val count get() = if (asList) lines.count { it.text.isNotBlank() } else asLines(text).size
    fun into(draft: Draft): Draft? = if (count == 0) null else if (asList) addItems(draft, now()) else addText(draft, text)
}

/** A photo on its way into the memo that is open. It goes on while the phone is turned. */
class PhotoWork(private val reader: PhotoReader, private val scope: CoroutineScope) {
    var open by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
    var found by mutableStateOf<PhotoFound?>(null)
        private set
    private var job: Job? = null

    // A photo that was left behind when the phone ended Memos.
    init { scope.launch(Dispatchers.IO) { reader.forget() } }

    fun start() { problem = null; open = true }
    fun place() = reader.place()
    fun end() { job?.cancel(); job = null; open = false; reading = false; found = null; problem = null }
    fun forget() = reader.forget()

    fun read(state: EditorState, how: suspend PhotoReader.() -> PhotoRead) {
        job?.cancel()
        open = true; reading = true; problem = null
        job = scope.launch {
            try {
                val read = reader.how()
                val now = state.written()
                val lines = offered(read.lines, now.title)
                if (lines.isEmpty()) throw PhotoProblem("No words were found in this photo. Printed words in good light are read best.")
                found = PhotoFound(read.picture, read.turns, read.lines, lines, now.items.any { it.text.isNotBlank() } || looksLikeList(lines.joinToString("\n") { it.text }))
                open = false
            } catch (trouble: PhotoProblem) { found = null; open = true; problem = trouble.message }
            reading = false
        }
    }
}

/** The ways to get a photo. The camera and the gallery are other apps, so Memos needs no permission for either. */
class PhotoWays(val take: () -> Unit, val choose: () -> Unit)

@Composable
fun rememberPhotoWays(state: EditorState, work: PhotoWork): PhotoWays {
    val camera = rememberLauncherForActivityResult(TakePicture()) { done -> if (done) work.read(state) { readTaken() } else work.forget() }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { chosen -> if (chosen != null) work.read(state) { read(chosen) } }
    return remember(work, camera, gallery) {
        PhotoWays(
            { try { camera.launch(work.place()) } catch (_: ActivityNotFoundException) { work.problem = "This phone has no camera app. Choose a photo instead." } catch (_: SecurityException) { work.problem = "The camera could not be opened. Choose a photo instead." } },
            { try { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } catch (_: ActivityNotFoundException) { work.problem = "This phone has no app to choose a photo with." } },
        )
    }
}

@Composable
fun PhotoSheet(work: PhotoWork, ways: PhotoWays) = Sheet(work::end) {
    Text("Text from a photo", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Spacer(Modifier.height(14.dp))
    if (work.reading) Reading()
    else {
        work.problem?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = 14.dp).background(colors.chosen, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.help, color = colors.onChosen) }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Way(Symbols.Camera, "Take a photo", true, Modifier.weight(1f), ways.take)
            Way(Symbols.Picture, "Choose a photo", false, Modifier.weight(1f), ways.choose)
        }
        Row(Modifier.padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(Symbols.Lock, 22, colors.soft)
            Text("Your phone reads the photo by itself. It is not sent anywhere.", Modifier.padding(start = 13.dp), style = Type.help, color = colors.soft)
        }
    }
}

@Composable
private fun Way(symbol: ImageVector, text: String, first: Boolean, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.fillMaxHeight().heightIn(min = 118.dp).clip(RoundedCornerShape(26.dp)).background(if (first) colors.brand else colors.tonal).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    Symbol(symbol, 32, if (first) colors.onBrand else colors.text)
    Text(text, Modifier.padding(top = 10.dp), style = Type.button, color = if (first) colors.onBrand else colors.text, textAlign = TextAlign.Center)
}

/** A page that a yellow line goes over. Without animations the line stands still. */
@Composable
private fun Reading() = Column(Modifier.fillMaxWidth().padding(vertical = 18.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
    val look = colors
    val at by rememberInfiniteTransition(label = "reading").animateFloat(.08f, .92f, infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Reverse), label = "line")
    Canvas(Modifier.size(92.dp, 94.dp)) {
        val side = 8.dp.toPx()
        drawRoundRect(look.tonal, Offset(side, 0f), Size(size.width - 2 * side, size.height), CornerRadius(12.dp.toPx()))
        listOf(.47f, .63f, .55f, .37f).forEachIndexed { i, wide -> drawRoundRect(look.outline, Offset(side + 14.dp.toPx(), (20 + 16 * i).dp.toPx()), Size((size.width - 2 * side) * wide, 5.dp.toPx()), CornerRadius(3.dp.toPx())) }
        drawRoundRect(look.brand, Offset(0f, size.height * at), Size(size.width, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
    Text("Reading your photo…", Modifier.padding(top = 18.dp), style = Type.button)
}

@Composable
fun FoundScreen(state: EditorState, work: PhotoWork, found: PhotoFound, onAdd: (Draft, String) -> Unit) {
    val focus = LocalFocusManager.current
    BackHandler { work.end() }
    val next = found.into(state.written())
    Column(Modifier.fillMaxSize().background(colors.canvas).clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus() }.statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Symbols.ArrowLeft, "Back to the memo", { work.end() }, size = 24, tint = colors.text)
            Text("Found in your photo", Modifier.padding(start = 2.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.15f))
        }
        Column(Modifier.widthIn(max = 760.dp).weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Photo(found, Modifier.fillMaxWidth().height(296.dp).clip(RoundedCornerShape(26.dp)).background(colors.tonal))
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (found.asList) "${found.count} of ${found.all.size} ${if (found.all.size == 1) "line" else "lines"}" else "", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.help, color = colors.soft)
                Row(Modifier.selectableGroup().background(colors.tonal, CircleShape).padding(4.dp)) { Kept(Symbols.Checklist, "List", found.asList) { found.keepAs(true) }; Kept(Symbols.Memo, "Text", !found.asList) { found.keepAs(false) } }
            }
            Column(Modifier.fillMaxWidth().shadow(if (colors.dark) 0.dp else 5.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x3023200F), spotColor = Color(0x3023200F)).background(colors.surface, RoundedCornerShape(24.dp)).padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)) {
                if (!found.asList) Words(found.field, MAX_BODY, "Text", false, Modifier.fillMaxWidth().heightIn(min = 180.dp).padding(end = 12.dp, top = 8.dp, bottom = 8.dp))
                else if (found.lines.isEmpty()) Text("Every line was left out.", Modifier.padding(vertical = 12.dp), style = Type.help, color = colors.soft)
                else found.lines.toList().forEachIndexed { i, line -> key(line) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(21.dp).border(2.dp, colors.soft, RoundedCornerShape(7.dp)))
                        Words(line.field, MAX_ITEM, "Line ${i + 1}", true, Modifier.weight(1f).padding(start = 13.dp, top = 8.dp, bottom = 8.dp))
                        RoundButton(Symbols.Close, "Leave out line ${i + 1}", { found.lines.remove(line) }, size = 18)
                    }
                } }
            }
            if (next == null && found.count > 0) Text(if (found.asList) "A memo can hold $MAX_ITEMS items. Leave some lines out, or keep it as text." else "This is more than one memo can hold.", Modifier.padding(start = 4.dp, top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.help, color = colors.danger)
        }
        Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            QuietButton("Another photo", { work.end(); work.start() })
            YellowButton("Add to memo", { if (next != null) onAdd(next, if (found.asList) "${found.count} ${if (found.count == 1) "item" else "items"} added from your photo" else "Text added from your photo") }, Modifier.padding(start = 4.dp), enabled = next != null, height = 52)
        }
    }
}

@Composable
private fun Words(text: TextFieldState, most: Int, label: String, oneLine: Boolean, modifier: Modifier) = BasicTextField(
    text, modifier.semantics { contentDescription = label }, inputTransformation = remember(most, oneLine) { Limit(most, if (oneLine) ({ }) else null) }, textStyle = Type.writing.copy(color = colors.text), cursorBrush = SolidColor(colors.mark), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
)

@Composable
private fun Kept(symbol: ImageVector, text: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(if (on) colors.surface else Color.Transparent).selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = 40.dp).padding(start = 13.dp, end = 17.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Symbol(symbol, 18, if (on) colors.text else colors.soft)
    Text(text, Modifier.padding(start = 7.dp), style = Type.section, color = if (on) colors.text else colors.soft)
}

/** The photo upright, moved so that everything that was found is in sight and marked. */
@Composable
private fun Photo(found: PhotoFound, modifier: Modifier) {
    val image = remember(found) { found.picture.asImageBitmap() }
    val mark = colors.brand
    Canvas(modifier.semantics { contentDescription = "Your photo, with the lines that were found"; role = Role.Image }) {
        val sideways = found.turns % 2 == 1
        val wide = (if (sideways) image.height else image.width).toFloat()
        val high = (if (sideways) image.width else image.height).toFloat()
        val space = maxOf(wide, high) * .03f
        val left = maxOf(0f, found.all.minOf { it.left } - space)
        val top = maxOf(0f, found.all.minOf { it.top } - space)
        val right = minOf(wide, found.all.maxOf { it.right } + space)
        val bottom = minOf(high, found.all.maxOf { it.bottom } + space)
        val by = minOf(size.width / maxOf(1f, right - left), size.height / maxOf(1f, bottom - top))
        withTransform({
            translate((size.width - (right - left) * by) / 2 - left * by, (size.height - (bottom - top) * by) / 2 - top * by)
            scale(by, by, Offset.Zero)
        }) {
            withTransform({
                when (found.turns) { 1 -> translate(wide, 0f); 2 -> translate(wide, high); 3 -> translate(0f, high) }
                rotate(90f * found.turns, Offset.Zero)
            }) { drawImage(image) }
            for (line in found.all) {
                val room = minOf(line.bottom - line.top, line.right - line.left) * .18f
                drawRoundRect(mark, Offset(line.left - room, line.top - room), Size(line.right - line.left + 2 * room, line.bottom - line.top + 2 * room), CornerRadius(2 * room), alpha = .34f, blendMode = BlendMode.Multiply)
            }
        }
    }
}
