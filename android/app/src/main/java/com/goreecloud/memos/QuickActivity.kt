package com.goreecloud.memos

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.MAX_LABELS
import com.goreecloud.memos.core.MAX_TITLE
import com.goreecloud.memos.core.arrive
import com.goreecloud.memos.core.labelCounts
import com.goreecloud.memos.ui.BODY
import com.goreecloud.memos.ui.Chip
import com.goreecloud.memos.ui.EditorState
import com.goreecloud.memos.ui.Field
import com.goreecloud.memos.ui.ItemRow
import com.goreecloud.memos.ui.LabelSheet
import com.goreecloud.memos.ui.LocalLabelColors
import com.goreecloud.memos.ui.LocalRecent
import com.goreecloud.memos.ui.MemoSample
import com.goreecloud.memos.ui.MemosTheme
import com.goreecloud.memos.ui.Papers
import com.goreecloud.memos.ui.QuietButton
import com.goreecloud.memos.ui.Recent
import com.goreecloud.memos.ui.Rising
import com.goreecloud.memos.ui.RoundButton
import com.goreecloud.memos.ui.Symbols
import com.goreecloud.memos.ui.TITLE
import com.goreecloud.memos.ui.Type
import com.goreecloud.memos.ui.YellowButton
import com.goreecloud.memos.ui.colors
import com.goreecloud.memos.ui.isDark
import com.goreecloud.memos.ui.labelTint
import kotlinx.coroutines.flow.drop

/** Writes one memo above the home screen, or takes in what another app shares. Nothing is saved before somebody taps Save. */
class QuickActivity : ComponentActivity() {
    private val model: QuickModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Behind the clock there is always the dimmed home screen, so its letters are light.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        model.begin(wish(intent))
        setContent {
            val store = (application as MemosApp).choices
            val choices by store.choices.collectAsState()
            MemosTheme(isDark(choices.look)) { CompositionLocalProvider(LocalLabelColors provides model.labelColors, LocalRecent provides Recent(choices.recent, store::used)) {
                val state = model.editor
                if (state != null) key(state) { Quick(model, state, ::leave, ::open, ::done) }
            } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.again(wish(intent))
    }

    override fun onStart() { super.onStart(); model.back() }
    override fun onStop() { model.keepNow(); super.onStop() }

    private fun wish(intent: Intent): Wish = when (intent.action) {
        Intent.ACTION_SEND -> {
            val got = arrive(intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString() ?: intent.getCharSequenceExtra(Intent.EXTRA_TITLE)?.toString(), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            Wish(got.draft, shared = true, from = sender() ?: got.address?.let { android.net.Uri.parse(it).host?.removePrefix("www.") }, cut = got.cut)
        }
        Go.LIST -> Wish(asList = true)
        else -> Wish()
    }

    /** The name of the app that shared this, when Android lets Memos see it. */
    private fun sender(): String? {
        val app = referrer?.takeIf { it.scheme == "android-app" }?.host ?: return null
        return try { packageManager.getApplicationInfo(app, 0).loadLabel(packageManager).toString().trim().take(40).ifEmpty { null } } catch (_: PackageManager.NameNotFoundException) { null }
    }

    private fun say(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
    private fun leave() { model.leave { kept -> if (kept) say("Kept as a draft"); finishAndRemoveTask() } }
    private fun done(saved: Boolean) { if (saved) say("Saved in Memos"); finishAndRemoveTask() }
    private fun open() {
        val asList = model.editor?.isList == true
        model.handOver { draft ->
            startActivity(if (draft != null) Go.app(this, Go.DRAFT, draft) else Go.app(this, if (asList) Go.LIST else Go.WRITE))
            finishAndRemoveTask()
        }
    }
}

@Composable
private fun Quick(model: QuickModel, state: EditorState, onLeave: () -> Unit, onOpen: () -> Unit, onDone: (Boolean) -> Unit) {
    LaunchedEffect(state) { snapshotFlow { state.draft() }.drop(1).collect(model::keep) }
    val save = { model.save { onDone(true) } }
    if (model.wish.shared) Rising("New memo", colors.paper(state.color), floating = false, onLeave) { Shared(model, state, { model.cancel { onDone(false) } }) { save() } }
    else Rising("New memo", colors.paper(state.color), floating = true, onLeave) { Small(model, state, onOpen) { save() } }
}

@Composable
private fun ColumnScope.Small(model: QuickModel, state: EditorState, onOpen: () -> Unit, onSave: () -> Unit) = Column(Modifier.weight(1f, fill = false).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)) {
    var tooLong by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.background(colors.shade, CircleShape).padding(4.dp).selectableGroup()) {
            for (list in listOf(false, true)) {
                val on = state.isList == list
                Box(
                    Modifier.clip(CircleShape).background(if (!on) Color.Transparent else if (colors.dark) colors.mark else Color.White).selectable(on, role = Role.RadioButton) { if (!on) tooLong = !state.toggleList() }.heightIn(min = 40.dp).padding(horizontal = 17.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (list) "List" else "Text", style = Type.section, color = if (!on) colors.soft else if (colors.dark) colors.onMark else colors.text) }
            }
        }
        Spacer(Modifier.weight(1f))
        RoundButton(Symbols.External, "Open in the full editor", onOpen)
    }
    Column(Modifier.weight(1f, fill = false).padding(top = 14.dp, bottom = 12.dp).verticalScroll(rememberScrollState())) {
        if (!state.isList || state.body.text.isNotEmpty()) Field(state, BODY, state.body, if (state.isList) Type.writing else large, "Write a memo", "", null, MAX_BODY, Modifier.heightIn(min = if (state.isList) 0.dp else 86.dp))
        if (state.isList) for (item in state.items) key(item.id) { ItemRow(state, item) }
    }
    Trouble(if (tooLong) "This text is too long for a checklist." else model.problem)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Papers(state.color, { state.color = it }, Modifier.weight(1f), size = 36, together = true) { MemoSample(state.draft()) { null } }
        Spacer(Modifier.width(14.dp))
        YellowButton("Save", onSave, height = 48)
    }
}

private val large = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun ColumnScope.Shared(model: QuickModel, state: EditorState, onCancel: () -> Unit, onSave: () -> Unit) = Column(Modifier.weight(1f, fill = false).padding(horizontal = 22.dp).padding(bottom = 14.dp)) {
    var labels by rememberSaveable { mutableStateOf(false) }
    // Android 8 puts the cursor into the first field of a new window by itself. The keyboard would come and move every button away.
    val nowhere = remember { FocusRequester() }
    Box(Modifier.size(1.dp).focusRequester(nowhere).focusable().clearAndSetSemantics { })
    LaunchedEffect(Unit) { nowhere.requestFocus() }
    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(34.dp))
        Text("New memo", Modifier.weight(1f).padding(start = 12.dp).semantics { heading() }, style = Type.row.copy(fontWeight = FontWeight.SemiBold))
        model.wish.from?.let { Text("from $it", Modifier.padding(start = 12.dp), style = Type.help, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Field(state, TITLE, state.title, shareTitle, "Title", "", null, MAX_TITLE, onEnter = { state.wanted = BODY })
        Spacer(Modifier.height(6.dp))
        Field(state, BODY, state.body, Type.writing.copy(fontSize = 16.5.sp, lineHeight = 25.sp), "Text", "", null, MAX_BODY)
    }
    val often = remember(model.known, state.labels) { (state.labels + labelCounts(model.known).sortedByDescending { it.second }.map { it.first }).distinct().take(6) }
    Row(Modifier.padding(top = 16.dp, bottom = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (label in often) {
            val on = label in state.labels
            Chip(label, on, { if (on) state.labels -= label else if (state.labels.size < MAX_LABELS) state.labels += label }, background = labelTint(label, colors.shade), tinted = true)
        }
        Box(Modifier.clip(CircleShape).background(colors.shade)) { RoundButton(Symbols.Plus, "Choose or add a label", { labels = true }, size = 18, tint = colors.text) }
    }
    Papers(state.color, { state.color = it }) { MemoSample(state.draft()) { null } }
    Trouble(model.problem)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        QuietButton("Cancel", onCancel)
        Spacer(Modifier.width(10.dp))
        YellowButton("Save", onSave, height = 50)
    }
    if (labels) LabelSheet(state.labels, Board(model.known), { state.labels = it }, model::color) { labels = false }
}

private val shareTitle = TextStyle(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Trouble(text: String?) { if (text != null) Text(text, Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.help, color = colors.danger) }
