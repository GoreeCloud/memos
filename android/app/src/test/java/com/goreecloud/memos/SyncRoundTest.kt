package com.goreecloud.memos

import com.goreecloud.memos.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SyncRoundTest {
    private val state = Json.parseToJsonElement("""{"epoch":"a"}""")
    private val empty = Json.parseToJsonElement("""{"epoch":"a","rows":[],"more":false}""")
    private val phone = SyncDevice()
    private val note = create(Draft("Text"), "a", "2026-01-01T00:00:00.000Z")

    @Test fun invalidPageDoesNotResetEpochOrPartiallyApply() {
        phone.meet("previous")
        val content = Content(note.words.json(), listOf("first")).json()
        val row = """{"key":"memo:a","position":1,"content":$content}"""
        for (rows in listOf(row + "," + row, row + ",{}", row.replace("memo:a", "settings"), "")) {
            assertThrows(IllegalArgumentException::class.java) {
                phone.syncRound { path, _ ->
                    if (path.endsWith("state")) state else Json.parseToJsonElement("""{"epoch":"a","rows":[$rows],"more":true}""")
                }
            }
            assertEquals("previous", phone.epoch)
            assertEquals(0L, phone.last)
            assertTrue(phone.entries.isEmpty())
        }
    }

    @Test fun acknowledgementMustMatchWholeBatchAndNeverSkipsUnreadChanges() {
        phone.write("memo:a", note.words.json())
        phone.write("memo:b", note.words.json())
        fun send(second: String) = phone.syncRound { path, _ ->
            when (path) {
                "/v1/sync/state" -> state
                "/v1/sync/read" -> empty
                else -> Json.parseToJsonElement("""{"epoch":"a","results":[{"key":"memo:a","ok":true,"position":4},$second]}""")
            }
        }
        assertThrows(IllegalArgumentException::class.java) { send("""{"key":"memo:b","ok":true,"position":3}""") }
        assertTrue(phone.entries.values.all { it.waiting })
        assertEquals(SyncResult.Refused, send("""{"key":"memo:b","ok":false,"reason":"refused"}"""))
        assertEquals(0L, phone.last)
        assertEquals(MemoSync.Confirmed, phone.memoStates(listOf(note))["a"])
        assertTrue(phone.entries.getValue("memo:b").waiting)
    }

    @Test fun concurrentRunAndSettingsAreBlocked() {
        phone.write("settings", JsonObject(emptyMap()))
        assertEquals(SyncResult.Refused, phone.syncRound { path, _ ->
            assertThrows(IllegalStateException::class.java) { phone.syncRound { _, _ -> error("nested") } }
            assertFalse("settings were offered", path.endsWith("write"))
            if (path.endsWith("state")) state else empty
        })
        assertTrue(phone.entries.getValue("settings").sent.isEmpty())
        assertTrue(phone.entries.getValue("settings").waiting)
    }

    @Test fun aMemoTooLargeToSendDoesNotHoldUpTheOthers() {
        val line = "界".repeat(1_000)
        val large = create(Draft("Large", body = "界".repeat(100_000), items = List(300) { Item("i$it", line, false) }), "large", note.updatedAt)
        phone.write("memo:large", large.words.json())
        phone.write("memo:a", note.words.json())
        val offered = mutableListOf<String?>()
        fun round() = phone.syncRound { path, body ->
            when (path) {
                "/v1/sync/state" -> state
                "/v1/sync/read" -> empty
                else -> {
                    body.getValue("changes").jsonArray.mapTo(offered) { it.jsonObject.getValue("key").jsonPrimitive.content }
                    Json.parseToJsonElement("""{"epoch":"a","results":[{"key":"memo:a","ok":true,"position":1}]}""")
                }
            }
        }
        assertEquals(SyncResult.More, round())
        assertEquals(SyncResult.Refused, round())
        assertEquals(listOf("memo:a"), offered)
        assertEquals(setOf("memo:large"), phone.entries.filterValues { it.waiting }.keys)
        assertEquals(large.words.json(), phone.entries.getValue("memo:large").here)
    }

    @Test fun onlyTheChangesThatFitAreMarkedSent() {
        val large = JsonObject(mapOf("x" to JsonPrimitive("字".repeat(180_000))))
        phone.write("draft:a", large)
        phone.write("draft:b", large)
        assertEquals(SyncResult.More, phone.syncRound { path, body ->
            when (path) {
                "/v1/sync/state" -> state
                "/v1/sync/read" -> empty
                else -> {
                    assertEquals(1, body.getValue("changes").jsonArray.size)
                    Json.parseToJsonElement("""{"epoch":"a","results":[{"key":"draft:a","ok":false,"reason":"changed"}]}""")
                }
            }
        })
        assertTrue(phone.entries.getValue("draft:b").sent.isEmpty())
    }
}
