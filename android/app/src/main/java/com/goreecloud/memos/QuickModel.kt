package com.goreecloud.memos

import android.app.Application
import android.database.SQLException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.goreecloud.memos.core.Draft
import com.goreecloud.memos.core.LinkNames
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.MemoProblem
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.newId
import com.goreecloud.memos.ui.EditorState
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What somebody wants to write down in the small sheet. [from] is the other app when it was shared. */
data class Wish(val draft: Draft = Draft(), val asList: Boolean = false, val shared: Boolean = false, val from: String? = null, val cut: Boolean = false)

/** The small sheet above other apps. It knows one new memo and nothing else, so that it opens at once. */
class QuickModel(app: Application, private val kept: SavedStateHandle) : AndroidViewModel(app) {
    private val memos = app as MemosApp
    private val store get() = memos.store
    private val lane = memos.lane

    var wish by mutableStateOf(Wish())
        private set
    var editor by mutableStateOf<EditorState?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    /** Labels that exist already, the ones used most often first. */
    var known by mutableStateOf<List<Memo>>(emptyList())
        private set

    var labelColors by mutableStateOf<Map<String, Paper>>(emptyMap())
        private set

    fun color(label: String, color: Paper) = viewModelScope.launch { withContext(lane) { quietly { store.colorLabel(label, color); store.labelColors() } }?.let { labelColors = it } }

    private var generation = 0L
    private var over = false
    private var keeping: Job? = null

    fun begin(next: Wish) {
        if (editor != null) return
        val old = kept.get<String>("key")
        if (old == null) start(newId(), next, next.draft)
        // Android ended the app in the meantime. What was typed is still there as a draft.
        else viewModelScope.launch {
            val draft = withContext(lane) { quietly { store.drafts().firstOrNull { it.id == old } } }
            generation = draft?.generation ?: 0
            if (editor == null) start(old, next, draft?.draft ?: next.draft)
        }
    }

    private fun start(key: String, next: Wish, draft: Draft) {
        kept["key"] = key
        over = false; problem = if (next.cut) "This text is longer than a memo can be. The end is missing." else null
        wish = next
        // Names of other memos stay as they are typed. The full editor makes links of them.
        editor = EditorState(Writing(key, draft, null, asList = next.asList || draft.items.isNotEmpty()), LinkNames({ null }, { emptyList() })).also { if (next.shared) it.wanted = null }
        if (next.shared) viewModelScope.launch { labelColors = withContext(lane) { quietly { store.labelColors() } } ?: emptyMap(); known = withContext(lane) { quietly { store.all() } } ?: emptyList() }
    }

    /** The sheet is asked for while it still holds something. Unfinished words stay in it, unless something else was shared. */
    fun again(next: Wish) {
        val typed = editor?.draft()
        if (typed != null && worth(typed) && !next.shared) return
        viewModelScope.launch {
            if (typed != null) persist(typed)
            generation = 0; editor = null
            start(newId(), next, next.draft)
        }
    }

    /** The board can finish or delete this draft while the sheet waits behind another app. */
    fun back() {
        if (generation == 0L || over) return
        viewModelScope.launch {
            val key = kept.get<String>("key")
            val same = withContext(lane) { quietly { store.drafts().any { it.id == key && it.generation == generation } } }
            if (same == false) { generation = 0; start(newId(), Wish(), Draft()) }
        }
    }

    // What another app shared is still in that app. It only becomes a draft when somebody changed it here.
    private fun worth(draft: Draft) = !draft.isBlank && (!wish.shared || draft != wish.draft)
    private fun words(draft: Draft) = draft.copy(items = draft.items.filter { it.text.isNotBlank() })

    fun keep(draft: Draft) {
        keeping?.cancel()
        keeping = viewModelScope.launch { delay(600); persist(draft) }
    }

    fun keepNow() { val draft = editor?.draft() ?: return; keeping?.cancel(); viewModelScope.launch { persist(draft) } }

    /** True when the words are safe as a draft. */
    private suspend fun persist(draft: Draft, worth: Boolean = worth(draft)): Boolean = withContext(NonCancellable + lane) {
        val key = kept.get<String>("key")
        if (over || key == null) return@withContext false
        try {
            if (worth) { generation = store.keepDraft(key, draft, null, generation).generation!!; true }
            else { if (generation > 0) { store.dropDraft(key); generation = 0 }; false }
        } catch (trouble: MemoProblem) {
            problem = trouble.message; false
        } catch (_: SQLException) {
            problem = "Your text is not saved yet. Is there free space on the phone?"; false
        }
    }

    /** Leaves without saving. [then] gets true when something was kept. The sheet stays when words would be lost. */
    fun leave(then: (Boolean) -> Unit) = viewModelScope.launch {
        keeping?.cancel()
        val draft = editor?.draft() ?: Draft()
        val safe = persist(draft)
        if (!safe && worth(draft)) return@launch
        over = true
        then(safe)
    }

    /** The full editor goes on with this memo. [then] gets the id of its draft, or nothing when there are no words yet. */
    fun handOver(then: (String?) -> Unit) = viewModelScope.launch {
        keeping?.cancel()
        val draft = editor?.draft() ?: Draft()
        // Something shared goes along even if nobody changed it.
        val safe = persist(draft, !draft.isBlank)
        if (!safe && !draft.isBlank) return@launch
        over = true
        then(if (safe) kept["key"] else null)
    }

    /** Throws away what was shared. Only the button for it does this. */
    fun cancel(then: () -> Unit) = viewModelScope.launch {
        keeping?.cancel()
        withContext(lane) { val key = kept.get<String>("key"); if (generation > 0 && key != null) quietly { store.dropDraft(key) }; over = true }
        then()
    }

    fun save(then: () -> Unit) = viewModelScope.launch {
        keeping?.cancel()
        val draft = words(editor?.draft() ?: return@launch)
        if (draft.isBlank) { problem = "Write something first."; return@launch }
        val saved = withContext(NonCancellable + lane) {
            if (over) return@withContext false
            try {
                store.finish(draft, null, kept.get<String>("key").takeIf { generation > 0 })
                over = true; true
            } catch (trouble: MemoProblem) {
                problem = trouble.message; false
            } catch (_: SQLException) {
                problem = "That could not be saved. Is there free space on the phone?"; false
            }
        }
        if (saved) then()
    }

    private fun <T> quietly(read: () -> T): T? = try { read() } catch (_: SQLException) { null } catch (_: IllegalArgumentException) { null }
}
