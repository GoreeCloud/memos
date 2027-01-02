package com.goreecloud.memos

import com.goreecloud.memos.core.*
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files

/** Optional host-side integration check against the compiled Codi fixture. No Android device required. */
object LocalSyncFixture {
    @JvmStatic fun main(args: Array<String>) {
        val binary = File(args.single()).canonicalFile
        require(binary.canExecute())
        val dir = Files.createTempDirectory("memos-round-").toFile()
        try {
            fun call(path: String, body: JsonObject): JsonElement {
                val command = ProcessBuilder(binary.path, "alpha", path).directory(dir)
                command.environment().clear()
                val process = command.start()
                process.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body.toString()) }
                val result = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                check(process.waitFor() == 0)
                return Json.parseToJsonElement(result)
            }
            fun drain(phone: SyncDevice) {
                repeat(8) {
                    when (phone.syncRound(::call)) {
                        SyncResult.More -> Unit
                        SyncResult.CaughtUp -> return
                        SyncResult.Refused -> error("Change refused")
                    }
                }
                error("Did not converge")
            }
            val now = "2026-01-01T00:00:00.000Z"
            val first = create(Draft("Seeds", labels = listOf("Garden"), color = Paper.Purple), "a", now).copy(pinned = true)
            val second = create(Draft("Books", color = Paper.Slate), "b", now).copy(status = Status.Archived)
            fun start(m: Memo) = stageLibrary(Backup(listOf(m), listOf(m), emptyList(), listOf(LabelLook("Garden", Paper.Teal, now))), setOf(m.id))
            val a = start(first)
            val b = start(second)
            val c = SyncDevice()
            // Lose the first write response after commit, then recover by reading the change trail.
            val lost = runCatching {
                a.syncRound { path, body ->
                    call(path, body).also { if (path.endsWith("/write")) throw java.io.IOException() }
                }
            }
            check(lost.exceptionOrNull() is java.io.IOException)
            check(a.memoStates(listOf(first))["a"] == MemoSync.Pending)
            listOf(b, a, c).forEach(::drain)
            for (phone in listOf(a, b, c)) {
                check(phone.last == 3L)
                check(phone.memoStates(listOf(first, second)).values.all { it == MemoSync.Confirmed })
                check(phone.entries.getValue("labels").here.jsonObject["Garden"] == JsonPrimitive("teal"))
            }
            val fourth = start(first.copy(title = "Different text"))
            drain(fourth)
            drain(a)
            check(a.memoStates(listOf(first))["a"] == MemoSync.Conflict)
            println("Independent libraries, lost reply, fresh reader and collision passed")
        } finally {
            check(dir.deleteRecursively())
        }
    }
}
