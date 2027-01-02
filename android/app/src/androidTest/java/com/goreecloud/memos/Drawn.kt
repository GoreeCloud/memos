package com.goreecloud.memos

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Look
import org.junit.rules.ExternalResource
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

val app get() = ApplicationProvider.getApplicationContext<MemosApp>()

/** Every test begins with the memos of the approved drawings. */
class Drawn : ExternalResource() {
    override fun before() {
        app.numbers.turn(false); app.numbers.delete()
        app.choices.change(Choices(look = Look.Light, welcomed = true, tipsOff = true))
        val db = app.store.writableDatabase
        for (table in listOf("history", "memos", "drafts", "labels")) db.delete(table, null, null)
        fun ago(hours: Long) = Instant.now().minus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MILLIS).toString()
        fun one(id: String, draft: Draft, hours: Long, pinned: Boolean = false, status: Status = Status.Active) = create(draft, id, ago(hours)).copy(pinned = pinned, status = status)
        val memos = listOf(
            one("groceries", Draft("Groceries", labels = listOf("Home"), color = Paper.Green, items = listOf("Eggs", "Lemons", "Olive oil", "Oat milk", "Rice").mapIndexed { i, it -> Item("$i", it, i > 2) }), 1, true),
            one("cabin", Draft("Cabin weekend", "**Leave Friday by 4 pm.** Keys are in the lockbox.\n\nPacking is in [[memo:packing]].", listOf("Travel"), color = Paper.Sky), 26, true),
            one("dentist", Draft(body = "Call the dentist before Tuesday", color = Paper.Sand), 2, true),
            one("tomatoes", Draft("Tomatoes", "Start the seeds inside in February, eight weeks before the last frost.", listOf("Garden")), 100),
            one("birthday", Draft(body = "A birthday should leave the day a little brighter", color = Paper.Rose), 120),
            one("books", Draft("Books", "The one Ana talked about", listOf("Reading"), color = Paper.Lavender), 121),
            one("packing", Draft("Packing", labels = listOf("Travel"), color = Paper.Sky, items = listOf("Rain shell", "Headlamp", "First aid kit", "Board game", "Boots").mapIndexed { i, it -> Item("$i", it, i == 4) }), 130),
            one("package", Draft("Package for Ana", "Post office closes at 5", color = Paper.Lavender), 140),
            one("backpack", Draft("Backpack repair", "New buckle, 25 mm", listOf("Ideas"), color = Paper.Green), 150),
            one("old", Draft("Old plan", "Not needed"), 900, status = Status.Archived),
            one("gone", Draft("Gone", "Deleted"), 900, status = Status.Trashed),
        )
        app.store.restore(Backup(memos, memos, emptyList()))
    }
}

fun save(name: String, picture: Bitmap) = File(app.getExternalFilesDir("screens"), "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

/** The whole screen as it is now. */
fun photograph(name: String) {
    Thread.sleep(700)
    save(name, InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return)
}
