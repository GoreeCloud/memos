package com.goreecloud.memos.data

import android.content.Context
import androidx.core.content.edit

/** What a board on the home screen shows. */
sealed interface Shown {
    data object Pinned : Shown
    data object All : Shown
    data class Label(val name: String) : Shown
}

/**
 * Which memos each widget may show. A widget without an entry here shows no memo at all.
 * Only the id of a list is kept, never its words.
 */
class WidgetChoices(context: Context) {
    private val stored = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun list(widget: Int): String? = stored.all["list-$widget"] as? String
    fun chooseList(widget: Int, memo: String) = stored.edit { putString("list-$widget", memo) }

    fun board(widget: Int): Shown? = when (val value = stored.all["board-$widget"] as? String) {
        null -> null
        "pinned" -> Shown.Pinned
        "all" -> Shown.All
        else -> if (value.startsWith(LABEL)) Shown.Label(value.removePrefix(LABEL)) else null
    }

    fun chooseBoard(widget: Int, shown: Shown) = stored.edit { putString("board-$widget", when (shown) { Shown.Pinned -> "pinned"; Shown.All -> "all"; is Shown.Label -> LABEL + shown.name }) }

    /** A new widget can get the number of an old one. It must not get its memos as well. */
    fun forget(widgets: IntArray) = stored.edit { for (widget in widgets) { remove("list-$widget"); remove("board-$widget") } }

    private companion object { const val LABEL = "label:" }
}
