package com.goreecloud.memos.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

// The backup file of the web app: goreecloud-memos-history, version 2, and the older versions it can read.
// A file is checked completely before anything is kept from it.

const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
const val MAX_BACKUP_MEMOS = 50_000
const val MAX_HISTORY = 100_000
const val MAX_DRAFTS = 50
const val MAX_LOOKS = 10_000

data class DraftTarget(val id: String, val revision: Long)

/** Unfinished writing. An automatic one belongs to an open editor and counts up with every save. */
data class KeptDraft(val id: String, val createdAt: String, val draft: Draft, val target: DraftTarget?, val generation: Long? = null)

data class Backup(val memos: List<Memo>, val history: List<Memo>, val drafts: List<KeptDraft>, val labels: List<LabelLook> = emptyList())

class BackupProblem(message: String) : Exception(message)

private fun fail(what: String): Nothing = throw BackupProblem(what)
private const val DAMAGED = "This backup is damaged. Nothing was changed."

object BackupFile {
    fun encode(backup: Backup): ByteArray {
        val root = buildJsonObject {
            put("format", JsonPrimitive("goreecloud-memos-history"))
            put("version", JsonPrimitive(2))
            put("memos", JsonArray(backup.memos.map(::write)))
            put("history", JsonArray(backup.history.map(::write)))
            put("drafts", JsonArray(backup.drafts.map(::write)))
            // Only when there are some. An older Memos reads the same file and leaves them out.
            if (backup.labels.isNotEmpty()) put("labels", JsonArray(backup.labels.map(::write)))
        }
        val bytes = root.toString().toByteArray()
        if (bytes.size > MAX_BACKUP_BYTES || backup.memos.size > MAX_BACKUP_MEMOS || backup.history.size > MAX_HISTORY) fail("Your memos do not fit into one backup file of 32 MB.")
        // What was written is read again before anyone relies on it.
        if (decode(bytes) != backup) fail("The backup could not be checked, so it was not saved.")
        return bytes
    }

    fun decode(bytes: ByteArray): Backup {
        if (bytes.size > MAX_BACKUP_BYTES) fail("This file is larger than 32 MB and cannot be a backup of Memos.")
        val source = runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrElse { fail("This file is not a backup of Memos.") }
        val root = runCatching { Json.parseToJsonElement(source) as? JsonObject }.getOrNull() ?: fail("This file is not a backup of Memos.")
        val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val version = (root["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
        return when {
            format == "goreecloud-memos-local" && version == 1L -> readMemos(root["memos"]).let { Backup(it, it, emptyList()) }
            format == "goreecloud-memos-history" && (version == 1L || version == 2L) -> history(root, version)
            else -> fail("This file is not a backup that Memos can read.")
        }
    }

    private fun history(root: JsonObject, version: Long): Backup {
        val memos = readMemos(root["memos"])
        val rows = root["history"] as? JsonArray ?: fail(DAMAGED)
        if (rows.size > MAX_HISTORY) fail(DAMAGED)
        val history = rows.map(::memo)
        val current = memos.associateBy { it.id }
        val latest = HashMap<String, Memo>()
        val seen = HashSet<Pair<String, Long>>()
        for (row in history) {
            val memo = current[row.id] ?: fail(DAMAGED)
            if (row.revision > memo.revision || !seen.add(row.id to row.revision)) fail(DAMAGED)
            if ((latest[row.id]?.revision ?: 0) < row.revision) latest[row.id] = row
        }
        if (memos.any { latest[it.id] != it }) fail(DAMAGED)
        if (version == 1L) return if (root["drafts"] == null) Backup(memos, history, emptyList()) else fail(DAMAGED)
        val drafts = root["drafts"] as? JsonArray ?: fail(DAMAGED)
        if (drafts.size > MAX_DRAFTS) fail(DAMAGED)
        val labels = if (root["labels"] == null) emptyList() else (root["labels"] as? JsonArray ?: fail(DAMAGED)).also { if (it.size > MAX_LOOKS) fail(DAMAGED) }.map(::label)
        if (labels.distinctBy { it.name }.size != labels.size) fail(DAMAGED)
        return Backup(memos, history, drafts.map(::draft).also { all -> if (all.distinctBy { it.id }.size != all.size) fail(DAMAGED) }, labels)
    }

    private fun readMemos(value: JsonElement?): List<Memo> {
        val rows = value as? JsonArray ?: fail(DAMAGED)
        if (rows.size > MAX_BACKUP_MEMOS) fail("This backup holds more than 50,000 memos.")
        return rows.map(::memo).also { all -> if (all.distinctBy { it.id }.size != all.size) fail(DAMAGED) }
    }

    private fun JsonObject.text(name: String, most: Int): String {
        val value = this[name] as? JsonPrimitive
        if (value == null || !value.isString || value.content.length > most) fail(DAMAGED)
        return value.content
    }

    private fun JsonObject.truth(name: String) = (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: fail(DAMAGED)
    private fun JsonObject.count(name: String) = (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it in 1..MAX_REVISION } ?: fail(DAMAGED)

    private fun content(row: JsonObject) = Draft(
        title = row.text("title", MAX_TITLE),
        body = row.text("body", MAX_BODY),
        labels = (row["labels"] as? JsonArray ?: fail(DAMAGED)).map { label -> (label as? JsonPrimitive)?.takeIf { it.isString && it.content.length <= MAX_LABEL }?.content ?: fail(DAMAGED) },
        items = (row["items"] as? JsonArray ?: fail(DAMAGED)).map { value ->
            val item = value as? JsonObject ?: fail(DAMAGED)
            Item(item.text("id", 80), item.text("text", MAX_ITEM), item.truth("done"))
        },
        color = Paper.of((row["color"] as? JsonPrimitive)?.takeIf { it.isString }?.content) ?: fail(DAMAGED),
    )

    fun label(value: JsonElement): LabelLook {
        val row = value as? JsonObject ?: fail(DAMAGED)
        val name = row.text("name", MAX_LABEL)
        val updatedAt = row.text("updatedAt", 40)
        if (name.isBlank() || name != name.trim() || !isTimestamp(updatedAt)) fail(DAMAGED)
        return LabelLook(name, Paper.of(row.text("color", 20)) ?: fail(DAMAGED), updatedAt)
    }

    fun write(look: LabelLook): JsonElement = JsonObject(linkedMapOf("name" to JsonPrimitive(look.name), "color" to JsonPrimitive(look.color.id), "updatedAt" to JsonPrimitive(look.updatedAt)))

    fun memo(value: JsonElement): Memo {
        val row = value as? JsonObject ?: fail(DAMAGED)
        val content = content(row)
        val saved = runCatching { validate(content) }.getOrElse { fail(DAMAGED) }
        val id = row.text("id", 80)
        val updatedAt = row.text("updatedAt", 40)
        val status = Status.of(row.text("status", 20)) ?: fail(DAMAGED)
        val pinned = row.truth("pinned")
        if (saved != content || !isMemoId(id) || !isTimestamp(updatedAt) || pinned && status != Status.Active) fail(DAMAGED)
        return Memo(id, saved.title, saved.body, saved.labels, saved.items, saved.color, pinned, status, row.count("revision"), updatedAt)
    }

    fun draft(value: JsonElement): KeptDraft {
        val row = value as? JsonObject ?: fail(DAMAGED)
        val content = content(row["draft"] as? JsonObject ?: fail(DAMAGED))
        val id = row.text("id", 80)
        val createdAt = row.text("createdAt", 40)
        if (!isMemoId(id) || !isTimestamp(createdAt) || content.labels.size > MAX_LABELS || content.items.size > MAX_ITEMS) fail(DAMAGED)
        if (content.items.any { it.id.isEmpty() } || content.items.distinctBy { it.id }.size != content.items.size) fail(DAMAGED)
        val target = when (val to = row["target"]) {
            JsonNull -> null
            is JsonObject -> DraftTarget(to.text("id", 80).also { if (!isMemoId(it)) fail(DAMAGED) }, to.count("revision"))
            else -> fail(DAMAGED)
        }
        val automatic = if (row["automatic"] == null) false else row.truth("automatic").also { if (!it) fail(DAMAGED) }
        if (!automatic && row["generation"] != null) fail(DAMAGED)
        return KeptDraft(id, createdAt, content, target, if (automatic) row.count("generation") else null)
    }

    internal fun content(draft: Draft): Array<Pair<String, JsonElement>> = arrayOf(
        "title" to JsonPrimitive(draft.title),
        "body" to JsonPrimitive(draft.body),
        "labels" to JsonArray(draft.labels.map(::JsonPrimitive)),
        "items" to JsonArray(draft.items.map { JsonObject(linkedMapOf("id" to JsonPrimitive(it.id), "text" to JsonPrimitive(it.text), "done" to JsonPrimitive(it.done))) }),
        "color" to JsonPrimitive(draft.color.id),
    )

    fun write(memo: Memo): JsonElement = JsonObject(
        linkedMapOf(
            *content(memo.draft),
            "id" to JsonPrimitive(memo.id),
            "pinned" to JsonPrimitive(memo.pinned),
            "status" to JsonPrimitive(memo.status.id),
            "revision" to JsonPrimitive(memo.revision),
            "updatedAt" to JsonPrimitive(memo.updatedAt),
        ),
    )

    fun write(kept: KeptDraft): JsonElement = JsonObject(
        LinkedHashMap<String, JsonElement>().apply {
            put("id", JsonPrimitive(kept.id))
            put("createdAt", JsonPrimitive(kept.createdAt))
            put("draft", JsonObject(linkedMapOf(*content(kept.draft))))
            put("target", kept.target?.let { JsonObject(linkedMapOf("id" to JsonPrimitive(it.id), "revision" to JsonPrimitive(it.revision))) } ?: JsonNull)
            kept.generation?.let {
                put("automatic", JsonPrimitive(true))
                put("generation", JsonPrimitive(it))
            }
        },
    )
}
