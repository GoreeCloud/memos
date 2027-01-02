package com.goreecloud.memos.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.goreecloud.memos.Writing
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.Item
import com.goreecloud.memos.core.LinkNames
import com.goreecloud.memos.core.LinkTyping
import com.goreecloud.memos.core.MAX_ITEM
import com.goreecloud.memos.core.MAX_ITEMS
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.Steps
import com.goreecloud.memos.core.changeEnd
import com.goreecloud.memos.core.itemsToLines
import com.goreecloud.memos.core.linesToItems
import com.goreecloud.memos.core.linkTyping
import com.goreecloud.memos.core.newId

class EditItem(val id: String, text: String, done: Boolean) {
    val text = TextFieldState(text)
    var done by mutableStateOf(done)
}

private val TextFieldState.words get() = text.toString()

const val TITLE = "title"
const val BODY = "body"

/** Everything in an open editor. Links show the names of memos here and turn into codes when they are saved. */
class EditorState(writing: Writing, private val names: LinkNames) {
    val session = writing.key
    val title = TextFieldState(writing.start.title)
    val body = TextFieldState(names.toNames(writing.start.body))
    val items = mutableStateListOf<EditItem>().apply { addAll(writing.start.items.map { EditItem(it.id, names.toNames(it.text), it.done) }) }
    var isList by mutableStateOf(writing.asList || items.isNotEmpty())
    var labels by mutableStateOf(writing.start.labels)
    var color by mutableStateOf(writing.start.color)
    var pinned by mutableStateOf(writing.pinned)

    /** The field with the cursor: [TITLE], [BODY] or the id of an item. */
    var cursorIn by mutableStateOf<String?>(null)

    /** The field that should get the cursor next. */
    var wanted by mutableStateOf<String?>(if (writing.target != null) null else if (writing.asList) null else BODY)
    var finding by mutableStateOf(writing.find.ifEmpty { null })
    var current by mutableStateOf(0)

    init { if (isList && (items.isEmpty() || writing.adding)) addItem() }

    private val steps = Steps(written())
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    /** What stands on the screen, with the names of linked memos. */
    fun written() = Draft(title.words, body.words, labels, if (isList) items.map { Item(it.id, it.text.words, it.done) } else emptyList(), color)

    fun note(now: Draft, time: Long) { steps.note(now, time); canUndo = steps.canUndo; canRedo = steps.canRedo }
    fun undo(time: Long) { note(written(), time); go(steps.undo()) }
    fun redo(time: Long) { note(written(), time); go(steps.redo()) }

    /** Takes over a whole new content, for example with lines from a photo, as one step. */
    fun take(next: Draft, time: Long) { note(written(), time); go(next); note(written(), time) }

    private fun go(to: Draft?) {
        canUndo = steps.canUndo; canRedo = steps.canRedo
        if (to == null) return
        title.become(to.title); body.become(to.body); labels = to.labels; color = to.color
        // Lines that stay keep their field, and with it the keyboard.
        val there = items.associateBy { it.id }
        val lines = to.items.map { item -> (there[item.id] ?: EditItem(item.id, item.text, item.done)).also { it.text.become(item.text); it.done = item.done } }
        if (lines != items.toList()) { items.clear(); items.addAll(lines) }
        isList = lines.isNotEmpty()
        if (cursorIn != null && cursorIn != TITLE && (if (isList) cursorIn != BODY && lines.none { it.id == cursorIn } else cursorIn != BODY)) wanted = if (isList) (lines.lastOrNull { !it.done } ?: lines.last()).id else BODY
    }

    private fun TextFieldState.become(text: String) { val old = words; if (old != text) edit { replace(0, length, text); selection = TextRange(changeEnd(old, text)) } }

    fun draft() = Draft(title.words, names.toCodes(body.words), labels, if (isList) items.map { Item(it.id, names.toCodes(it.text.words), it.done) } else emptyList(), color)

    fun addItem(after: String? = null, text: String = "", focus: Boolean = true): EditItem? {
        if (items.size >= MAX_ITEMS) return null
        val item = EditItem(newId(), text, false)
        val open = items.indexOfLast { !it.done }
        items.add(after?.let { id -> items.indexOfFirst { it.id == id } + 1 } ?: (open + 1), item)
        if (focus) wanted = item.id
        return item
    }

    /** A new line in an item starts the next one. Pasted lines become items of their own. */
    fun split(item: EditItem) {
        val lines = item.text.words.split('\n')
        if (lines.size < 2) return
        item.text.setTextAndPlaceCursorAtEnd(lines.first())
        var last: EditItem? = item
        for (line in lines.drop(1)) last = addItem((last ?: return).id, line.take(MAX_ITEM))
        // Enter in the middle of a line goes on with the second half, from its beginning.
        if (lines.size == 2) last?.text?.edit { selection = TextRange(0) }
    }

    fun remove(item: EditItem) {
        val at = items.indexOf(item)
        items.remove(item)
        if (cursorIn == item.id) wanted = (items.getOrNull(at - 1) ?: items.firstOrNull { !it.done })?.id ?: BODY.takeIf { !isList }
    }

    /** Text becomes a list and back. Nothing is lost on the way. */
    fun toggleList(): Boolean {
        if (isList) {
            val lines = itemsToLines(items.map { Item(it.id, it.text.words, it.done) }).let { if (items.none { item -> item.done }) it.replace(Regex("(?m)^- \\[ ] "), "- ") else it }
            val text = listOf(body.words.trimEnd(), lines).filter { it.isNotEmpty() }.joinToString("\n")
            items.clear(); isList = false
            body.setTextAndPlaceCursorAtEnd(text); wanted = BODY
            return true
        }
        val next = linesToItems(body.words)
        if (next.size > MAX_ITEMS || next.any { it.text.length > MAX_ITEM }) return false
        items.clear(); items.addAll(next.map { EditItem(it.id, it.text, it.done) }); isList = true
        body.clearText()
        if (items.isEmpty()) addItem() else wanted = items.last().id
        return true
    }

    private val focused: TextFieldState? get() = if (cursorIn == BODY) body else items.firstOrNull { it.id == cursorIn }?.text
    val canFormat get() = cursorIn == BODY
    val canLink get() = focused != null

    /** Puts marks around the chosen words, or takes them away again. */
    fun wrap(mark: String) = body.edit {
        val text = toString()
        val from = selection.min
        val to = selection.max
        val size = mark.length
        val inside = text.substring(from, to)
        // One star beside another one belongs to bold words.
        val lone = mark == "*" && (text.getOrNull(from - 2) == '*' || text.getOrNull(to + 1) == '*')
        when {
            inside.length > 2 * size && inside.startsWith(mark) && inside.endsWith(mark) && !(mark == "*" && inside.startsWith("**")) -> { replace(from, to, inside.drop(size).dropLast(size)); selection = TextRange(from, to - 2 * size) }
            from >= size && text.startsWith(mark, from - size) && text.startsWith(mark, to) && !lone -> { replace(from - size, to + size, inside); selection = TextRange(from - size, to - size) }
            else -> { replace(from, to, mark + inside + mark); selection = TextRange(from + size, to + size) }
        }
    }

    /** A heading or a bullet at the beginning of every chosen line. */
    fun prefix(mark: String) = body.edit {
        val text = toString()
        val from = text.lastIndexOf('\n', selection.min - 1) + 1
        val to = text.indexOf('\n', selection.max).let { if (it < 0) text.length else it }
        val lines = text.substring(from, to).split('\n')
        val on = lines.all { it.startsWith(mark) }
        val next = lines.joinToString("\n") { if (on) it.removePrefix(mark) else mark + it.replace(Regex("^(#{1,3} |[-*+•] )"), "") }
        replace(from, to, next)
        selection = TextRange(from + next.length)
    }

    val linking: LinkTyping? get() = focused?.takeIf { it.selection.collapsed }?.let { linkTyping(it.words, it.selection.start) }

    fun startLink() {
        if (linking == null) focused?.edit { val at = selection.min; replace(at, selection.max, "[["); selection = TextRange(at + 2) }
    }

    fun link(memo: Memo) {
        val typing = linking ?: return
        val name = "[[" + names.nameOf(memo.id) + "]]"
        focused?.edit {
            val end = if (toString().startsWith("]]", selection.start)) selection.start + 2 else selection.start
            replace(typing.from, end, name)
            selection = TextRange(typing.from + name.length)
        }
    }
}
