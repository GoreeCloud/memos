package com.goreecloud.memos

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.MemoStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val context = ApplicationProvider.getApplicationContext<MemosApp>()
    private lateinit var store: MemoStore

    @Before fun open() { context.deleteDatabase("test.db"); store = MemoStore(context, "test.db") }
    @After fun close() { store.close(); context.deleteDatabase("test.db") }
    private fun again() { store.close(); store = MemoStore(context, "test.db") }

    @Test fun everyVersionIsKeptAndSurvivesARestart() {
        val first = store.add(Draft("Groceries", items = listOf(Item("1", "Eggs", false))))
        val second = store.update(first) { revise(it, it.revision, now(), pinned = true) }
        again()
        assertEquals(second, store.get(first.id))
        assertEquals(listOf(second, first), store.history(first.id))
    }

    @Test fun aChangeOnOldGroundIsRefusedAndLeavesNothingBehind() {
        val a = store.add(Draft("a"))
        val b = store.add(Draft("b"))
        store.update(b) { revise(it, it.revision, now(), pinned = true) }
        assertThrows(MemoProblem::class.java) { store.updateAll(listOf(a, b)) { revise(it, it.revision, now(), status = Status.Trashed) } }
        assertEquals(Status.Active, store.get(a.id)!!.status)
        assertEquals(1, store.history(a.id).size)
    }

    @Test fun onlyTheTrashIsDeletedForGood() {
        val memo = store.add(Draft("a"))
        assertThrows(MemoProblem::class.java) { store.purge(listOf(memo)) }
        val gone = store.update(memo) { revise(it, it.revision, now(), status = Status.Trashed) }
        store.purge(listOf(gone))
        assertNull(store.get(memo.id))
        assertTrue(store.history(memo.id).isEmpty())
    }

    @Test fun aDraftIsKeptUntilItsMemoIsSaved() {
        val kept = store.keepDraft("d-1", Draft(body = "half"), null, 0)
        assertThrows(MemoProblem::class.java) { store.keepDraft("d-1", Draft(body = "other"), null, 0) }
        assertEquals(2L, store.keepDraft("d-1", Draft(body = "half a sentence"), null, kept.generation!!).generation)
        again()
        assertEquals("half a sentence", store.drafts().single().draft.body)
        val memo = store.finish(Draft(body = "a whole sentence"), null, "d-1", pinned = true)
        assertTrue(store.drafts().isEmpty())
        assertTrue(memo.pinned)
        assertEquals("nothing new, no new version", memo, store.finish(memo.draft, DraftTarget(memo.id, memo.revision), null))
    }

    @Test fun aBackupMovesToAnotherPhoneAndComesBackTwice() {
        val memo = store.add(Draft("Ümläut 🏕️", "line\nline", listOf("Home")))
        store.update(memo) { revise(it, it.revision, now(), it.draft.copy(title = "New")) }
        store.keepDraft("d-1", Draft(body = "half"), DraftTarget(memo.id, 2), 0)
        val backup = BackupFile.decode(BackupFile.encode(store.backup()))
        context.deleteDatabase("other.db")
        val other = MemoStore(context, "other.db")
        assertEquals(1, other.restore(backup).added)
        assertEquals(1, other.restore(backup).same)
        assertEquals(backup, other.backup())
        other.close()
        context.deleteDatabase("other.db")
        assertEquals(1, store.restore(backup).same)
    }

    @Test fun aDamagedFileIsNeverDeleted() {
        store.add(Draft("a"))
        store.close()
        val file = context.getDatabasePath("test.db")
        file.writeBytes(ByteArray(8_192) { (it % 251).toByte() })
        val before = file.readBytes()
        store = MemoStore(context, "test.db")
        assertThrows(android.database.SQLException::class.java) { store.all() }
        assertTrue("the damaged file is still there", file.exists() && file.readBytes().contentEquals(before))
    }

    @Test fun manyMemosAreReadQuickly() {
        val memos = List(5_000) { memo -> create(Draft("Memo $memo", "Some words ".repeat(8), listOf("Home")), "m-$memo", now()) }
        store.restore(Backup(memos, memos, emptyList()))
        val start = System.nanoTime()
        assertEquals(5_000, store.all().size)
        val spent = (System.nanoTime() - start) / 1_000_000
        android.util.Log.i("MemosSpeed", "5000 memos read in $spent ms")
        assertTrue("took $spent ms", spent < 8_000)
    }
}
