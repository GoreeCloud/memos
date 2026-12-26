package com.goreecloud.memos.core

private val webAddress = Regex("""https?://[^\s<>"']{1,2000}""")
private val invisible = Regex("""[\p{Cc}&&[^\n\t]]|[\u200B\u2060\uFEFF\u202A-\u202E\u2066-\u2069]""")

/** What another app shared, as the beginning of a memo. [cut] says that the end did not fit. */
data class Arrived(val draft: Draft, val address: String?, val cut: Boolean)

/**
 * Browsers share the title of a page and its address, sometimes with the chosen words in quotation marks.
 * The address gets a line of its own at the end. Nothing is saved here.
 */
fun arrive(subject: String?, text: String?): Arrived {
    fun clean(value: String?) = value.orEmpty().replace("\r\n", "\n").replace('\r', '\n').replace(invisible, "").trim()
    val name = clean(subject).replace(Regex("\\s+"), " ")
    var words = clean(text)
    val address = webAddress.findAll(words).lastOrNull()?.takeIf { it.range.last == words.lastIndex }?.value
    if (address != null) words = words.removeSuffix(address).trimEnd()
    if (words.length > 2 && words.first() in "\"“„«" && words.last() in "\"”“»") words = words.substring(1, words.length - 1).trim()
    // Many apps repeat the title in the text.
    if (name.isNotEmpty() && words.startsWith(name) && (words.length == name.length || words[name.length] in "\n:")) words = words.substring(name.length).trimStart(':', ' ', '\n')
    val end = address?.let { if (words.isEmpty()) it else "\n\n$it" }.orEmpty()
    val room = MAX_BODY - end.length
    // Never cut a letter in half that takes two places, such as an emoji.
    fun short(value: String, most: Int) = if (value.length <= most) value else value.take(if (value[most - 1].isHighSurrogate()) most - 1 else most).trimEnd()
    return Arrived(Draft(short(name, MAX_TITLE), short(words, room) + end), address, name.length > MAX_TITLE || words.length > room)
}
