package com.goreecloud.memos

import com.goreecloud.memos.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The web app wrote these examples with its own rules, in core/android-sync.test.ts. Both have to answer the same. */
class SyncTest {
    private val examples = Json.parseToJsonElement(System.getProperty("examples")?.let { File(it).readText() } ?: String(javaClass.getResourceAsStream("/sync-examples.json")!!.readBytes())).jsonObject
    private fun rows(name: String) = examples.getValue(name).jsonArray.also { assertTrue(name, it.size > 15) }
    private fun JsonElement.text() = jsonPrimitive.content
    private fun words(value: JsonElement) = readWords(value)!!

    @Test fun `joins texts like the web app`() = rows("text").forEach { row ->
        val (base, mine, theirs, result) = row.jsonArray
        assertEquals(row.toString(), result.jsonPrimitive.contentOrNull, mergeText(base.text(), mine.text(), theirs.text()))
    }

    @Test fun `combines memos like the web app`() = rows("merge").forEach { row ->
        val (base, mine, theirs, result) = row.jsonArray
        val merged = mergeMemo(readWords(base), words(mine), words(theirs))
        assertEquals(row.toString(), result, JsonObject(mapOf("memo" to merged.memo.json(), "clash" to JsonPrimitive(merged.clash))))
    }

    @Test fun `combines settings like the web app`() = rows("entries").forEach { row ->
        val (base, mine, theirs, result) = row.jsonArray
        assertEquals(row.toString(), result, mergeEntries(base as? JsonObject, mine.jsonObject, theirs.jsonObject))
    }

    @Test fun `accepts and refuses the same memos as the web app`() = rows("read").forEach { row ->
        val (value, result) = row.jsonArray
        assertEquals(value.toString(), result, readWords(value)?.json() ?: JsonNull)
    }

    @Test fun `lives through the same days as a device with the web app, and ends the same`() = rows("devices").forEachIndexed { number, one ->
        val ids = ArrayDeque(one.jsonObject.getValue("ids").jsonArray.map { it.text() })
        val device = SyncDevice { ids.removeFirst() }
        var sent = emptyList<Change>()
        one.jsonObject.getValue("calls").jsonArray.forEachIndexed { step, call ->
            val with = call.jsonArray
            when (with[0].text()) {
                "write" -> device.write(with[1].text(), with[2])
                "meet" -> device.meet(with[1].text())
                "incoming" -> device.incoming(with[1].jsonArray.map { it.jsonObject }.map { Row(it.getValue("key").text(), it.getValue("position").jsonPrimitive.long, it.getValue("content")) })
                "answered" -> device.answered(sent, with[1].jsonArray.map { it.jsonObject }.map { answer ->
                    val key = answer.getValue("key").text()
                    if (answer.getValue("ok").jsonPrimitive.boolean) Answer.Accepted(key, answer.getValue("position").jsonPrimitive.long)
                    else if (answer.getValue("reason").text() == "changed") Answer.Changed(key) else Answer.Refused(key)
                })
                "outgoing" -> {
                    sent = device.outgoing(with[1].jsonPrimitive.int)
                    assertEquals("device $number, step $step", with[2], JsonArray(sent.map { JsonObject(mapOf("key" to JsonPrimitive(it.key), "expect" to JsonPrimitive(it.expect), "content" to it.content.json())) }))
                }
                else -> error("unknown")
            }
        }
        val end = one.jsonObject.getValue("end").jsonObject
        assertEquals(end.getValue("epoch").text(), device.epoch)
        assertEquals(end.getValue("last").jsonPrimitive.long, device.last)
        assertEquals("device $number", end.getValue("entries"), JsonArray(device.entries.map { (key, entry) ->
            JsonObject(mapOf("key" to JsonPrimitive(key), "here" to entry.here, "position" to JsonPrimitive(entry.server?.position), "trail" to (entry.server?.content?.trail?.let { trail -> JsonArray(trail.map(::JsonPrimitive)) } ?: JsonNull), "waiting" to JsonPrimitive(entry.waiting)))
        }))
        assertTrue("every id was used", ids.isEmpty())
    }

    @Test fun `what cannot be read is neither shown nor sent back`() {
        val device = SyncDevice()
        val memo = Words(Draft(title = "Cabin"), pinned = false, status = Status.Active, updatedAt = "2026-12-20T08:00:00.000Z").json()
        fun content(value: JsonElement, vararg trail: String) = Content(value, trail.toList()).json()
        device.incoming(listOf(
            Row("memo:a", 1, content(JsonObject(memo + ("color" to JsonPrimitive("Berry!"))), "x")), Row("memo:b", 2, content(memo)), Row("other:c", 3, content(memo, "x")),
            Row("memo:../d", 4, content(memo, "x")), Row("clash:e", 5, content(JsonObject(mapOf("memo" to JsonPrimitive("a"))), "x")), Row("memo:g", 6, JsonPrimitive("text")), Row("memo:f", 7, content(memo, "x")),
        ))
        assertEquals(setOf("memo:f"), device.entries.keys)
        assertEquals(7L, device.last)
        assertEquals(emptyList<Change>(), device.outgoing())
        for (key in listOf("memo:", "memo", "labels:x", "constructor", "memo:a b", "")) assertFalse(key, isSyncKey(key))
    }

    @Test fun `gives up on texts that are too long to compare, instead of freezing the phone`() {
        val base = List(3_000) { "old $it" }.joinToString("\n")
        assertNull(mergeText(base, List(3_000) { "mine $it" }.joinToString("\n"), List(3_000) { "theirs $it" }.joinToString("\n")))
        assertEquals("first\n$base\nlast", mergeText(base, "first\n$base", "$base\nlast"))
    }

    @Test fun `a device that only saw the deletion protects it after a restore`() {
        val device = SyncDevice { "again" }
        device.meet("first")
        device.incoming(listOf(Row("memo:a", 2, Content(JsonNull, listOf("gone", "old")).json())))
        assertTrue(device.outgoing().isEmpty())
        device.meet("restored")
        val old = Words(Draft(title = "Cabin"), false, Status.Active, "2026-12-20T08:00:00.000Z")
        device.incoming(listOf(Row("memo:a", 1, Content(old.json(), listOf("old")).json())))
        assertEquals(JsonNull, device.entries.getValue("memo:a").here)
        val change = device.outgoing().single()
        assertEquals(1L, change.expect)
        assertEquals(JsonNull, change.content.value)
        device.answered(listOf(change), listOf(Answer.Accepted("memo:a", 2)))
        assertTrue(device.outgoing().isEmpty())
    }
}
