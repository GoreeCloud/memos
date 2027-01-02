package com.goreecloud.memos

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.goreecloud.memos.core.BackupFile
import com.goreecloud.memos.core.BackupProblem
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.DraftTarget
import com.goreecloud.memos.core.Feature
import com.goreecloud.memos.core.KeptDraft
import com.goreecloud.memos.core.LinkNames
import com.goreecloud.memos.core.MAX_BACKUP_BYTES
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.MemoProblem
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.RestorePlan
import com.goreecloud.memos.core.SealedBackup
import com.goreecloud.memos.core.Speed
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.Trouble
import com.goreecloud.memos.core.boardOrder
import com.goreecloud.memos.core.linkName
import com.goreecloud.memos.core.newId
import com.goreecloud.memos.core.now
import com.goreecloud.memos.core.revise
import com.goreecloud.memos.core.toTable
import com.goreecloud.memos.core.withLabel
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Numbers
import com.goreecloud.memos.data.PhotoReader
import com.goreecloud.memos.ui.EditorState
import com.goreecloud.memos.ui.Guide
import com.goreecloud.memos.ui.PhotoWork
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All memos in the order of the board. [ready] is false until they have been read. */
data class Board(val memos: List<Memo> = emptyList(), val drafts: List<KeptDraft> = emptyList(), val ready: Boolean = false, val broken: Boolean = false, val labelColors: Map<String, Paper> = emptyMap()) {
    val byId: Map<String, Memo> by lazy { memos.associateBy { it.id } }
}

/** One writing session. [key] stays the same while it is open and is also the id of its draft. */
data class Writing(val key: String, val start: Draft, val target: DraftTarget?, val pinned: Boolean = false, val asList: Boolean = false, val find: String = "", val generation: Long = 0, val adding: Boolean = false)

/** A memo that was just finished in the editor. [fresh] says that something in it changed. */
data class Landing(val memo: Memo, val fresh: Boolean)

class Notice(val text: String, val undo: (() -> Unit)? = null)

class MemosModel(app: Application) : AndroidViewModel(app) {
    private val memos = app as MemosApp
    private val store get() = memos.store
    private val lane = memos.lane

    private val state = MutableStateFlow(Board())
    val board: StateFlow<Board> = state
    val guide = Guide(viewModelScope, { choices.value }, ::choose)
    val choices: StateFlow<Choices> = memos.choices.choices
    val counting = memos.numbers
    val numbers: StateFlow<Numbers> = counting.numbers
    private val open = MutableStateFlow<Writing?>(null)
    val writing: StateFlow<Writing?> = open
    private val finished = MutableStateFlow<Landing?>(null)
    val landing: StateFlow<Landing?> = finished
    fun landed() { finished.value = null }
    private val told = Channel<Notice>(Channel.BUFFERED)
    val notices = told.receiveAsFlow()

    // What the board already knows. When somebody else saves something, for example a widget, the board reads again.
    private var known = 0L to 0L
    private fun stamp() = store.written.value to store.unfinished.value

    init {
        read()
        viewModelScope.launch(lane) { combine(store.written, store.unfinished) { memos, drafts -> memos to drafts }.collect { catchUp() } }
    }

    private suspend fun catchUp() {
        if (!state.value.ready || stamp() == known) return
        refresh()
        follow()
    }

    /** An item was ticked on the home screen while its list is open here. The open list takes over the tick and keeps what was typed. */
    private suspend fun follow() {
        val session = open.value ?: return
        val memo = session.target?.let { state.value.byId[it.id] } ?: return
        fun words(draft: Draft) = draft.copy(items = draft.items.map { it.copy(done = false) })
        if (memo.revision == session.target.revision || memo.status == Status.Trashed || words(memo.draft) != words(session.start)) return
        withContext(Dispatchers.Main) {
            val typed = editor?.takeIf { it.session == session.key }
            memo.items.zip(session.start.items) { now, before -> if (now.done != before.done) typed?.items?.firstOrNull { it.id == now.id }?.done = now.done }
            open.update { if (it?.key == session.key) it.copy(start = memo.draft, target = DraftTarget(memo.id, memo.revision)) else it }
        }
    }

    /** When Memos was opened, in the clock of the phone. It counts once. */
    var begun = 0L
    fun opened() { if (begun > 0) counting.timed(Speed.Opening, (SystemClock.elapsedRealtime() - begun).toDouble()); begun = 0 }

    val photo = PhotoWork(PhotoReader(app), viewModelScope)

    fun tell(text: String) { told.trySend(Notice(text)) }
    fun used(paper: Paper) = memos.choices.used(paper)
    fun choose(change: (Choices) -> Choices) = memos.choices.change(change(choices.value))

    fun read() = work {
        try {
            known = stamp()
            val all = store.all().sortedWith(boardOrder)
            state.value = Board(all, store.drafts(), ready = true, labelColors = store.labelColors())
        } catch (problem: Exception) {
            state.update { it.copy(ready = true, broken = true) }
            counting.failed(Trouble.Opening)
            if (problem is RuntimeException && problem !is android.database.SQLException) throw problem
        }
    }

    private fun work(run: suspend CoroutineScope.() -> Unit): Job = viewModelScope.launch(lane) {
        try {
            catchUp()
            run()
        } catch (problem: MemoProblem) {
            told.send(Notice(problem.message!!))
            refresh()
        } catch (problem: BackupProblem) {
            told.send(Notice(problem.message!!))
        } catch (_: android.database.SQLException) {
            counting.failed(Trouble.Saving)
            told.send(Notice("That could not be saved. Is there free space on the phone?"))
            refresh()
        }
    }

    private fun refresh() { known = stamp(); runCatching { state.value = Board(store.all().sortedWith(boardOrder), store.drafts(), ready = true, labelColors = store.labelColors()) } }

    private fun show(changed: List<Memo>, removed: Set<String> = emptySet()) = state.update { board ->
        known = stamp()
        val ids = changed.mapTo(HashSet(removed)) { it.id }
        board.copy(memos = (board.memos.filter { it.id !in ids } + changed).sortedWith(boardOrder))
    }

    private fun saved(start: Long) = counting.timed(Speed.Saving, (System.nanoTime() - start) / 1e6)

    // Changes to memos on the board

    private fun change(seen: List<Memo>, notice: String?, undo: ((Memo) -> Memo)? = null, counts: Boolean = true, how: (Memo) -> Memo): Job = work {
        val start = System.nanoTime()
        // Two quick taps are two changes, and the second one builds on the first.
        val current = seen.map { state.value.byId[it.id] ?: it }
        val before = current.associateBy { it.id }
        val after = store.updateAll(current, counts, how)
        show(after)
        saved(start)
        if (notice != null) told.send(Notice(notice, undo?.let { back -> { change(after, null, counts = false) { now -> back(before.getValue(now.id)).let { old -> revise(now, now.revision, now(), old.draft, old.pinned, old.status) } } } }))
    }

    fun pin(memo: Memo) = change(listOf(memo), if (memo.pinned) "Unpinned" else "Pinned", { it }) { revise(it, it.revision, now(), pinned = !memo.pinned) }
    fun paint(memo: Memo, paper: Paper) = change(listOf(memo), null) { revise(it, it.revision, now(), it.draft.copy(color = paper)) }
    fun label(memo: Memo, labels: List<String>) = change(listOf(memo), null) { revise(it, it.revision, now(), it.draft.copy(labels = labels)) }
    fun tick(memo: Memo, item: String) = change(listOf(memo), null) { now -> revise(now, now.revision, now(), now.draft.copy(items = now.items.map { if (it.id == item) it.copy(done = !it.done) else it })) }

    /** Several at once. Only memos that really change get a new version, and one Undo takes all of them back. */
    fun pin(seen: List<Memo>, on: Boolean) {
        val some = seen.filter { it.pinned != on }
        if (some.isNotEmpty()) change(some, if (some.size == 1) (if (on) "Pinned" else "Unpinned") else "${count(some.size)} ${if (on) "pinned" else "unpinned"}", { it }) { revise(it, it.revision, now(), pinned = on) }
    }

    fun label(seen: List<Memo>, label: String, on: Boolean) {
        val some = seen.filter { withLabel(it.labels, label, on) != it.labels }
        if (some.isNotEmpty()) change(some, null) { revise(it, it.revision, now(), it.draft.copy(labels = withLabel(it.labels, label, on))) }
    }

    fun move(seen: List<Memo>, to: Status) {
        if (seen.isEmpty()) return
        val word = when (to) { Status.Active -> "Back on the board"; Status.Archived -> "Archived"; Status.Trashed -> "Moved to the trash" }
        change(seen, if (seen.size == 1) word else "${seen.size} memos: ${word.replaceFirstChar { it.lowercase() }}", { it }) { revise(it, it.revision, now(), status = to) }
    }

    fun deleteForGood(seen: List<Memo>) = work {
        store.purge(seen)
        show(emptyList(), seen.mapTo(HashSet()) { it.id })
        told.send(Notice(if (seen.size == 1) "Deleted for good" else "${seen.size} memos deleted for good"))
    }

    // Labels

    fun colorLabel(name: String, color: Paper) = work { store.colorLabel(name, color); refresh() }

    /** Another name for a label, or none. [then] hears it when that is done. */
    fun changeLabel(from: String, to: String?, merges: Boolean = false, then: () -> Unit = {}) = work {
        val undo = store.changeLabel(from, to)
        refresh()
        withContext(Dispatchers.Main) { then() }
        told.send(Notice(if (to == null) "“$from” removed" else if (merges) "“$from” is now part of “$to”" else "“$from” is now “$to”") { work { store.undoLabel(undo); refresh() } })
    }

    suspend fun history(id: String): List<Memo> = withContext(lane) { store.history(id) }

    fun goBackTo(memo: Memo, version: Memo) = change(listOf(memo), "Earlier version restored", { it }) { revise(it, it.revision, now(), version.draft, version.pinned, version.status) }

    // Writing

    fun write(asList: Boolean = false, label: String? = null) { open.value = Writing(newId(), Draft(labels = listOfNotNull(label)), null, asList = asList) }
    fun edit(memo: Memo, find: String = "") { open.value = Writing(newId(), memo.draft, DraftTarget(memo.id, memo.revision), memo.pinned, memo.items.isNotEmpty(), find) }

    /** Goes on with writing that was interrupted, for example when the phone was switched off. */
    fun resume(kept: KeptDraft) {
        val memo = kept.target?.let { state.value.byId[it.id] }
        // When the memo has changed since, both stay: this text becomes a memo of its own.
        val target = kept.target?.takeIf { memo?.revision == it.revision && memo.status != Status.Trashed }
        open.value = Writing(kept.id, kept.draft, target, memo?.pinned ?: false, kept.draft.items.isNotEmpty(), generation = if (target == kept.target) kept.generation ?: 0 else 0)
        if (target != kept.target) work { store.dropDraft(kept.id); drafts() }
    }

    fun discard(kept: KeptDraft) = work { store.dropDraft(kept.id); drafts() }
    private fun drafts() { known = stamp(); state.update { it.copy(drafts = store.drafts()) } }

    /** What is in the open editor. It is kept here, so that turning the phone loses nothing. */
    var editor: EditorState? = null
        private set

    fun editorFor(session: Writing): EditorState = editor?.takeIf { it.session == session.key } ?: EditorState(
        session, LinkNames(titleOf = { id -> state.value.byId[id]?.takeIf { it.status != Status.Trashed }?.name }, named = { name -> state.value.memos.filter { it.status != Status.Trashed && linkName(it.name) == name }.map { it.id } }),
    ).also { editor = it }

    private var keeping: Job? = null

    /** Called after every change in the editor. What was typed is on the disk less than a second later. */
    fun keep(session: Writing, draft: Draft, saved: (Boolean) -> Unit) {
        keeping?.cancel()
        keeping = viewModelScope.launch {
            delay(600)
            withContext(NonCancellable) { persist(session, draft); saved(true) }
        }
    }

    /** At once, when the app goes to the background. */
    fun keepNow(session: Writing, draft: Draft) {
        keeping?.cancel()
        viewModelScope.launch(NonCancellable) { persist(session, draft) }
    }

    private suspend fun persist(session: Writing, draft: Draft) = withContext(lane) {
        catchUp()
        val current = open.value
        if (current?.key != session.key) return@withContext
        try {
            if (draft.isBlank || draft == session.start && current.generation == 0L) return@withContext
            val kept = store.keepDraft(session.key, draft, current.target, current.generation)
            known = stamp()
            open.update { if (it?.key == session.key) it.copy(generation = kept.generation!!) else it }
        } catch (problem: MemoProblem) {
            told.send(Notice(problem.message!!))
        } catch (_: android.database.SQLException) {
            told.send(Notice("Your text is not saved yet. Is there free space on the phone?"))
        }
    }

    /** Saves and closes. The editor stays open when that fails, so no word is lost. With [shown], the board shows where the memo went. */
    fun finish(session: Writing, draft: Draft, pinned: Boolean, shown: Boolean = false, then: (Memo?) -> Unit = {}) {
        keeping?.cancel()
        work {
            val start = System.nanoTime()
            val current = open.value?.takeIf { it.key == session.key } ?: return@work
            val clean = draft.copy(items = draft.items.filter { it.text.isNotBlank() })
            val key = session.key.takeIf { current.generation > 0 }
            if (clean.isBlank) {
                // Nothing was written, or everything was removed. An existing memo then goes to the trash, where it can be found again.
                key?.let { store.dropDraft(it) }
                open.value = null
                current.target?.let { target -> state.value.byId[target.id]?.let { move(listOf(it), Status.Trashed) } }
                drafts()
                return@work
            }
            val memo = store.finish(clean, current.target, key, pinned)
            show(listOf(memo))
            drafts()
            // First where it goes, then that the editor closes. The screen reads both when it changes.
            saved(start)
            finished.value = if (shown && memo.status == Status.Active) Landing(memo, memo.revision != current.target?.revision) else null
            open.value = null
            withContext(Dispatchers.Main) { then(memo) }
        }
    }

    // From a widget, a shortcut or the small sheet

    /** Saves what is still open in the editor, and then does what was asked for. */
    private fun after(go: () -> Unit) {
        val session = open.value
        val typed = editor?.takeIf { it.session == session?.key }
        if (session != null && typed != null) finish(session, typed.draft(), typed.pinned) { go() } else work { withContext(Dispatchers.Main) { go() } }
    }

    fun openMemo(id: String, adding: Boolean = false) {
        if (open.value?.target?.id == id) { if (adding) editor?.takeIf { it.isList }?.addItem(); return }
        after {
            val memo = state.value.byId[id]?.takeIf { it.status != Status.Trashed }
            if (memo == null) tell("This memo is not on the board any more.")
            else open.value = Writing(newId(), memo.draft, DraftTarget(memo.id, memo.revision), memo.pinned, memo.items.isNotEmpty(), adding = adding && memo.items.isNotEmpty())
        }
    }

    fun openDraft(id: String) { if (open.value?.key != id) after { state.value.drafts.firstOrNull { it.id == id }?.let(::resume) } }
    fun startWriting(asList: Boolean) = after { write(asList) }

    // Backup

    /** With a [secret] of at least 16 characters, nobody can read the file without it. */
    fun saveBackup(to: Uri, secret: String? = null) = work {
        val backup = store.backup()
        val bytes = BackupFile.encode(backup).let { if (secret == null) it else SealedBackup.seal(it, secret) }
        val resolver = getApplication<Application>().contentResolver
        val written = try {
            resolver.openOutputStream(to, "wt")?.use { it.write(bytes); true } ?: false
        } catch (_: IOException) { false } catch (_: SecurityException) { false }
        val read = if (!written) null else try { resolver.openInputStream(to)?.use { it.readBytes() } } catch (_: IOException) { null }
        if (read?.contentEquals(bytes) == true) counting.counted(Feature.Files) else counting.failed(Trouble.Files)
        told.send(Notice(if (read?.contentEquals(bytes) == true) "Backup saved and checked: ${count(backup.memos.size)}" else "The backup was not saved. Choose another place and try again."))
    }

    /** The numbers as a table that every spreadsheet opens. */
    fun saveNumbers(to: Uri) = work {
        val text = toTable(numbers.value.days).toByteArray()
        val written = try {
            getApplication<Application>().contentResolver.openOutputStream(to, "wt")?.use { it.write(text); true } ?: false
        } catch (_: IOException) { false } catch (_: SecurityException) { false }
        told.send(Notice(if (written) "Numbers saved to a file" else "The file was not saved. Choose another place and try again."))
    }

    /** [locked] is called when the file needs a passphrase. */
    fun readBackup(from: Uri, secret: String? = null, locked: () -> Unit = {}, done: (RestorePlan) -> Unit) = work {
        val bytes = try {
            getApplication<Application>().contentResolver.openInputStream(from)?.use { input ->
                val kept = java.io.ByteArrayOutputStream()
                val part = ByteArray(64 * 1024)
                while (true) {
                    val size = input.read(part)
                    if (size < 0) break
                    kept.write(part, 0, size)
                    if (kept.size() > MAX_BACKUP_BYTES + SealedBackup.OVERHEAD) break
                }
                kept.toByteArray()
            }
        } catch (_: IOException) { null } catch (_: SecurityException) { null } ?: throw BackupProblem("This file could not be read.")
        if (SealedBackup.isSealed(bytes) && secret == null) return@work withContext(Dispatchers.Main) { locked() }
        val plan = store.restore(BackupFile.decode(if (secret == null) bytes else SealedBackup.open(bytes, secret)))
        refresh()
        withContext(Dispatchers.Main) { done(plan) }
    }
}

fun count(memos: Int) = if (memos == 1) "1 memo" else "$memos memos"
