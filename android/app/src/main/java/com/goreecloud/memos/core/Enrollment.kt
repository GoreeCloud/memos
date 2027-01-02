package com.goreecloud.memos.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Prepare a fresh device once, before its first read. Only explicitly selected current memos travel,
 * including their attached label names. Leave drafts, old revisions and settings on the device.
 * Never rebuild a returning device this way: its cursor and deletion evidence must survive.
 */
fun stageLibrary(snapshot: Backup, selectedIds: Set<String>): SyncDevice {
    val selected = snapshot.memos.filter { it.id in selectedIds }
    require(selected.map { it.id }.toSet() == selectedIds && selected.size == selectedIds.size)
    val names = selected.flatMap { it.labels }.toSet()
    val labels = snapshot.labels.filter { it.name in names }
    // Check the selected records with the same rules as a portable backup before queuing any of them.
    BackupFile.encode(Backup(selected, selected, emptyList(), labels))
    return SyncDevice().apply {
        for (memo in selected) write("memo:" + memo.id, memo.words.json())
        if (labels.isNotEmpty()) write("labels", JsonObject(labels.associate { it.name to JsonPrimitive(it.color.id) }))
    }
}

enum class MemoSync { OnDevice, Pending, Confirmed, Conflict }

/** Confirmation is for this exact version. It says nothing about current network availability. */
fun SyncDevice.memoStates(memos: List<Memo>): Map<String, MemoSync> {
    val conflicts = entries.mapNotNull { (key, entry) ->
        if (key.startsWith("clash:")) (entry.here as? JsonObject)?.get("memo").asText() else null
    }.toSet()
    return memos.associate { memo ->
        val entry = entries["memo:" + memo.id]
        memo.id to when {
            memo.id in conflicts -> MemoSync.Conflict
            entry == null || epoch.isNullOrBlank() -> MemoSync.OnDevice
            entry.waiting || entry.sent.isNotEmpty() || (entry.server?.position ?: 0) <= 0 -> MemoSync.Pending
            entry.server?.content?.value != memo.words.json() -> MemoSync.Pending
            else -> MemoSync.Confirmed
        }
    }
}
