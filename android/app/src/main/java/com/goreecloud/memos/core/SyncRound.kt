package com.goreecloud.memos.core

import kotlinx.serialization.json.*

enum class SyncResult { More, CaughtUp, Refused }

private fun JsonElement.fields(vararg names: String): JsonObject {
    require(this is JsonObject && keys == names.toSet())
    return this
}

private fun JsonElement.position(after: Long): Long {
    require(this is JsonPrimitive && !isString)
    return content.toLong().also { require(it > after && it <= 9_007_199_254_740_991L) }
}

private fun JsonElement.bytes() = toString().toByteArray().size

private fun validContent(key: String, content: JsonElement) =
    isSyncKey(key) && key != "settings" && content.bytes() <= 900_000 && readContent(key, content)?.json() == content

/**
 * One round on the device store's serial worker. The adapter must bind one account, bound input
 * before decoding and throw on sign-out, transport failure or non-success status.
 * Only a complete validated page may advance the cursor. Repeat after More, pause on Refused:
 * what still waits then cannot be sent as it is.
 */
fun SyncDevice.syncRound(exchange: (String, JsonObject) -> JsonElement): SyncResult {
    check(syncing.compareAndSet(false, true)) { "Sync already running" }
    try {
        val state = exchange("/v1/sync/state", JsonObject(emptyMap())).fields("epoch")
        val token = state["epoch"].asText()
        require(token != null && token.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        var cursor = if (epoch == token) last else 0L
        val page = exchange("/v1/sync/read", buildJsonObject {
            put("epoch", token)
            put("after", cursor)
            put("limit", SYNC_LIST)
        }).fields("epoch", "rows", "more")
        require(page.bytes() <= 4_194_304 && page["epoch"] == state["epoch"])
        val data = page.getValue("rows").jsonArray
        val more = page.getValue("more")
        require(more == JsonPrimitive(false) || (more == JsonPrimitive(true) && data.isNotEmpty()))
        require(data.size <= SYNC_LIST)
        val seen = mutableSetOf<String>()
        val rows = data.map {
            val row = it.fields("key", "position", "content")
            val key = requireNotNull(row["key"].asText())
            val content = row.getValue("content")
            require(seen.add(key) && validContent(key, content))
            cursor = row.getValue("position").position(cursor)
            Row(key, cursor, content)
        }
        meet(token)
        incoming(rows)
        if (more == JsonPrimitive(true)) return SyncResult.More

        val batch = mutableListOf<JsonElement>()
        fun request() = buildJsonObject {
            put("epoch", token)
            put("changes", JsonArray(batch))
        }
        var size = request().bytes()
        var stuck = false
        val changes = outgoing(SYNC_LIST) { change ->
            val content = change.content.json()
            // It stays on this phone and does not hold up the others.
            if (!validContent(change.key, content)) { stuck = true; return@outgoing Fit.Skip }
            val item = buildJsonObject {
                put("key", change.key)
                put("expect", JsonPrimitive(change.expect))
                put("content", content)
            }
            val next = size + item.bytes() + (if (batch.isEmpty()) 0 else 1)
            if (next > 1_048_576) return@outgoing Fit.Stop
            size = next
            batch.add(item)
            Fit.Take
        }
        if (changes.isEmpty()) return if (stuck) SyncResult.Refused else SyncResult.CaughtUp
        val reply = exchange("/v1/sync/write", request()).fields("epoch", "results")
        val results = reply.getValue("results").jsonArray
        require(reply["epoch"] == state["epoch"] && results.size == changes.size)
        val answers = results.mapIndexed { index, value ->
            val key = changes[index].key
            val result = value.jsonObject
            require(result["key"].asText() == key)
            if (result["ok"] == JsonPrimitive(true)) {
                result.fields("key", "ok", "position")
                cursor = result.getValue("position").position(cursor)
                Answer.Accepted(key, cursor)
            } else {
                result.fields("key", "ok", "reason")
                require(result["ok"] == JsonPrimitive(false))
                when (result["reason"].asText()) {
                    "changed" -> Answer.Changed(key)
                    "refused" -> Answer.Refused(key)
                    else -> error("Unknown write result")
                }
            }
        }
        answered(changes, answers)
        return if (answers.any { it is Answer.Refused }) SyncResult.Refused else SyncResult.More
    } finally {
        syncing.set(false)
    }
}
