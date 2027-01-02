package com.goreecloud.memos

import com.goreecloud.memos.core.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BackupTest {
    private fun file(name: String) = javaClass.getResourceAsStream("/$name")!!.readBytes()
    private val web = BackupFile.decode(file("web-backup.json"))
    private val secret = "correct horse battery staple"

    @Test fun `reads a backup of the web app`() {
        assertEquals(listOf("cabin-1", "packing-1", "old-1"), web.memos.map { it.id })
        val cabin = web.memos.first()
        assertEquals("**Leave Friday by 4 pm.** Bring [[memo:packing-1]] 🏕️ \"quotes\" \\ and\ttabs", cabin.body)
        assertEquals(listOf("Travel", "Été"), cabin.labels)
        assertTrue(cabin.pinned)
        assertEquals(5, web.history.size)
        assertEquals(listOf(null, 1L), web.drafts.map { it.generation })
        assertEquals(DraftTarget("packing-1", 1), web.drafts[1].target)
    }

    @Test fun `what it writes is what it read, and the web app has the same file`() {
        val bytes = BackupFile.encode(web)
        assertEquals(web, BackupFile.decode(bytes))
        // core/android-backup.test.ts gives this file to the web app.
        assertArrayEquals("Write the new file with UPDATE_BACKUP=1 when the format changed on purpose", file("phone-backup.json"), bytes)
    }

    @Test fun `opens and writes encrypted backups`() {
        assertEquals(web, BackupFile.decode(SealedBackup.open(file("web-backup.gcmemo"), secret)))
        val sealed = SealedBackup.seal(file("web-backup.json"), secret)
        assertTrue(SealedBackup.isSealed(sealed))
        assertArrayEquals(file("web-backup.json"), SealedBackup.open(sealed, secret))
        assertFalse("every file has its own salt", sealed.contentEquals(SealedBackup.seal(file("web-backup.json"), secret)))
        assertThrows(BackupProblem::class.java) { SealedBackup.open(sealed, "$secret!") }
        for (at in listOf(10, 30, 40, sealed.size - 1)) assertThrows(BackupProblem::class.java) { SealedBackup.open(sealed.copyOf().also { it[at] = (it[at] + 1).toByte() }, secret) }
        assertThrows(BackupProblem::class.java) { SealedBackup.seal(ByteArray(3), "too short") }
    }

    @Test fun `refuses a damaged file as a whole`() {
        val good = String(file("web-backup.json"))
        for ((from, to) in listOf(
            "\"version\":2" to "\"version\":3", "\"revision\":2" to "\"revision\":0", "\"color\":\"sky\"" to "\"color\":\"Berry!\"", "\"done\":true" to "\"done\":\"true\"",
            "2026-12-19T08:00:00Z" to "2026-02-30T08:00:00Z", "\"id\":\"old-1\"" to "\"id\":\"../old\"", "\"title\":\"Packing\"" to "\"title\":\" Packing\"", "\"pinned\":true" to "\"pinned\":1", "\"history\":[" to "\"history\":[{},",
        )) {
            assertTrue(from, from in good)
            assertThrows("$from -> $to", BackupProblem::class.java) { BackupFile.decode(good.replaceFirst(from, to).toByteArray()) }
        }
        for (bad in listOf("", "[]", "{", "{'format':1}", "\u0000", "{\"format\":\"goreecloud-memos-local\",\"version\":1,\"memos\":{}}")) assertThrows(bad, BackupProblem::class.java) { BackupFile.decode(bad.toByteArray()) }
        assertThrows(BackupProblem::class.java) { BackupFile.decode(byteArrayOf(0x7b, 0xC3.toByte(), 0x28)) }
    }

    @Test fun `keeps a color that only a newer app knows, in memos, versions, drafts and labels`() {
        for (id in listOf("future-1", "#e66b73", "deep-sea-2")) {
            val paper = Paper.of(id)!!
            assertEquals(id, paper.id); assertEquals(if (id[0] == '#') paper else Paper.Neutral, paper.shown); assertEquals(Paper.of(id), paper)
            val memo = create(Draft("Trip", color = paper), "a", "2026-12-20T08:00:00.000Z")
            val longer = revise(memo, 1, "2026-12-21T08:00:00.000Z", memo.draft.copy(title = "Long trip"))
            assertEquals(paper, longer.color)
            assertEquals(Paper.Green, revise(memo, 1, "2026-12-21T08:00:00.000Z", memo.draft.copy(color = Paper.Green)).color)
            val backup = Backup(listOf(longer), listOf(memo, longer), listOf(KeptDraft("d", memo.updatedAt, Draft("Later", color = paper), null)), listOf(LabelLook("Travel", paper, memo.updatedAt)))
            assertEquals(backup, BackupFile.decode(BackupFile.encode(backup)))
        }
        for (bad in listOf(null, "", "Teal", "7teal", "-teal", "deep sea", "a".repeat(21), "#E66B73", "#e66b7", "#", "teal\n")) assertEquals(bad, null, Paper.of(bad))
        for (paper in Paper.entries) { assertEquals(paper, paper.shown); assertEquals(paper, Paper.of(paper.id)) }
    }

    @Test fun `restoring adds, updates, and never replaces what it does not know`() {
        fun plan(vararg here: List<Memo>) = planRestore(web, here.map { it.last() }.associateBy { it.id }, setOf("draft-1")) { id -> here.first { it.last().id == id } }
        val cabin = web.history.filter { it.id == "cabin-1" }
        val fresh = plan()
        assertEquals(listOf(3, 0, 0, 0), listOf(fresh.added, fresh.updated, fresh.same, fresh.copies))
        assertEquals(listOf("draft-2"), fresh.drafts.map { it.id })

        val again = plan(cabin, web.history.filter { it.id == "packing-1" }, web.history.filter { it.id == "old-1" })
        assertEquals(3, again.same)
        assertTrue(again.memos.isEmpty() && again.history.isEmpty())

        val older = plan(cabin.take(1))
        assertEquals(1, older.updated)
        assertEquals(cabin.last(), older.memos.first())
        assertEquals("only the missing versions are added", 1, older.history.count { it.id == "cabin-1" })

        val newer = plan(cabin + revise(cabin.last(), 2, now(), cabin.last().draft.copy(title = "Newer")))
        assertEquals(1, newer.same)

        val mine = revise(cabin.first(), 1, now(), cabin.first().draft.copy(title = "Mine"))
        val both = plan(listOf(cabin.first(), mine))
        assertEquals(1, both.copies)
        val copy = both.memos.first { it.title == "Cabin weekend" }
        assertTrue(copy.id != "cabin-1" && copy.revision == 1L && both.history.count { it.id == copy.id } == 1)
        assertEquals("the plan can be written into a backup again", copy, BackupFile.memo(BackupFile.write(copy)))
    }

    /** Run with UPDATE_BACKUP=1 to write the file that the web app is tested with. */
    @Test fun `writes the file for the web app when asked`() {
        if (System.getenv("UPDATE_BACKUP") == "1") File("src/test/resources/phone-backup.json").writeBytes(BackupFile.encode(web))
    }
}
