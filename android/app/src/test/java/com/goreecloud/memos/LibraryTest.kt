package com.goreecloud.memos

import com.goreecloud.memos.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    private val now = "2026-01-01T00:00:00.000Z"
    private val a = create(Draft("Apple", labels = listOf("Travel"), color = Paper.Peach), "a", now)
    private val b = create(Draft("Books", items = listOf(Item("c", "Read", false))), "b", now).copy(pinned = true)
    private val archive = a.copy(id = "old", status = Status.Archived)
    private val trash = b.copy(id = "gone", pinned = false, status = Status.Trashed)
    private fun library(vararg rows: Memo) = Backup(rows.toList(), rows.toList(), emptyList(),
        listOf(LabelLook("Travel", Paper.Teal, now), LabelLook("Private", Paper.Slate, now)))

    @Test fun selectionKeepsPrivateDataLocal() {
        val snapshot = library(a, b, archive, trash).copy(drafts = listOf(KeptDraft("d", now, Draft("Secret"), null)))
        val phone = stageLibrary(snapshot, setOf("a"))
        assertEquals(setOf("memo:a", "labels"), phone.entries.keys)
        assertEquals(JsonObject(mapOf("Travel" to JsonPrimitive("teal"))), phone.entries.getValue("labels").here)
        assertEquals(a.words, readWords(phone.entries.getValue("memo:a").here))
        assertTrue(runCatching { stageLibrary(snapshot, setOf("missing")) }.isFailure)
        assertTrue(runCatching { stageLibrary(library(a, a), setOf("a")) }.isFailure)
    }

    @Test fun twoLibrariesConvergeAndRestoreInvalidatesConfirmation() {
        val one = stageLibrary(library(a, archive), setOf("a", "old"))
        val two = stageLibrary(library(b, trash), setOf("b", "gone"))
        val all = listOf(a, b, archive, trash)
        assertEquals(MemoSync.OnDevice, one.memoStates(all)["a"])
        val rows = mutableListOf<Row>()
        for (phone in listOf(one, two)) {
            phone.meet("first")
            phone.incoming(rows)
            val sends = phone.outgoing()
            assertTrue(MemoSync.Pending in phone.memoStates(all).values)
            phone.answered(sends, sends.map {
                rows.add(Row(it.key, rows.size + 1L, it.content.json()))
                Answer.Accepted(it.key, rows.size.toLong())
            })
        }
        for (phone in listOf(one, two)) {
            phone.incoming(rows)
            assertTrue(phone.outgoing().isEmpty())
            assertEquals(all.associate { it.id to MemoSync.Confirmed }, phone.memoStates(all))
            assertEquals(MemoSync.Pending, phone.memoStates(listOf(a.copy(title = "Edit")))["a"])
            phone.meet("restored")
            assertTrue(phone.memoStates(all).values.all { it == MemoSync.Pending })
        }
    }

    @Test fun firstReadWithDifferentWordsPreservesBoth() {
        val phone = stageLibrary(library(a), setOf("a"))
        phone.meet("first")
        val other = a.copy(title = "Apricot")
        phone.incoming(listOf(Row("memo:a", 1L, Content(other.words.json(), listOf("change")).json())))
        assertEquals(MemoSync.Conflict, phone.memoStates(listOf(other))["a"])
        val clash = phone.entries.filterKeys { it.startsWith("clash:") }.values.single().here.jsonObject
        assertEquals(a.words, readWords(clash["words"]))
        assertEquals(other.words, readWords(phone.entries.getValue("memo:a").here))
    }

    @Test fun colorsRoundTrip() {
        for (paper in Paper.entries) {
            val snapshot = library(a.copy(color = paper)).copy(labels = listOf(LabelLook("Travel", paper, now)))
            assertEquals(snapshot, BackupFile.decode(BackupFile.encode(snapshot)))
            assertEquals(paper, readWords(snapshot.memos.single().words.json())?.draft?.color)
        }
    }

    @Test fun orderAndCategoryRespectPlaceAndPin() {
        val early = a.copy(id = "early", title = "Zebra", updatedAt = "2025-01-01T00:00:00.000Z")
        val all = listOf(archive, trash, early, a, b)
        assertEquals(listOf(b, a, early), organize(all, MemoOrder.Title))
        assertEquals(listOf(b, early, a), organize(all, MemoOrder.Oldest))
        assertEquals(listOf(b), organize(all, category = Category.Checklists))
        assertEquals(listOf(a, early), organize(all, category = Category.Notes, label = "Travel"))
        assertEquals(listOf(archive), organize(all, status = Status.Archived))
    }

    @Test fun countWritingWithoutSplittingEmojiOrTruncatingOldMemos() {
        assertEquals(4, writingCount("🌱a", listOf("字", "b")))
        assertTrue(fitsWritingLimit(200, null))
        assertTrue(fitsWritingLimit(10, 10))
        assertFalse(fitsWritingLimit(11, 10))
        assertTrue(fitsWritingLimit(16, 10, 17))
        assertFalse(fitsWritingLimit(18, 10, 17))
    }
}
