package com.goreecloud.memos.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.Go
import com.goreecloud.memos.MemosApp
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.boardOrder
import com.goreecloud.memos.core.labelCounts
import com.goreecloud.memos.count
import com.goreecloud.memos.data.Shown
import com.goreecloud.memos.ui.MemosTheme
import com.goreecloud.memos.ui.Rising
import com.goreecloud.memos.ui.Symbol
import com.goreecloud.memos.ui.Symbols
import com.goreecloud.memos.ui.Type
import com.goreecloud.memos.ui.YellowButton
import com.goreecloud.memos.ui.colors
import com.goreecloud.memos.ui.isDark
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Says which memos a widget may show. Until somebody chooses here, it shows none. */
class ChooseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val app = application as MemosApp
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        setResult(Activity.RESULT_CANCELED, answer)
        // Android itself says whose widget this is. The request alone is not enough.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widget)?.provider?.takeIf { it.packageName == packageName }?.className
        if (provider != ListWidget::class.java.name && provider != BoardWidget::class.java.name) return finish()

        fun done(choose: () -> Unit) {
            choose()
            setResult(Activity.RESULT_OK, answer)
            app.scope.launch { Widgets.draw(app) }
            finish()
        }
        setContent {
            val choices by app.choices.choices.collectAsState()
            val memos by produceState<List<Memo>?>(null) { value = withContext(app.lane) { try { app.store.all().filter { it.status == Status.Active }.sortedWith(boardOrder) } catch (_: Exception) { emptyList() } } }
            MemosTheme(isDark(choices.look)) {
                val all = memos ?: return@MemosTheme
                if (provider == ListWidget::class.java.name) ChooseList(all, app.widgetChoices.list(widget), ::finish, { startActivity(Go.sheet(this, true)); finish() }) { memo -> done { app.widgetChoices.chooseList(widget, memo.id) } }
                else ChooseBoard(all, app.widgetChoices.board(widget), ::finish) { shown -> done { app.widgetChoices.chooseBoard(widget, shown) } }
            }
        }
    }
}

@Composable
private fun Head(title: String, help: String) {
    Text(title, Modifier.padding(horizontal = 22.dp).semantics { heading() }, style = Type.thought.copy(fontSize = Type.thought.fontSize * 1.2f))
    Text(help, Modifier.padding(horizontal = 22.dp).padding(top = 4.dp, bottom = 10.dp), style = Type.help, color = colors.soft)
}

@Composable
private fun ChooseList(memos: List<Memo>, chosen: String?, onLeave: () -> Unit, onWrite: () -> Unit, onChoose: (Memo) -> Unit) = Rising("Choose a list", colors.surface, floating = false, onLeave) {
    val lists = memos.filter { it.items.isNotEmpty() }
    if (lists.isEmpty()) {
        Head("You have no list yet", "Write one, then choose it here.")
        YellowButton("Write a list", onWrite, Modifier.padding(horizontal = 22.dp).padding(top = 8.dp, bottom = 22.dp))
        return@Rising
    }
    Head("Which list?", "Everybody who sees your home screen can read it.")
    LazyColumn(Modifier.selectableGroup().padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
        items(lists, key = { it.id }) { memo ->
            Answer(memo.name, "${memo.done} of ${memo.items.size} done", memo.id == chosen, { onChoose(memo) }) { Box(Modifier.size(34.dp).background(colors.paper(memo.color), RoundedCornerShape(11.dp)).border(1.3.dp, colors.outline, RoundedCornerShape(11.dp))) }
        }
    }
}

@Composable
private fun ChooseBoard(memos: List<Memo>, chosen: Shown?, onLeave: () -> Unit, onChoose: (Shown) -> Unit) = Rising("Choose memos", colors.surface, floating = false, onLeave) {
    val labels = labelCounts(memos)
    Head("Which memos?", "Everybody who sees your home screen can read them. New ones of the same kind show up by themselves.")
    LazyColumn(Modifier.selectableGroup().padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
        item { Choice(Symbols.Pinned, "Pinned", memos.count { it.pinned }, chosen == Shown.Pinned) { onChoose(Shown.Pinned) } }
        items(labels, key = { "label:" + it.first }) { (label, many) -> Choice(Symbols.Tag, label, many, chosen == Shown.Label(label)) { onChoose(Shown.Label(label)) } }
        item { Choice(Symbols.Memo, "All memos", memos.size, chosen == Shown.All) { onChoose(Shown.All) } }
    }
}

@Composable
private fun Choice(symbol: ImageVector, name: String, many: Int, on: Boolean, onClick: () -> Unit) = Answer(name, count(many), on, onClick) { Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { Symbol(symbol, 23, colors.soft) } }

@Composable
private fun Answer(name: String, help: String, on: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(18.dp)).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    picture()
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(name, style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(help, style = Type.small.copy(fontSize = Type.small.fontSize * 1.08f), color = colors.soft)
    }
    if (on) Symbol(Symbols.Check, 22, colors.mark)
}
