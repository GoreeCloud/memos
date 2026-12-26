package com.goreecloud.memos.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.goreecloud.memos.core.Backup
import com.goreecloud.memos.core.BackupFile
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.DraftTarget
import com.goreecloud.memos.core.KeptDraft
import com.goreecloud.memos.core.MAX_DRAFTS
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.MemoProblem
import com.goreecloud.memos.core.RestorePlan
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.create
import com.goreecloud.memos.core.newId
import com.goreecloud.memos.core.now
import com.goreecloud.memos.core.planRestore
import com.goreecloud.memos.core.revise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

/**
 * All memos of this phone, in one SQLite file that only this app can open.
 *
 * Every version of a memo is kept as one record in the form of the backup file. A change writes the memo and its history
 * together or not at all, and is on the disk before it counts as saved. Call it from one background thread.
 *
 * Android would delete a damaged file and begin with an empty one. This one is only closed, so that it can still be rescued.
 */
class MemoStore(context: Context, name: String? = "memos.db") : SQLiteOpenHelper(context, name, null, 1, DatabaseErrorHandler { it.close() }) {
    init { setWriteAheadLoggingEnabled(true) }

    private val memosWritten = MutableStateFlow(0L)
    private val draftsWritten = MutableStateFlow(0L)

    /** Counts what was saved, so that the board and the widgets notice what the other one did. */
    val written: StateFlow<Long> = memosWritten
    val unfinished: StateFlow<Long> = draftsWritten
    private fun <T> T.told(memos: Boolean = true, drafts: Boolean = false): T = also {
        if (memos) memosWritten.update { it + 1 }
        if (drafts) draftsWritten.update { it + 1 }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        // With the write-ahead log, Android does not wait for the disk by itself.
        db.rawQuery("PRAGMA synchronous=FULL", null).use { it.moveToFirst() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE memos (id TEXT PRIMARY KEY NOT NULL, revision INTEGER NOT NULL, record TEXT NOT NULL) WITHOUT ROWID")
        db.execSQL("CREATE TABLE history (id TEXT NOT NULL REFERENCES memos(id) ON DELETE CASCADE, revision INTEGER NOT NULL, record TEXT NOT NULL, PRIMARY KEY (id, revision)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE drafts (id TEXT PRIMARY KEY NOT NULL, record TEXT NOT NULL) WITHOUT ROWID")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("There is no version $newVersion yet")

    fun all(): List<Memo> = readableDatabase.rawQuery("SELECT record FROM memos", null).rows(::parse)
    fun get(id: String): Memo? = readableDatabase.stored(id)
    fun history(id: String): List<Memo> = readableDatabase.rawQuery("SELECT record FROM history WHERE id=? ORDER BY revision DESC", arrayOf(id)).rows(::parse)
    fun drafts(): List<KeptDraft> = readableDatabase.rawQuery("SELECT record FROM drafts", null).rows { BackupFile.draft(Json.parseToJsonElement(it)) }.sortedByDescending { it.createdAt }

    fun add(draft: Draft, pinned: Boolean = false): Memo {
        val memo = create(draft, newId(), now()).copy(pinned = pinned)
        writableDatabase.transaction { insert(memo) }
        return memo.told()
    }

    /** [change] gets the version that is stored now. It has to be the one that the caller has seen. */
    fun update(seen: Memo, change: (Memo) -> Memo): Memo = writableDatabase.run {
        transaction { put(change(stored(seen.id)?.takeIf { it.revision == seen.revision } ?: throw changed())) }.told()
    }

    fun updateAll(seen: List<Memo>, change: (Memo) -> Memo): List<Memo> = writableDatabase.run {
        transaction { seen.map { put(change(stored(it.id)?.takeIf { now -> now.revision == it.revision } ?: throw changed())) } }.told()
    }

    /** One item of a list, ticked or not. A second tap on an old picture of the list changes nothing. */
    fun tick(id: String, item: String, done: Boolean): Memo? {
        val memo = get(id)?.takeIf { it.status != Status.Trashed && it.items.any { one -> one.id == item && one.done != done } } ?: return null
        return update(memo) { now -> revise(now, now.revision, now(), now.draft.copy(items = now.items.map { if (it.id == item) it.copy(done = done) else it })) }
    }

    /** The same list once more, with nothing ticked. */
    fun startAgain(id: String): Memo? {
        val memo = get(id)?.takeIf { it.status != Status.Trashed && it.done > 0 } ?: return null
        return update(memo) { now -> revise(now, now.revision, now(), now.draft.copy(items = now.items.map { it.copy(done = false) })) }
    }

    /** Only what is in the trash can be deleted for good. Its history goes with it. */
    fun purge(seen: List<Memo>) = writableDatabase.transaction {
        for (one in seen) {
            val memo = stored(one.id)
            if (memo?.revision != one.revision || memo.status != Status.Trashed) throw changed()
            delete("memos", "id=?", arrayOf(one.id))
        }
    }.told()

    /** Keeps what is in the open editor. [last] is the generation that this editor saved before, or 0. */
    fun keepDraft(id: String, draft: Draft, target: DraftTarget?, last: Long): KeptDraft = writableDatabase.run {
        transaction {
            val before = rawQuery("SELECT record FROM drafts WHERE id=?", arrayOf(id)).rows { BackupFile.draft(Json.parseToJsonElement(it)) }.singleOrNull()
            if ((before?.generation ?: 0) != last) throw changed()
            if (before == null && rawQuery("SELECT count(*) FROM drafts", null).use { it.moveToFirst(); it.getInt(0) } >= MAX_DRAFTS) throw MemoProblem("There are $MAX_DRAFTS unfinished memos. Finish or delete one first.")
            KeptDraft(id, now(), draft, target, last + 1).also { insertWithOnConflict("drafts", null, row(it), SQLiteDatabase.CONFLICT_REPLACE) }
        }.told(memos = false, drafts = true)
    }

    fun dropDraft(id: String) { writableDatabase.delete("drafts", "id=?", arrayOf(id)).told(memos = false, drafts = true) }

    /** Saves what was written, and removes the draft of that editor in the same step. */
    fun finish(draft: Draft, target: DraftTarget?, draftId: String?, pinned: Boolean? = null): Memo = writableDatabase.run {
        transaction {
            val memo = if (target == null) create(draft, newId(), now()).copy(pinned = pinned ?: false).also { insert(it) }
            else {
                val current = stored(target.id) ?: throw changed()
                if (current.revision != target.revision) throw changed()
                if (current.draft == draft && (pinned ?: current.pinned) == current.pinned) current else put(revise(current, target.revision, now(), draft, pinned ?: current.pinned))
            }
            draftId?.let { delete("drafts", "id=?", arrayOf(it)) }
            memo
        }.told(drafts = draftId != null)
    }

    fun backup(): Backup = readableDatabase.run {
        // One transaction sees one state, also while something else is being saved.
        transaction(exclusive = false) {
            Backup(
                rawQuery("SELECT record FROM memos", null).rows(::parse),
                rawQuery("SELECT record FROM history", null).rows(::parse),
                rawQuery("SELECT record FROM drafts", null).rows { BackupFile.draft(Json.parseToJsonElement(it)) },
            )
        }
    }

    fun restore(backup: Backup): RestorePlan = writableDatabase.run {
        transaction {
            val here = rawQuery("SELECT record FROM memos", null).rows(::parse).associateBy { it.id }
            val drafts = rawQuery("SELECT id FROM drafts", null).rows { it }.toSet()
            val plan = planRestore(backup, here, drafts) { id -> rawQuery("SELECT record FROM history WHERE id=?", arrayOf(id)).rows(::parse) }
            if (drafts.size + plan.drafts.size > MAX_DRAFTS) throw MemoProblem("There would be more than $MAX_DRAFTS unfinished memos. Finish or delete some first.")
            for (memo in plan.memos) if (memo.id in here) update("memos", row(memo), "id=?", arrayOf(memo.id)) else insertOrThrow("memos", null, row(memo))
            for (memo in plan.history) insertOrThrow("history", null, row(memo))
            for (draft in plan.drafts) insertOrThrow("drafts", null, row(draft))
            plan
        }.told(drafts = true)
    }

    private fun changed() = MemoProblem("This memo changed in the meantime. Open it again.")
    private fun parse(record: String) = BackupFile.memo(Json.parseToJsonElement(record))
    private fun SQLiteDatabase.stored(id: String) = rawQuery("SELECT record FROM memos WHERE id=?", arrayOf(id)).rows(::parse).singleOrNull()
    private fun SQLiteDatabase.insert(memo: Memo) { insertOrThrow("memos", null, row(memo)); insertOrThrow("history", null, row(memo)) }
    private fun SQLiteDatabase.put(memo: Memo): Memo {
        check(update("memos", row(memo), "id=?", arrayOf(memo.id)) == 1)
        insertOrThrow("history", null, row(memo))
        return memo
    }

    private fun row(memo: Memo) = ContentValues(3).apply { put("id", memo.id); put("revision", memo.revision); put("record", BackupFile.write(memo).toString()) }
    private fun row(draft: KeptDraft) = ContentValues(2).apply { put("id", draft.id); put("record", BackupFile.write(draft).toString()) }
    private fun <T> Cursor.rows(read: (String) -> T): List<T> = use { ArrayList<T>(count).apply { while (moveToNext()) add(read(getString(0))) } }
}
