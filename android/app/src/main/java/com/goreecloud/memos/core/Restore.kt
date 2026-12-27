package com.goreecloud.memos.core

/** What a backup changes here, worked out before anything is written. */
data class RestorePlan(val memos: List<Memo>, val history: List<Memo>, val drafts: List<KeptDraft>, val added: Int, val updated: Int, val same: Int, val copies: Int, val labels: List<LabelLook> = emptyList()) {
    val changesAnything get() = memos.isNotEmpty() || drafts.isNotEmpty() || labels.isNotEmpty()
}

/**
 * A backup never replaces something that it does not know.
 *
 * A memo that is not here is added. One that is here in an older version, which the backup also holds, is brought up to
 * date. When both sides changed, the memo here stays and the one from the backup is added as a memo of its own.
 * A label that already has a color here keeps it.
 */
fun planRestore(backup: Backup, here: Map<String, Memo>, draftsHere: Set<String>, labelsHere: Set<String> = emptySet(), historyHere: (String) -> List<Memo>): RestorePlan {
    val byMemo = backup.history.groupBy { it.id }
    val memos = ArrayList<Memo>()
    val history = ArrayList<Memo>()
    var added = 0
    var updated = 0
    var same = 0
    var copies = 0
    for (memo in backup.memos) {
        val mine = here[memo.id]
        val past = byMemo[memo.id].orEmpty()
        when {
            mine == null -> { memos += memo; history += past; added++ }
            mine == memo || mine.revision > memo.revision && memo in historyHere(memo.id) -> same++
            memo.revision > mine.revision && mine in past -> { memos += memo; history += past.filter { it.revision > mine.revision }; updated++ }
            else -> {
                val copy = memo.copy(id = newId(), revision = 1)
                memos += copy; history += copy; copies++
            }
        }
    }
    return RestorePlan(memos, history, backup.drafts.filter { it.id !in draftsHere }, added, updated, same, copies, backup.labels.filter { it.name !in labelsHere })
}
