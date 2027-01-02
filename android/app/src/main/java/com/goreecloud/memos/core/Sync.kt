package com.goreecloud.memos.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// How one device stays the same as the server. These rules match core/sync.ts of the web app, and
// docs/SYNC.md explains them in words. There is no network, storage or clock in here: the caller asks
// for the next request, sends it, and hands over the answer. No part of the app uses this yet.

/** Content and the names of the last changes that led to it, newest first. A deletion has [JsonNull] as its value. */
data class Content(val value: JsonElement, val trail: List<String>) {
    fun json() = JsonObject(linkedMapOf("value" to value, "trail" to JsonArray(trail.map(::JsonPrimitive))))
}

/** One line of news. Its content is checked before anything relies on it. */
data class Row(val key: String, val position: Long, val content: JsonElement)
data class Change(val key: String, val expect: Long?, val content: Content)
sealed interface Answer {
    val key: String

    data class Accepted(override val key: String, val position: Long) : Answer
    /** Somebody else was first. The newer version comes with the next reading, and is combined there. */
    data class Changed(override val key: String) : Answer
    data class Refused(override val key: String) : Answer
}

data class Known(val position: Long, val content: Content)

/**
 * [here] is what this device shows, [JsonNull] when it was deleted for good. [server] is the newest version from the
 * server: a waiting change is based on exactly this one. [sent] is on its way, but maybe the answer got lost.
 */
data class Entry(val here: JsonElement, val server: Known? = null, val sent: List<Content> = emptyList(), val waiting: Boolean = true)

private const val TRAIL = 24
const val SYNC_LIST = 200
private val keyKinds = setOf("memo", "clash", "draft")

fun isSyncKey(key: String) = key == "labels" || key == "settings" || key.substringBefore(':') in keyKinds && ':' in key && isMemoId(key.substringAfter(':'))

/** Whether a change goes into this list, stays out of it, or ends it. */
internal enum class Fit { Take, Skip, Stop }

class SyncDevice(private val newId: () -> String = ::newId) {
    internal val syncing = java.util.concurrent.atomic.AtomicBoolean()
    var epoch: String? = null
        private set
    var last = 0L
        private set
    private val all = LinkedHashMap<String, Entry>()
    val entries: Map<String, Entry> get() = all

    /** Somebody changed something on this device. [JsonNull] deletes it for good. */
    fun write(key: String, value: JsonElement) {
        require(isSyncKey(key))
        val entry = all[key]
        when {
            entry == null -> if (value != JsonNull) all[key] = Entry(value)
            // It was never sent, so nobody else has to hear of it.
            value == JsonNull && entry.server == null && entry.sent.isEmpty() -> all.remove(key)
            // After a restore, the server may lack what this device still has from it. Then it waits, even without a change.
            else -> all[key] = entry.copy(here = value, waiting = entry.waiting && entry.server?.position == 0L || value != (entry.server?.content?.value ?: JsonNull) || entry.sent.isNotEmpty())
        }
    }

    /** What is waiting, at most one list. Each change names the version that it was based on. */
    fun outgoing(most: Int = SYNC_LIST): List<Change> = outgoing(most) { Fit.Take }

    internal fun outgoing(most: Int, fits: (Change) -> Fit): List<Change> {
        require(most >= 0)
        val batch = mutableListOf<Change>()
        for ((key, entry) in all) {
            if (batch.size == most) break
            if (!entry.waiting) continue
            // Preserve the same name after a lost acknowledgement. Only mark what fits as sent.
            val again = entry.sent.lastOrNull()?.takeIf { it.value == entry.here }
            val content = again ?: Content(entry.here, (listOf(newId()) + entry.server?.content?.trail.orEmpty()).take(TRAIL))
            val change = Change(key, entry.server?.position?.takeIf { it > 0 }, content)
            when (fits(change)) { Fit.Take -> Unit; Fit.Skip -> continue; Fit.Stop -> break }
            if (again == null) all[key] = entry.copy(sent = entry.sent + content)
            batch.add(change)
        }
        return batch
    }

    /** The answers to one list. What has no answer stays waiting and is sent again. */
    fun answered(list: List<Change>, answers: List<Answer>) {
        for (answer in answers) {
            val change = list.find { it.key == answer.key } ?: continue
            val entry = all[answer.key] ?: continue
            when (answer) {
                is Answer.Changed -> Unit
                is Answer.Refused -> all[answer.key] = entry.copy(sent = entry.sent.filter { it != change.content })
                // A version that was read in the meantime is newer than this answer.
                is Answer.Accepted -> if ((entry.server?.position ?: 0) < answer.position) settle(answer.key, entry.here, Known(answer.position, change.content))
            }
        }
    }

    private fun settle(key: String, here: JsonElement, server: Known) { all[key] = Entry(here, server, emptyList(), here != server.content.value) }

    /** One page of news from the server, in the order of their numbers. */
    fun incoming(rows: List<Row>) {
        for (row in rows) {
            if (row.position > last) last = row.position
            if (!isSyncKey(row.key)) continue
            // Something that this version cannot read is left alone. It is neither shown nor sent back.
            val server = Known(row.position, readContent(row.key, row.content) ?: continue)
            val entry = all[row.key]
            when {
                // A new device may be the only one left that saw a deletion before a restore.
                entry == null -> all[row.key] = Entry(server.content.value, server, waiting = false)
                (entry.server?.position ?: 0) >= row.position -> Unit
                !entry.waiting -> settle(row.key, server.content.value, server)
                else -> settle(row.key, combine(row.key, entry, server.content), server)
            }
        }
    }

    /** What this device shows from now on, after both sides changed something. */
    private fun combine(key: String, entry: Entry, theirs: Content): JsonElement {
        val kind = key.substringBefore(':')
        val mine = entry.here
        val known = entry.server?.content
        val start = startOf(entry, theirs)
        fun keepBeside(prefix: String, value: JsonElement) { all["$prefix:${newId()}"] = Entry(value) }
        if (mine == JsonNull) {
            // Deleted here. If somebody wrote in it without knowing that, the words stay.
            val seen = if (known?.value == JsonNull) theirs.trail[0] in known.trail else start != null && !changedWords(kind, start.value, theirs.value)
            return if (seen) JsonNull else theirs.value
        }
        if (theirs.value == JsonNull) {
            // Deleted there, and written in here: the words come back as a new memo.
            if ((kind == "memo" || kind == "draft") && (start == null || changedWords(kind, start.value, mine))) keepBeside(kind, mine)
            return JsonNull
        }
        return when (kind) {
            "memo" -> {
                val (memo, clash) = mergeMemo(readWords(start?.value), readWords(mine)!!, readWords(theirs.value)!!)
                if (clash) keepBeside("clash", JsonObject(linkedMapOf("memo" to JsonPrimitive(key.substringAfter(':')), "words" to mine)))
                memo.json()
            }
            "labels", "settings" -> mergeEntries(start?.value as? JsonObject, mine as JsonObject, theirs.value as JsonObject)
            else -> {
                // Unfinished text that two devices went on with is kept twice. A clash never changes, it only goes away.
                if (kind == "draft" && mine != theirs.value && mine != start?.value && theirs.value != start?.value) keepBeside("draft", mine)
                if (theirs.value == start?.value) mine else theirs.value
            }
        }
    }

    /** The server came back from a backup, or this is the first time. This device offers everything that it has, and reads everything again. */
    fun meet(epoch: String): Boolean {
        if (this.epoch == epoch) return false
        this.epoch = epoch
        last = 0
        // What it knew stays, so that an older version from the backup is not mistaken for a change. A deletion stays a deletion.
        for (key in all.keys.toList()) all.computeIfPresent(key) { _, entry -> entry.copy(server = entry.server?.copy(position = 0), waiting = true) }
        return true
    }
}

/** The version that both sides started from. */
private fun startOf(entry: Entry, theirs: Content): Content? {
    // The answer to an earlier try got lost, and it did arrive: their version is built on it.
    entry.sent.lastOrNull { it.trail[0] in theirs.trail }?.let { return it }
    val known = entry.server ?: return null
    // Usual case: the server went on from what this device knew.
    if (known.position > 0 || known.content.trail[0] in theirs.trail) return known.content
    // After a restore: the server is behind this device, or both went on from something older that nobody has any more.
    return theirs.takeIf { it.trail[0] in known.content.trail }
}

private fun changedWords(kind: String, start: JsonElement, now: JsonElement): Boolean =
    if (kind != "memo" || start == JsonNull || now == JsonNull) start != now else wrote(readWords(start)!!, readWords(now)!!)

internal fun readContent(key: String, content: JsonElement): Content? {
    val row = (content as? JsonObject)?.takeIf { it.size <= 10 } ?: return null
    val trail = (row["trail"] as? JsonArray ?: return null).map { it.asText()?.takeIf { id -> id.isNotEmpty() && id.length <= 80 } ?: return null }
    if (trail.isEmpty() || trail.size > TRAIL) return null
    val value = row["value"] ?: return null
    if (value == JsonNull) return Content(JsonNull, trail)
    val read = when (key.substringBefore(':')) {
        "memo" -> readWords(value)?.json()
        "clash" -> {
            val clash = (value as? JsonObject)?.takeIf { it.size <= 2 }
            val memo = clash?.get("memo").asText()?.takeIf(::isMemoId)
            val words = readWords(clash?.get("words"))
            if (memo == null || words == null) null else JsonObject(linkedMapOf("memo" to JsonPrimitive(memo), "words" to words.json()))
        }
        else -> (value as? JsonObject)?.takeIf { it.size <= 10_000 }
    }
    return read?.let { Content(it, trail) }
}
