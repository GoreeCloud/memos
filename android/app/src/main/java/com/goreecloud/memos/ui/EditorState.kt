package com.goreecloud.memos.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.goreecloud.memos.Writing
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.Item
import com.goreecloud.memos.core.LinkNames
import com.goreecloud.memos.core.LinkTyping
import com.goreecloud.memos.core.MAX_BODY
import com.goreecloud.memos.core.MAX_ITEM
import com.goreecloud.memos.core.MAX_ITEMS
import com.goreecloud.memos.core.MAX_TITLE
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.itemsToLines
import com.goreecloud.memos.core.linesToItems
import com.goreecloud.memos.core.linkTyping
import com.goreecloud.memos.core.newId

class EditItem(val id: String, text: String, done: Boolean) {
    var value by mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    var done by mutableStateOf(done)
}

const val TITLE = "title"
const val BODY = "body"

/** Everything in an open editor. Links show the names of memos here and turn into codes when they are saved. */
class EditorState(writing: Writing, private val names: LinkNames) {
    val session = writing.key
    var title by mutableStateOf(TextFieldValue(writing.start.title, TextRange(writing.start.title.length)))
    var body by mutableStateOf(names.toNames(writing.start.body).let { TextFieldValue(it, TextRange(it.length)) })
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

    init { if (isList && items.isEmpty()) addItem() }

    fun draft() = Draft(title.text, names.toCodes(body.text), labels, if (isList) items.map { Item(it.id, names.toCodes(it.value.text), it.done) } else emptyList(), color)

    fun type(value: TextFieldValue) { if (value.text.length <= MAX_BODY || value.text.length < body.text.length) body = value }
    fun name(value: TextFieldValue) {
        // Enter in the title goes on in the text.
        if ('\n' in value.text && value.text.count { it == '\n' } == 1 && value.text.length == title.text.length + 1) { wanted = if (isList) items.firstOrNull()?.id else BODY; return }
        val line = value.text.replace('\n', ' ')
        if (line.length <= MAX_TITLE || line.length < title.text.length) title = value.copy(text = line)
    }

    fun addItem(after: String? = null, text: String = "", focus: Boolean = true): EditItem? {
        if (items.size >= MAX_ITEMS) return null
        val item = EditItem(newId(), text, false)
        val open = items.indexOfLast { !it.done }
        items.add(after?.let { id -> items.indexOfFirst { it.id == id } + 1 } ?: (open + 1), item)
        if (focus) wanted = item.id
        return item
    }

    /** A new line in an item starts the next one. Pasted lines become items of their own. */
    fun type(item: EditItem, value: TextFieldValue) {
        if ('\n' !in value.text) {
            if (value.text.length <= MAX_ITEM || value.text.length < item.value.text.length) item.value = value
            return
        }
        val lines = value.text.split('\n')
        item.value = TextFieldValue(lines.first().take(MAX_ITEM), TextRange(lines.first().length.coerceAtMost(MAX_ITEM)))
        var last = item.id
        for (line in lines.drop(1)) last = addItem(last, line.take(MAX_ITEM))?.id ?: break
        items.firstOrNull { it.id == last }?.let { if (it.id != item.id) it.value = it.value.copy(selection = TextRange(0)) }
    }

    fun remove(item: EditItem) {
        val at = items.indexOf(item)
        items.remove(item)
        if (cursorIn == item.id) wanted = (items.getOrNull(at - 1) ?: items.firstOrNull { !it.done })?.id ?: BODY.takeIf { !isList }
    }

    /** Text becomes a list and back. Nothing is lost on the way. */
    fun toggleList(): Boolean {
        if (isList) {
            val lines = itemsToLines(items.map { Item(it.id, it.value.text, it.done) }).let { if (items.none { item -> item.done }) it.replace(Regex("(?m)^- \\[ ] "), "- ") else it }
            val text = listOf(body.text.trimEnd(), lines).filter { it.isNotEmpty() }.joinToString("\n")
            items.clear(); isList = false
            body = TextFieldValue(text, TextRange(text.length)); wanted = BODY
            return true
        }
        val next = linesToItems(body.text)
        if (next.size > MAX_ITEMS || next.any { it.text.length > MAX_ITEM }) return false
        items.clear(); items.addAll(next.map { EditItem(it.id, it.text, it.done) }); isList = true
        body = TextFieldValue()
        if (items.isEmpty()) addItem() else wanted = items.last().id
        return true
    }

    private var focused: TextFieldValue?
        get() = if (cursorIn == BODY) body else items.firstOrNull { it.id == cursorIn }?.value
        set(value) { if (value != null) if (cursorIn == BODY) type(value) else items.firstOrNull { it.id == cursorIn }?.let { it.value = value } }

    val canFormat get() = cursorIn == BODY
    val canLink get() = focused != null

    /** Puts marks around the chosen words, or takes them away again. */
    fun wrap(mark: String) {
        val (text, selection) = body.text to body.selection
        val from = selection.min
        val to = selection.max
        val size = mark.length
        val inside = text.substring(from, to)
        val lone = mark == "*"
        body = when {
            inside.length > 2 * size && inside.startsWith(mark) && inside.endsWith(mark) -> TextFieldValue(text.replaceRange(from, to, inside.drop(size).dropLast(size)), TextRange(from, to - 2 * size))
            from >= size && text.startsWith(mark, from - size) && text.startsWith(mark, to) && !(lone && (text.getOrNull(from - 2) == '*' || text.getOrNull(to + 1) == '*')) ->
                TextFieldValue(text.removeRange(to, to + size).removeRange(from - size, from), TextRange(from - size, to - size))
            else -> TextFieldValue(text.replaceRange(from, to, mark + inside + mark), TextRange(from + size, to + size))
        }
    }

    /** A heading or a bullet at the beginning of every chosen line. */
    fun prefix(mark: String) {
        val text = body.text
        val from = text.lastIndexOf('\n', body.selection.min - 1) + 1
        val to = text.indexOf('\n', body.selection.max).let { if (it < 0) text.length else it }
        val lines = text.substring(from, to).split('\n')
        val on = lines.all { it.startsWith(mark) }
        val next = lines.joinToString("\n") { if (on) it.removePrefix(mark) else mark + it.replace(Regex("^(#{1,3} |[-*+•] )"), "") }
        body = TextFieldValue(text.replaceRange(from, to, next), TextRange(from + next.length))
    }

    val linking: LinkTyping? get() = focused?.takeIf { it.selection.collapsed }?.let { linkTyping(it.text, it.selection.start) }

    fun startLink() {
        val value = focused ?: return
        if (linking != null) return
        focused = TextFieldValue(value.text.replaceRange(value.selection.min, value.selection.max, "[["), TextRange(value.selection.min + 2))
    }

    fun link(memo: Memo) {
        val value = focused ?: return
        val typing = linking ?: return
        val end = if (value.text.startsWith("]]", value.selection.start)) value.selection.start + 2 else value.selection.start
        val name = "[[" + names.nameOf(memo.id) + "]]"
        focused = TextFieldValue(value.text.replaceRange(typing.from, end, name), TextRange(typing.from + name.length))
    }
}
