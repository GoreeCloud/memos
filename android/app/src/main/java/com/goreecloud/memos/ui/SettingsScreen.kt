package com.goreecloud.memos.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Board
import com.goreecloud.memos.BuildConfig
import com.goreecloud.memos.MemosModel
import com.goreecloud.memos.R
import com.goreecloud.memos.core.RestorePlan
import com.goreecloud.memos.core.SealedBackup
import com.goreecloud.memos.count
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Columns
import com.goreecloud.memos.data.Look
import com.goreecloud.memos.data.Preview
import java.time.LocalDate

private enum class Page(val title: String) { Main("Settings"), Look("Appearance"), Board("Board"), Backup("Backup and restore"), Privacy("Privacy"), About("About") }

@Composable
fun SettingsScreen(model: MemosModel, board: Board, choices: Choices) {
    var page by rememberSaveable { mutableStateOf(Page.Main) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(page != Page.Main) { page = Page.Main }
    Column(Modifier.fillMaxWidth().verticalScroll(remember(page) { androidx.compose.foundation.ScrollState(0) }).statusBarsPadding().padding(horizontal = 22.dp).padding(bottom = 150.dp)) {
        if (page == Page.Main) Spacer(Modifier.height(30.dp)) else RoundButton(Symbols.ArrowLeft, "Back to Settings", { page = Page.Main }, Modifier.padding(top = 10.dp).offset(x = (-12).dp), size = 24, tint = colors.text)
        Text(page.title, Modifier.padding(start = 2.dp, top = 8.dp, bottom = 10.dp).semantics { heading() }, style = Type.page)
        when (page) {
            Page.Main -> {
                LinkRow("Appearance", choices.look.label, if (colors.dark) Symbols.Moon else Symbols.Sun) { page = Page.Look }
                LinkRow("Board", "Memo size, how much shows, labels", Symbols.Memo) { page = Page.Board }
                LinkRow("Backup and restore", "One file for this phone and the web app", Symbols.Shield) { page = Page.Backup }
                LinkRow("Privacy", "Your memos stay on this phone", Symbols.Info) { page = Page.Privacy }
                LinkRow("About", "Version ${BuildConfig.VERSION_NAME}", Symbols.Edit) { page = Page.About }
            }
            Page.Look -> Answers(Look.entries, choices.look, { it.label }) { look -> model.choose { it.copy(look = look) } }
            Page.Board -> {
                LinkRow("Memo size", choices.columns.label) { asking = "columns" }
                LinkRow("How much text shows", choices.preview.label) { asking = "preview" }
                SwitchRow("Ticked items at the bottom", "In every checklist", choices.tickedLast) { on -> model.choose { it.copy(tickedLast = on) } }
                SwitchRow("Labels above the board", "A row to switch between labels. Off, you find them when you tap the search bar.", choices.labelRow) { on -> model.choose { it.copy(labelRow = on) } }
            }
            Page.Backup -> BackupPage(model, board)
            Page.Privacy -> {
                Fact("On this phone only", "Memos has no internet permission. It cannot send anything anywhere by itself. There are no ads, no tracking and no account.")
                Fact("Closed to other apps", "Android keeps your memos in a place that only Memos can open. They are not encrypted a second time, so someone who can unlock your phone can read them.")
                Fact("Not in the cloud backup", "Android does not copy them to a cloud or a new phone. Save a backup file before you change phones or remove Memos.")
            }
            Page.About -> About()
        }
    }
    when (asking) {
        "columns" -> Sheet({ asking = null }) { Answers(Columns.entries, choices.columns, { it.label }) { next -> model.choose { it.copy(columns = next) }; asking = null } }
        "preview" -> Sheet({ asking = null }) { Answers(Preview.entries, choices.preview, { it.label }) { next -> model.choose { it.copy(preview = next) }; asking = null } }
    }
}

@Composable
private fun Fact(title: String, text: String) = Column(Modifier.padding(vertical = 12.dp)) {
    Text(title, Modifier.semantics { heading() }, style = Type.row)
    Text(text, Modifier.padding(top = 4.dp), style = Type.help, color = colors.soft)
}

@Composable
private fun BackupPage(model: MemosModel, board: Board) {
    var secret by remember { mutableStateOf<String?>(null) }
    var protect by rememberSaveable { mutableStateOf(false) }
    var ask by rememberSaveable { mutableStateOf(false) }
    var sealed by remember { mutableStateOf<android.net.Uri?>(null) }
    var result by remember { mutableStateOf<RestorePlan?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to -> if (to != null) model.saveBackup(to, secret); secret = null }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from -> if (from != null) model.readBackup(from, locked = { sealed = from }) { result = it } }
    fun name(end: String) = "memos-${LocalDate.now()}.$end"

    Text("The file holds all memos, their earlier versions and unfinished text. The web app reads it, and this app reads files from the web app.", Modifier.padding(bottom = 6.dp), style = Type.help, color = colors.soft)
    SwitchRow("Protect it with a passphrase", "Without the passphrase, nobody can read the file. Nobody can bring the passphrase back either.", protect) { protect = it }
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        YellowButton("Save a backup", { if (protect) ask = true else save.launch(name("json")) }, enabled = board.memos.isNotEmpty() || board.drafts.isNotEmpty(), height = 48)
        QuietButton("Restore a file", { open.launch(arrayOf("*/*")) })
    }
    Text("Restoring adds what is missing and brings older memos up to date. When a memo changed in both places, you get both.", Modifier.padding(top = 14.dp), style = Type.help, color = colors.soft)

    if (ask) Passphrase("Choose a passphrase", "At least ${SealedBackup.SHORTEST} characters. Four or five words that do not belong together are strong and easy to remember.", "Save the backup", twice = true, { ask = false }) { secret = it; ask = false; save.launch(name("gcmemo")) }
    sealed?.let { from -> Passphrase("This backup is protected", "Type the passphrase that it was saved with.", "Open it", twice = false, { sealed = null }) { typed -> sealed = null; model.readBackup(from, typed) { result = it } } }
    result?.let { plan ->
        Sheet({ result = null }) {
            Text(if (plan.changesAnything) "Your backup is restored" else "Everything was here already", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (plan.added > 0) Text("${count(plan.added)} added", style = Type.row)
                if (plan.updated > 0) Text("${count(plan.updated)} brought up to date", style = Type.row)
                if (plan.copies > 0) Text("${count(plan.copies)} had changed in both places, so you have both now", style = Type.row)
                if (plan.drafts.isNotEmpty()) Text("${plan.drafts.size} unfinished", style = Type.row)
                if (plan.same > 0) Text("${count(plan.same)} were the same or newer here", style = Type.help, color = colors.soft)
            }
            YellowButton("Done", { result = null }, Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun Passphrase(title: String, help: String, button: String, twice: Boolean, onClose: () -> Unit, onReady: (String) -> Unit) = Sheet(onClose) {
    // Not saved with the state of the screen, so it never reaches the disk.
    val one = remember { TextFieldState() }
    val two = remember { TextFieldState() }
    val first = one.text.toString()
    val second = two.text.toString()
    val good = SealedBackup.isGood(first) && (!twice || first == second)
    Text(title, Modifier.semantics { heading() }, style = Type.row)
    Text(text, Modifier.padding(top = 4.dp), style = Type.help, color = colors.soft)
}

@Composable
private fun BackupPage(model: MemosModel, board: Board) {
    var secret by remember { mutableStateOf<String?>(null) }
    var protect by rememberSaveable { mutableStateOf(false) }
    var ask by rememberSaveable { mutableStateOf(false) }
    var sealed by remember { mutableStateOf<android.net.Uri?>(null) }
    var result by remember { mutableStateOf<RestorePlan?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to -> if (to != null) model.saveBackup(to, secret); secret = null }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from -> if (from != null) model.readBackup(from, locked = { sealed = from }) { result = it } }
    fun name(end: String) = "memos-${LocalDate.now()}.$end"

    Text("The file holds all memos, their earlier versions and unfinished text. The web app reads it, and this app reads files from the web app.", Modifier.padding(bottom = 6.dp), style = Type.help, color = colors.soft)
    SwitchRow("Protect it with a passphrase", "Without the passphrase, nobody can read the file. Nobody can bring the passphrase back either.", protect) { protect = it }
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        YellowButton("Save a backup", { if (protect) ask = true else save.launch(name("json")) }, enabled = board.memos.isNotEmpty() || board.drafts.isNotEmpty(), height = 48)
        QuietButton("Restore a file", { open.launch(arrayOf("*/*")) })
    }
    Text("Restoring adds what is missing and brings older memos up to date. When a memo changed in both places, you get both.", Modifier.padding(top = 14.dp), style = Type.help, color = colors.soft)

    if (ask) Passphrase("Choose a passphrase", "At least ${SealedBackup.SHORTEST} characters. Four or five words that do not belong together are strong and easy to remember.", "Save the backup", twice = true, { ask = false }) { secret = it; ask = false; save.launch(name("gcmemo")) }
    sealed?.let { from -> Passphrase("This backup is protected", "Type the passphrase that it was saved with.", "Open it", twice = false, { sealed = null }) { typed -> sealed = null; model.readBackup(from, typed) { result = it } } }
    result?.let { plan ->
        Sheet({ result = null }) {
            Text(if (plan.changesAnything) "Your backup is restored" else "Everything was here already", Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (plan.added > 0) Text("${count(plan.added)} added", style = Type.row)
                if (plan.updated > 0) Text("${count(plan.updated)} brought up to date", style = Type.row)
                if (plan.copies > 0) Text("${count(plan.copies)} had changed in both places, so you have both now", style = Type.row)
                if (plan.drafts.isNotEmpty()) Text("${plan.drafts.size} unfinished", style = Type.row)
                if (plan.same > 0) Text("${count(plan.same)} were the same or newer here", style = Type.help, color = colors.soft)
            }
            YellowButton("Done", { result = null }, Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun Passphrase(title: String, help: String, button: String, twice: Boolean, onClose: () -> Unit, onReady: (String) -> Unit) = Sheet(onClose) {
    // Not saved with the state of the screen, so it never reaches the disk.
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val good = SealedBackup.isGood(first) && (!twice || first == second)
    Text(title, Modifier.semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Text(help, Modifier.padding(top = 4.dp, bottom = 12.dp), style = Type.help, color = colors.soft)
    Secret(one, "Passphrase", !twice)
    if (twice) Secret(two, "The same again", true)
    Text(if (twice && SealedBackup.isGood(first) && second.isNotEmpty() && first != second) "They are not the same yet." else " ", Modifier.padding(start = 6.dp), style = Type.small, color = colors.danger)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        QuietButton("Cancel", onClose)
        YellowButton(button, { onReady(first) }, enabled = good, height = 48)
    }
}

@Composable
private fun Secret(text: TextFieldState, hint: String, last: Boolean) = BasicSecureTextField(
    text, Modifier.padding(bottom = 8.dp).fillMaxWidth().semantics { contentDescription = hint }, inputTransformation = InputTransformation.maxLength(1024), textStyle = Type.row.copy(color = colors.text), cursorBrush = SolidColor(colors.mark),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Done else ImeAction.Next),
    decorator = { field -> Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).background(colors.tonal, RoundedCornerShape(27.dp)).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (text.text.isEmpty()) Text(hint, style = Type.row, color = colors.soft); field() } },
)

@Composable
private fun About() {
    val links = LocalUriHandler.current
    Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(64)
        Column(Modifier.padding(start = 16.dp)) {
            Text("GoreeCloud Memos", style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.15f))
            Text("Capture everything. Remember effortlessly.", style = Type.help, color = colors.soft)
        }
    }
    for ((name, value) in listOf("Version" to BuildConfig.VERSION_NAME, "Channel" to "Development", "License" to "Apache-2.0")) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, Modifier.weight(1f), style = Type.help, color = colors.soft)
        Text(value, style = Type.help)
    }
    Text("This is a development version. It has not been released.", Modifier.padding(vertical = 10.dp), style = Type.help)
    LinkRow("Source on GitHub", "Opens in your browser") { links.openUri("https://github.com/GoreeCloud/memos") }
    LinkRow("Report a problem or suggest a feature", "Opens in your browser") { links.openUri("https://github.com/GoreeCloud/memos/issues") }
    Text("Built with Jetpack Compose, Kotlin (Apache-2.0) and GoreeCloud UI (MIT). Features inspired by Google Keep and Use Memos. No code or artwork from either is included, and Memos is not connected with them.", Modifier.padding(top = 18.dp), style = Type.small, color = colors.soft)
}

/** The approved icon with its own round corners. */
@Composable
fun AppIcon(size: Int) = Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * .23f).dp)).background(colors.brand), contentAlignment = Alignment.Center) {
    Image(painterResource(R.drawable.launcher_foreground), null, Modifier.requiredSize((size * 1.6f).dp))
}
