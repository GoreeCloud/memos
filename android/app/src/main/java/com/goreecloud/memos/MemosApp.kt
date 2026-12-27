package com.goreecloud.memos

import android.app.Application
import com.goreecloud.memos.data.ChoiceStore
import com.goreecloud.memos.core.Trouble
import com.goreecloud.memos.core.usedIn
import com.goreecloud.memos.data.MemoStore
import com.goreecloud.memos.data.NumberStore
import com.goreecloud.memos.data.WidgetChoices
import com.goreecloud.memos.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** One store and one lane for the whole app, so that a widget, the small sheet and the board never write past each other. */
class MemosApp : Application() {
    val store by lazy { MemoStore(this) }
    val choices by lazy { ChoiceStore(this) }
    val widgetChoices by lazy { WidgetChoices(this) }
    val numbers by lazy { NumberStore(this) }

    /** A change begins when the one before it has ended. */
    val lane = Dispatchers.IO.limitedParallelism(1)
    val scope = CoroutineScope(SupervisorJob() + lane)

    override fun onCreate() {
        super.onCreate()
        // Counts only after somebody said yes in Analytics.
        store.heard = { before, after -> if (numbers.numbers.value.consent.on) numbers.counted(usedIn(before, after)) }
        val last = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, problem -> runCatching { numbers.failed(Trouble.Other, now = true) }; last?.uncaughtException(thread, problem) }
        // Whatever changes a memo, the widgets follow a moment later.
        scope.launch {
            combine(store.written, choices.choices) { written, chosen -> written to chosen.tickedLast }.distinctUntilChanged().drop(1).collectLatest {
                delay(250)
                Widgets.draw(this@MemosApp)
            }
        }
    }
}
