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

    @Test fun anUpdateFromTheFirstVersionKeepsEveryMemo() {
        val memo = create(Draft("Rain boots", "Size 9", listOf("Home")), "boots", now())
        val list = revise(memo, 1, now(), memo.draft.copy(items = listOf(Item("1", "Try them on", false))), pinned = true)
        val kept = KeptDraft("d-1", now(), Draft(body = "half"), DraftTarget("boots", 2), 1)
        store.close(); context.deleteDatabase("test.db")
        // The tables exactly as Memos 0.1.0 made them.
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("test.db"), null).use { db ->
            db.execSQL("CREATE TABLE memos (id TEXT PRIMARY KEY NOT NULL, revision INTEGER NOT NULL, record TEXT NOT NULL) WITHOUT ROWID")
            db.execSQL("CREATE TABLE history (id TEXT NOT NULL REFERENCES memos(id) ON DELETE CASCADE, revision INTEGER NOT NULL, record TEXT NOT NULL, PRIMARY KEY (id, revision)) WITHOUT ROWID")
            db.execSQL("CREATE TABLE drafts (id TEXT PRIMARY KEY NOT NULL, record TEXT NOT NULL) WITHOUT ROWID")
            db.execSQL("INSERT INTO memos VALUES ('boots', 2, ?)", arrayOf(BackupFile.write(list).toString()))
            for (one in listOf(memo, list)) db.execSQL("INSERT INTO history VALUES ('boots', ?, ?)", arrayOf<Any>(one.revision, BackupFile.write(one).toString()))
            db.execSQL("INSERT INTO drafts VALUES ('d-1', ?)", arrayOf(BackupFile.write(kept).toString()))
            db.version = 1
        }
        store = MemoStore(context, "test.db")
        assertEquals(listOf(list), store.all()); assertEquals(listOf(list, memo), store.history("boots")); assertEquals(listOf(kept), store.drafts())
        assertTrue(store.labelColors().isEmpty())
        store.colorLabel("Home", Paper.Sand); again()
        assertEquals(mapOf("Home" to Paper.Sand), store.labelColors()); assertEquals(listOf(list), store.all())
    }

    @Test fun aLabelIsRenamedEverywhereAndComesBack() {
        val a = store.add(Draft("a", labels = listOf("Home", "Garden"))); val b = store.add(Draft("b", labels = listOf("Home")))
        store.update(b) { revise(it, 1, now(), status = Status.Archived) }
        store.keepDraft("d-1", a.draft.copy(title = "a longer"), DraftTarget(a.id, 1), 0)
        store.colorLabel("Home", Paper.Sand); store.colorLabel("Garden", Paper.Green)
        val counted = ArrayList<Memo>(); store.heard = { _, after -> counted += after }
        val undo = store.changeLabel("Home", "Garden")
        assertEquals(listOf("Garden"), store.get(a.id)!!.labels); assertEquals(listOf("Garden"), store.get(b.id)!!.labels)
        assertEquals("the label that was there keeps its color", mapOf("Garden" to Paper.Green), store.labelColors())
        store.drafts().single().let { assertEquals(listOf("Garden"), it.draft.labels); assertEquals("it still belongs to its memo", store.get(a.id)!!.revision, it.target!!.revision) }
        store.undoLabel(undo)
        assertEquals(listOf("Home", "Garden"), store.get(a.id)!!.labels); assertEquals(listOf("Home"), store.get(b.id)!!.labels); assertEquals(listOf("Home", "Garden"), store.drafts().single().draft.labels)
        assertEquals(mapOf("Home" to Paper.Sand, "Garden" to Paper.Green), store.labelColors())
        val gone = store.changeLabel("Home", null); assertEquals(mapOf("Garden" to Paper.Green), store.labelColors()); store.undoLabel(gone)
        assertEquals(Paper.Sand, store.labelColors()["Home"])
        // A change that fails leaves nothing behind to be counted later.
        counted.clear(); assertThrows(MemoProblem::class.java) { store.updateAll(listOf(store.get(b.id)!!, a)) { revise(it, it.revision, now(), pinned = true) } }
        store.add(Draft("c")); assertEquals(listOf("c"), counted.map { it.title })
    }
}
