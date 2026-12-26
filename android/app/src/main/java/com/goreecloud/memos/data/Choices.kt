package com.goreecloud.memos.data

import android.content.Context
import androidx.core.content.edit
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
)

class ChoiceStore(context: Context) {
    private val stored = context.getSharedPreferences("choices", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val choices: StateFlow<Choices> = state

    fun change(next: Choices) {
        state.value = next
        stored.edit {
            putString("look", next.look.name)
            putString("columns", next.columns.name)
            putString("preview", next.preview.name)
            putBoolean("tickedLast", next.tickedLast)
            putBoolean("labelRow", next.labelRow)
            putBoolean("pinsFolded", next.pinsFolded)
        }
    }

    // A damaged value falls back alone. It never resets the others.
    private fun read(): Choices {
        val all = stored.all
        val plain = Choices()
        return Choices(
            look = Look.entries.firstOrNull { it.name == all["look"] } ?: plain.look,
            columns = Columns.entries.firstOrNull { it.name == all["columns"] } ?: plain.columns,
            preview = Preview.entries.firstOrNull { it.name == all["preview"] } ?: plain.preview,
            tickedLast = all["tickedLast"] as? Boolean ?: plain.tickedLast,
            labelRow = all["labelRow"] as? Boolean ?: plain.labelRow,
            pinsFolded = all["pinsFolded"] as? Boolean ?: plain.pinsFolded,
        )
    }
}
