package com.goreecloud.memos.data

import android.content.Context
import androidx.core.content.edit
import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.MAX_RECENT
import com.goreecloud.memos.core.MemoOrder
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Tip
import com.goreecloud.memos.core.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Look(val label: String) { System("Match the phone"), Light("Light"), Dark("Dark") }
enum class Columns(val label: String) { Compact("Three columns"), Comfortable("Two columns"), Wide("One column") }
enum class Preview(val label: String, val lines: Int) { Short("Up to five lines", 5), Medium("Up to twelve lines", 12), Full("Everything", Int.MAX_VALUE) }

/** What a person chose in Settings. The row of labels above the board is off until somebody switches it on. */
data class Choices(
    val look: Look = Look.System,
    val columns: Columns = Columns.Comfortable,
    val preview: Preview = Preview.Medium,
    val tickedLast: Boolean = true,
    val labelRow: Boolean = false,
    val pinsFolded: Boolean = false,
    /** Setup was finished or left. */
    val welcomed: Boolean = false,
    val tipsOff: Boolean = false,
    val tipsDone: Set<Tip> = emptySet(),
    /** Somebody asked to see every tip again, also those for things that they already do. */
    val tipsAgain: Boolean = false,
    val characterLimit: Int? = null,
    val memoOrder: MemoOrder = MemoOrder.Newest,
    /** The colors that were chosen last, the newest first. */
    val recent: List<Paper> = emptyList(),
)

class ChoiceStore(context: Context) {
    private val stored = context.getSharedPreferences("choices", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val choices: StateFlow<Choices> = state

    fun change(next: Choices) {
        require(next.characterLimit == null || next.characterLimit in 1..MAX_BODY)
        state.value = next
        stored.edit {
            if (next.characterLimit == null) remove("characterLimit") else putInt("characterLimit", next.characterLimit)
            putString("memoOrder", next.memoOrder.name)
            putString("look", next.look.name)
            putString("columns", next.columns.name)
            putString("preview", next.preview.name)
            putBoolean("tickedLast", next.tickedLast)
            putBoolean("labelRow", next.labelRow)
            putBoolean("pinsFolded", next.pinsFolded)
            putBoolean("welcomed", next.welcomed)
            putBoolean("tipsOff", next.tipsOff)
            putStringSet("tipsDone", next.tipsDone.map { it.name }.toSet())
            putBoolean("tipsAgain", next.tipsAgain)
            putString("recentColors", next.recent.joinToString(",") { it.id })
        }
    }

    fun used(paper: Paper) = change(state.value.copy(recent = remember(paper, state.value.recent)))

    // A damaged value falls back alone. It never resets the others.
    private fun read(): Choices {
        val all = stored.all
        val plain = Choices()
        return Choices(
            characterLimit = (all["characterLimit"] as? Int)?.takeIf { it in 1..MAX_BODY },
            memoOrder = MemoOrder.entries.firstOrNull { it.name == all["memoOrder"] } ?: plain.memoOrder,
            look = Look.entries.firstOrNull { it.name == all["look"] } ?: plain.look,
            columns = Columns.entries.firstOrNull { it.name == all["columns"] } ?: plain.columns,
            preview = Preview.entries.firstOrNull { it.name == all["preview"] } ?: plain.preview,
            tickedLast = all["tickedLast"] as? Boolean ?: plain.tickedLast,
            labelRow = all["labelRow"] as? Boolean ?: plain.labelRow,
            pinsFolded = all["pinsFolded"] as? Boolean ?: plain.pinsFolded,
            welcomed = all["welcomed"] as? Boolean ?: plain.welcomed,
            tipsOff = all["tipsOff"] as? Boolean ?: plain.tipsOff,
            tipsDone = (all["tipsDone"] as? Set<*>)?.let { done -> Tip.entries.filter { it.name in done }.toSet() } ?: plain.tipsDone,
            tipsAgain = all["tipsAgain"] as? Boolean ?: plain.tipsAgain,
            recent = (all["recentColors"] as? String)?.split(',')?.mapNotNull(Paper::of)?.distinct()?.take(MAX_RECENT) ?: plain.recent,
        )
    }
}
