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
import com.goreecloud.memos.core.LabelLook
import com.goreecloud.memos.core.LabelUndo
import com.goreecloud.memos.core.MAX_DRAFTS
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.MemoProblem
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.RestorePlan
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.create
import com.goreecloud.memos.core.newId
import com.goreecloud.memos.core.now
import com.goreecloud.memos.core.planRestore
import com.goreecloud.memos.core.relabel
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
class MemoStore(context: Context, name: String? = "memos.db") : SQLiteOpenHelper(context, name, null, 2, DatabaseErrorHandler { it.close() }) {
    init { setWriteAheadLoggingEnabled(true) }

    private val memosWritten = MutableStateFlow(0L)
    private val draftsWritten = MutableStateFlow(0L)

    /** Counts what was saved, so that the board and the widgets notice what the other one did. */
    val written: StateFlow<Long> = memosWritten
    val unfinished: StateFlow<Long> = draftsWritten

    /** Hears of every change that somebody made, with the memo before and after it. Restored memos and changes that are taken back do not count. */
    var heard: ((Memo?, Memo) -> Unit)? = null
    private val made = ArrayList<Pair<Memo?, Memo>>()
    private fun <T> T.told(memos: Boolean = true, drafts: Boolean = false): T = also {
        if (memos) memosWritten.update { it + 1 }
        if (drafts) draftsWritten.update { it + 1 }
        made.forEach { (before, after) -> heard?.invoke(before, after) }
        made.clear()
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
        labels(db)
    }

    /** Version 2 adds the colors of labels. Memos stay exactly as they are. Android does this in one step, so it happens completely or not at all. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { if (oldVersion < 2) labels(db) }
    private fun labels(db: SQLiteDatabase) = db.execSQL("CREATE TABLE labels (name TEXT PRIMARY KEY NOT NULL, record TEXT NOT NULL) WITHOUT ROWID")

    fun all(): List<Memo> = readableDatabase.rawQuery("SELECT record FROM memos", null).rows(::parse)
    fun get(id: String): Memo? = readableDatabase.stored(id)
    fun history(id: String): List<Memo> = readableDatabase.rawQuery("SELECT record FROM history WHERE id=? ORDER BY revision DESC", arrayOf(id)).rows(::parse)
    fun drafts(): List<KeptDraft> = readableDatabase.rawQuery("SELECT record FROM drafts", null).rows { BackupFile.draft(Json.parseToJsonElement(it)) }.sortedByDescending { it.createdAt }

    fun labelColors(): Map<String, Paper> = readableDatabase.looks().associate { it.name to it.color }

    fun colorLabel(name: String, color: Paper) { writableDatabase.whole { put(LabelLook(name, color, now())) }.told() }

    /** Gives a label another name in every memo and draft, or removes it. When the new name exists, both become one label. */
    fun changeLabel(from: String, to: String?): LabelUndo = writableDatabase.run {
        whole {
            val undo = relabel { _, labels -> relabel(labels, from, to) }
            val looks = looks().associateBy { it.name }
            val mine = looks[from]
            delete("labels", "name=?", arrayOf(from))
            // The label that was already there keeps its own color.
            val gone = to?.takeIf { it !in looks && mine != null }?.also { put(LabelLook(it, mine!!.color, now())) }
            LabelUndo(undo, listOfNotNull(mine), listOfNotNull(gone))
        }.told(drafts = true)
    }

    /** Only touches what still has the labels that the change left behind. */
    fun undoLabel(undo: LabelUndo) = writableDatabase.run {
        whole {
            relabel { id, labels -> undo.labels[id]?.takeIf { it.second == labels }?.first ?: labels }
            for (name in undo.gone) delete("labels", "name=?", arrayOf(name))
            for (look in undo.looks) put(look)
        }.told(drafts = true)
    }

    private fun SQLiteDatabase.relabel(next: (String, List<String>) -> List<String>): Map<String, Pair<List<String>, List<String>>> {
        val done = LinkedHashMap<String, Pair<List<String>, List<String>>>()
        val moved = HashMap<String, Pair<Long, Long>>()
        for (memo in rawQuery("SELECT record FROM memos", null).rows(::parse)) {
            val labels = next(memo.id, memo.labels)
            if (labels == memo.labels) continue
            val after = put(revise(memo, memo.revision, now(), memo.draft.copy(labels = labels)))
            done[memo.id] = memo.labels to after.labels
            moved[memo.id] = memo.revision to after.revision
        }
        // An unfinished memo follows along. Otherwise it would bring the old label back, or count as a conflict.
        for (kept in rawQuery("SELECT record FROM drafts", null).rows { BackupFile.draft(Json.parseToJsonElement(it)) }) {
            val labels = next(kept.id, kept.draft.labels)
            val step = kept.target?.let { moved[it.id] }?.takeIf { it.first == kept.target.revision }
            if (labels == kept.draft.labels && step == null) continue
            if (labels != kept.draft.labels) done[kept.id] = kept.draft.labels to labels
            check(update("drafts", row(kept.copy(draft = kept.draft.copy(labels = labels), target = if (step == null) kept.target else kept.target!!.copy(revision = step.second))), "id=?", arrayOf(kept.id)) == 1)
        }
        return done
    }

    private fun SQLiteDatabase.looks() = rawQuery("SELECT record FROM labels", null).rows { BackupFile.label(Json.parseToJsonElement(it)) }
    private fun SQLiteDatabase.put(look: LabelLook) { insertWithOnConflict("labels", null, ContentValues(2).apply { put("name", look.name); put("record", BackupFile.write(look).toString()) }, SQLiteDatabase.CONFLICT_REPLACE) }

    fun add(draft: Draft, pinned: Boolean = false): Memo {
        val memo = create(draft, newId(), now()).copy(pinned = pinned)
        writableDatabase.whole { insert(memo) }
        return memo.told()
    }

    /** [change] gets the version that is stored now. It has to be the one that the caller has seen. */
    fun update(seen: Memo, change: (Memo) -> Memo): Memo = writableDatabase.run {
        whole { put(change(stored(seen.id)?.takeIf { it.revision == seen.revision } ?: throw changed())) }.told()
    }

    /** [counts] is false when something is taken back. */
    fun updateAll(seen: List<Memo>, counts: Boolean = true, change: (Memo) -> Memo): List<Memo> = writableDatabase.run {
        whole { seen.map { put(change(stored(it.id)?.takeIf { now -> now.revision == it.revision } ?: throw changed())) } }.also { if (!counts) made.clear() }.told()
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
    fun purge(seen: List<Memo>) = writableDatabase.whole {
        for (one in seen) {
            val memo = stored(one.id)
            if (memo?.revision != one.revision || memo.status != Status.Trashed) throw changed()
            delete("memos", "id=?", arrayOf(one.id))
        }
    }.told()

    /** Keeps what is in the open editor. [last] is the generation that this editor saved before, or 0. */
    fun keepDraft(id: String, draft: Draft, target: DraftTarget?, last: Long): KeptDraft = writableDatabase.run {
        whole {
            val before = rawQuery("SELECT record FROM drafts WHERE id=?", arrayOf(id)).rows { BackupFile.draft(Json.parseToJsonElement(it)) }.singleOrNull()
            if ((before?.generation ?: 0) != last) throw changed()
            if (before == null && rawQuery("SELECT count(*) FROM drafts", null).use { it.moveToFirst(); it.getInt(0) } >= MAX_DRAFTS) throw MemoProblem("There are $MAX_DRAFTS unfinished memos. Finish or delete one first.")
            KeptDraft(id, now(), draft, target, last + 1).also { insertWithOnConflict("drafts", null, row(it), SQLiteDatabase.CONFLICT_REPLACE) }
        }.told(memos = false, drafts = true)
    }

    fun dropDraft(id: String) { writableDatabase.delete("drafts", "id=?", arrayOf(id)).told(memos = false, drafts = true) }

    /** Saves what was written, and removes the draft of that editor in the same step. */
    fun finish(draft: Draft, target: DraftTarget?, draftId: String?, pinned: Boolean? = null): Memo = writableDatabase.run {
        whole {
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
                looks().sortedBy { it.name },
            )
        }
    }

    fun restore(backup: Backup): RestorePlan = writableDatabase.run {
        whole {
            val here = rawQuery("SELECT record FROM memos", null).rows(::parse).associateBy { it.id }
            val drafts = rawQuery("SELECT id FROM drafts", null).rows { it }.toSet()
            val plan = planRestore(backup, here, drafts, looks().mapTo(HashSet()) { it.name }) { id -> rawQuery("SELECT record FROM history WHERE id=?", arrayOf(id)).rows(::parse) }
            if (drafts.size + plan.drafts.size > MAX_DRAFTS) throw MemoProblem("There would be more than $MAX_DRAFTS unfinished memos. Finish or delete some first.")
            for (memo in plan.memos) if (memo.id in here) update("memos", row(memo), "id=?", arrayOf(memo.id)) else insertOrThrow("memos", null, row(memo))
            for (memo in plan.history) insertOrThrow("history", null, row(memo))
            for (draft in plan.drafts) insertOrThrow("drafts", null, row(draft))
            for (look in plan.labels) put(look)
            plan
        }.told(drafts = true)
    }

    /** A change that fails leaves nothing behind, also nothing to count. */
    private fun <T> SQLiteDatabase.whole(change: SQLiteDatabase.() -> T): T = try { transaction { change() } } catch (problem: Throwable) { made.clear(); throw problem }
    private fun changed() = MemoProblem("This memo changed in the meantime. Open it again.")
    private fun parse(record: String) = BackupFile.memo(Json.parseToJsonElement(record))
    private fun SQLiteDatabase.stored(id: String) = rawQuery("SELECT record FROM memos WHERE id=?", arrayOf(id)).rows(::parse).singleOrNull()
    private fun SQLiteDatabase.insert(memo: Memo) { insertOrThrow("memos", null, row(memo)); insertOrThrow("history", null, row(memo)); made += null to memo }
    private fun SQLiteDatabase.put(memo: Memo): Memo {
        made += stored(memo.id) to memo
        check(update("memos", row(memo), "id=?", arrayOf(memo.id)) == 1)
        insertOrThrow("history", null, row(memo))
        return memo
    }

    private fun row(memo: Memo) = ContentValues(3).apply { put("id", memo.id); put("revision", memo.revision); put("record", BackupFile.write(memo).toString()) }
    private fun row(draft: KeptDraft) = ContentValues(2).apply { put("id", draft.id); put("record", BackupFile.write(draft).toString()) }
    private fun <T> Cursor.rows(read: (String) -> T): List<T> = use { ArrayList<T>(count).apply { while (moveToNext()) add(read(getString(0))) } }
}
