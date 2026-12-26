package com.goreecloud.memos.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.os.Bundle
import com.goreecloud.memos.MemosApp
import com.goreecloud.memos.core.MemoProblem
import com.goreecloud.memos.core.isMemoId
import kotlinx.coroutines.launch

/** Does the work in the lane of the app and tells Android when it is finished. */
private fun BroadcastReceiver.work(context: Context, run: (MemosApp) -> Unit) {
    val app = context.applicationContext as MemosApp
    val pending = goAsync()
    app.scope.launch { try { run(app) } finally { pending?.finish() } }
}

sealed class MemosWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context) { Widgets.draw(it, manager, javaClass, ids) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = work(context) { Widgets.draw(it, manager, javaClass, intArrayOf(id)) }
    override fun onDeleted(context: Context, ids: IntArray) = (context.applicationContext as MemosApp).widgetChoices.forget(ids)
}

class WriteWidget : MemosWidget()
class ListWidget : MemosWidget()
class BoardWidget : MemosWidget()

/** Taps on a widget that do not open the app. No other app can send these. */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val path = intent.data?.pathSegments.orEmpty()
        val memo = path.getOrNull(0)?.takeIf(::isMemoId) ?: return
        val action = intent.action
        work(context) { app ->
            try {
                when (action) {
                    TICK -> app.store.tick(memo, path.getOrNull(1) ?: return@work, path.getOrNull(2) == "done")
                    AGAIN -> app.store.startAgain(memo)
                }
            } catch (_: SQLException) {
                // The widget is drawn again below and then shows what is really stored.
            } catch (_: MemoProblem) {
            }
            Widgets.draw(app)
        }
    }

    companion object {
        const val TICK = "com.goreecloud.memos.widget.TICK"
        const val AGAIN = "com.goreecloud.memos.widget.AGAIN"
        const val DRAW = "com.goreecloud.memos.widget.DRAW"
    }
}
