package com.goreecloud.memos

import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.goreecloud.memos.core.isMemoId
import com.goreecloud.memos.ui.AnalyticsScreen
import com.goreecloud.memos.ui.BoardScreen
import com.goreecloud.memos.ui.DashboardScreen
import com.goreecloud.memos.ui.EditorScreen
import com.goreecloud.memos.ui.LabelsScreen
import com.goreecloud.memos.ui.LocalLabelColors
import com.goreecloud.memos.ui.LocalRecent
import com.goreecloud.memos.ui.MemosTheme
import com.goreecloud.memos.ui.MenuScreen
import com.goreecloud.memos.ui.Place
import com.goreecloud.memos.ui.QuietButton
import com.goreecloud.memos.ui.Recent
import com.goreecloud.memos.ui.SearchScreen
import com.goreecloud.memos.ui.SettingsScreen
import com.goreecloud.memos.ui.Type
import com.goreecloud.memos.ui.UnfinishedScreen
import com.goreecloud.memos.ui.colors
import com.goreecloud.memos.ui.WelcomeScreen
import com.goreecloud.memos.ui.lightClock
import com.goreecloud.memos.ui.isDark
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val model: MemosModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After turning the phone, the same request is still there. It was already done.
        if (savedInstanceState == null) { model.begun = startOfThis(); follow(intent) }
        setContent { Memos(model) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        follow(intent)
    }

    /** When the app itself was started for this page, waiting began with it. */
    private fun startOfThis(): Long {
        val now = SystemClock.elapsedRealtime()
        return Process.getStartElapsedRealtime().takeIf { now - it < 3_000 } ?: now
    }

    /** Opened from a widget or the small sheet. Another app could ask for the same, so this only ever opens something. */
    private fun follow(intent: Intent) {
        // Opened again from the list of recent apps, Android repeats the last request.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val id = intent.data?.lastPathSegment?.takeIf(::isMemoId)
        when (intent.action) {
            Go.MEMO -> id?.let { model.openMemo(it) }
            Go.ADD -> id?.let { model.openMemo(it, adding = true) }
            Go.DRAFT -> id?.let(model::openDraft)
            Go.WRITE -> model.startWriting(false)
            Go.LIST -> model.startWriting(true)
        }
    }
}

@Composable
private fun ComponentActivity.Memos(model: MemosModel) {
    val board by model.board.collectAsState()
    val choices by model.choices.collectAsState()
    val writing by model.writing.collectAsState()
    val dark = isDark(choices.look)
    var place by rememberSaveable { mutableStateOf(Place.Dashboard) }
    var label by rememberSaveable { mutableStateOf<String?>(null) }
    fun go(to: Place, with: String? = null) { place = to; label = with }
    var filters by rememberSaveable { mutableStateOf(false) }
    val told = remember { SnackbarHostState() }
    // Setup waits when somebody came to write something, for example from a widget.
    var step by rememberSaveable { mutableIntStateOf(0) }
    val setup = !choices.welcomed && writing == null
    // The clock is dark on the yellow of the Dashboard and of Analytics, also in the dark theme.
    val clock = if (setup) lightClock(step, dark) else dark && !((place == Place.Analytics || place == Place.Dashboard) && writing == null)
    LaunchedEffect(board.ready, setup) { if (board.ready && !setup) { withFrameNanos { }; model.opened() } }
    // The clock and the battery stay readable when Memos looks different from the phone.
    LaunchedEffect(dark, clock) {
        fun style(light: Boolean) = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { light }
        enableEdgeToEdge(style(clock), style(dark))
    }
    LaunchedEffect(model) {
        // A new message replaces the old one at once.
        model.notices.collectLatest { notice ->
            val result = told.showSnackbar(notice.text, if (notice.undo != null) "Undo" else null, duration = if (notice.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
        }
    }
    MemosTheme(dark) { CompositionLocalProvider(LocalLabelColors provides board.labelColors, LocalRecent provides Recent(choices.recent, model::used)) {
        if (setup) {
            WelcomeScreen(model, choices, step, board.ready && board.memos.isEmpty(), onStep = { step = it; go(Place.Dashboard) })
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 16.dp), contentAlignment = Alignment.TopCenter) { SnackbarHost(told) { data -> Message(data.visuals.message, data.visuals.actionLabel) { data.performAction() } } }
            return@CompositionLocalProvider
        }
        // The board keeps its place, its search and its label while a memo is open.
        val kept = rememberSaveableStateHolder()
        AnimatedContent(
            writing, contentKey = { it?.key }, label = "page",
            transitionSpec = {
                if (targetState == null && model.landing.value != null && place == Place.Memos) {
                    // The words of the page fade while its paper is already on the way to the board.
                    ContentTransform(EnterTransition.None, fadeOut(tween(140)), targetContentZIndex = -1f)
                } else (fadeIn() + slideInVertically { it / 12 }) togetherWith (fadeOut() + slideOutVertically { it / 12 })
            },
        ) { session ->
            if (session != null) EditorScreen(model, session, board, choices)
            else kept.SaveableStateProvider("board") { BoardScreen(model, board, choices, dark, place, label, { label = it }, page = {
                when (place) {
                    Place.Dashboard -> DashboardScreen(model, board, choices, onSearch = { filters = it; go(Place.Search) }) { to, pinned -> if (pinned) model.choose { it.copy(pinsFolded = false) }; go(to) }
                    Place.Search -> SearchScreen(model, board, filters) { go(Place.Dashboard) }
                    Place.Labels -> LabelsScreen(model, board) { go(Place.Memos, it) }
                    Place.Unfinished -> UnfinishedScreen(model, board) { go(Place.Menu) }
                    Place.Settings -> SettingsScreen(model, choices, ::go)
                    Place.Analytics -> AnalyticsScreen(model) { go(Place.Settings) }
                    else -> MenuScreen(model, board, choices, ::go)
                }
            }, onPlace = ::go) { SnackbarHost(told) { data -> Message(data.visuals.message, data.visuals.actionLabel) { data.performAction() } } } }
        }
        if (writing != null) Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) { SnackbarHost(told) { data -> Message(data.visuals.message, data.visuals.actionLabel) { data.performAction() } } }
    } }
}

@Composable
private fun Message(text: String, action: String?, onAction: () -> Unit) = Row(
    Modifier.padding(horizontal = 16.dp).background(if (colors.dark) colors.text else colors.onBrand.copy(red = .13f, green = .12f, blue = .06f), CircleShape).heightIn(min = 48.dp).padding(start = 20.dp, end = if (action == null) 20.dp else 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f, fill = false).padding(vertical = 10.dp), style = Type.help, color = colors.canvas)
    if (action != null) QuietButton(action, onAction, color = if (colors.dark) colors.canvas else colors.brand)
}
