package com.goreecloud.memos.core

// Memos are linked by a fixed code, so a new title never breaks a link. People only see names:
// [[memo:3f2a…]] in storage is [[Packing]] in the editor.

val linkCode = Regex("""\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})]]""")
private const val MAX_NAME = 80
private val bracketed = Regex("""\[\[([^\[\]\n]{1,${MAX_NAME + 8}})]]""")
const val NOT_AVAILABLE = "Memo not available"

fun reference(id: String) = "[[memo:$id]]"
fun referencesIn(text: String): List<String> = linkCode.findAll(text).map { it.groupValues[1] }.distinct().toList()

/** A title as it can stand between the brackets: one line, no brackets, never mistaken for a code. */
fun linkName(title: String) = title.replace('[', '(').replace(']', ')').replace(Regex("\\s+"), " ").trim()
    .replace(Regex("^memo:", RegexOption.IGNORE_CASE), "memo ").take(MAX_NAME).trim().ifEmpty { "Untitled memo" }

fun plainNames(text: String, titleOf: (String) -> String?) = linkCode.replace(text) { titleOf(it.groupValues[1]) ?: NOT_AVAILABLE }

/**
 * Lives as long as an open editor. A name stands for the same memo the whole time, also when two memos share a title.
 */
class LinkNames(private val titleOf: (String) -> String?, private val named: (String) -> List<String>) {
    private val ids = HashMap<String, String>()
    private val names = HashMap<String, String>()

    fun nameOf(id: String): String = names.getOrPut(id) {
        val base = titleOf(id)?.let(::linkName) ?: NOT_AVAILABLE
        var name = base
        var number = 2
        while (name in ids) name = "$base (${number++})"
        ids[name] = id
        name
    }

    fun toNames(stored: String) = linkCode.replace(stored) { "[[" + nameOf(it.groupValues[1]) + "]]" }

    /** A name typed by hand becomes a link only when exactly one memo has it. Anything else stays as typed. */
    fun idOf(name: String): String? = ids[name] ?: named(name).singleOrNull()?.takeIf { nameOf(it) == name }

    fun toCodes(shown: String) = bracketed.replace(shown) { found -> idOf(found.groupValues[1])?.let(::reference) ?: found.value }
}

/** The part of a link that is being typed: where its brackets begin, and the letters so far. */
data class LinkTyping(val from: Int, val query: String)

fun linkTyping(text: String, cursor: Int): LinkTyping? {
    val before = text.substring(0, cursor.coerceIn(0, text.length))
    val from = before.lastIndexOf("[[")
    if (from < 0) return null
    val query = before.substring(from + 2)
    return if (query.length > 60 || query.any { it == '\n' || it == '[' || it == ']' }) null else LinkTyping(from, query)
}

/** Memos to offer for a typed name. Names that begin with it come first. */
fun suggestLinks(memos: List<Memo>, query: String, except: String?, limit: Int = 3): List<Memo> {
    val wanted = query.trim().lowercase()
    return memos.asSequence().filter { it.status != Status.Trashed && it.id != except && wanted in it.name.lowercase() }
        .sortedByDescending { it.name.lowercase().startsWith(wanted) }.take(limit).toList()
}
