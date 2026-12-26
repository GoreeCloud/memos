package com.goreecloud.memos

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Choices
import com.goreecloud.memos.data.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

private val app get() = ApplicationProvider.getApplicationContext<MemosApp>()

/** Every test begins with the memos of the approved drawings. */
private class Drawn : ExternalResource() {
    override fun before() {
        app.choices.change(Choices(look = Look.Light))
        val db = app.store.writableDatabase
        for (table in listOf("history", "memos", "drafts")) db.delete(table, null, null)
        fun ago(hours: Long) = Instant.now().minus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MILLIS).toString()
        fun one(id: String, draft: Draft, hours: Long, pinned: Boolean = false, status: Status = Status.Active) = create(draft, id, ago(hours)).copy(pinned = pinned, status = status)
        val memos = listOf(
            one("groceries", Draft("Groceries", labels = listOf("Home"), color = Paper.Moss, items = listOf("Eggs", "Lemons", "Olive oil", "Oat milk", "Rice").mapIndexed { i, it -> Item("$i", it, i > 2) }), 1, true),
            one("cabin", Draft("Cabin weekend", "**Leave Friday by 4 pm.** Keys are in the lockbox.\n\nPacking is in [[memo:packing]].", listOf("Travel"), color = Paper.Sky), 26, true),
            one("dentist", Draft(body = "Call the dentist before Tuesday", color = Paper.Sand), 2, true),
            one("tomatoes", Draft("Tomatoes", "Start the seeds inside in February, eight weeks before the last frost.", listOf("Garden")), 100),
            one("birthday", Draft(body = "A birthday should leave the day a little brighter", color = Paper.Rose), 120),
            one("books", Draft("Books", "The one Ana talked about", listOf("Reading"), color = Paper.Iris), 121),
            one("packing", Draft("Packing", labels = listOf("Travel"), color = Paper.Sky, items = listOf("Rain shell", "Headlamp", "First aid kit", "Board game", "Boots").mapIndexed { i, it -> Item("$i", it, i == 4) }), 130),
            one("package", Draft("Package for Ana", "Post office closes at 5", color = Paper.Iris), 140),
            one("backpack", Draft("Backpack repair", "New buckle, 25 mm", listOf("Ideas"), color = Paper.Moss), 150),
            one("old", Draft("Old plan", "Not needed"), 900, status = Status.Archived),
            one("gone", Draft("Gone", "Deleted"), 900, status = Status.Trashed),
        )
        app.store.restore(Backup(memos, memos, emptyList()))
    }
}

@RunWith(AndroidJUnit4::class)
class BoardTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)

    @Before fun board() { wait("Groceries") }

    private fun wait(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun tap(label: String) = compose.onNodeWithContentDescription(label).performClick()
    private fun stored(id: String) = app.store.get(id)!!
    private fun until(what: () -> Boolean) = compose.waitUntil(10_000, what)
    private fun back() { compose.waitForIdle(); compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }

    /** A sheet is a window of its own, so it needs the back action of the phone. */
    private fun closeSheet() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size == 1 }
    }

    /** Taps the title of a memo, not a link or a tick in the middle of it. */
    private fun open(memo: String) = compose.onNodeWithText(memo).performTouchInput { click(Offset(30f, 45f)) }

    private fun picture(name: String) {
        compose.waitForIdle()
        Thread.sleep(700)
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        File(app.getExternalFilesDir("screens"), "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theBoardLooksLikeTheDrawing() {
        picture("board-light")
        // The row of labels is off until somebody switches it on.
        compose.onAllNodesWithText("All").assertCountEquals(0)
        tap("Use the dark theme"); compose.onNodeWithContentDescription("Use the light theme").assertIsDisplayed()
        assertEquals(Look.Dark, app.choices.choices.value.look)
        picture("board-dark")
    }

    @Test fun aTickAPinAndTheTrashAreKept() {
        compose.onAllNodesWithText("Eggs").onFirst().performClick(); until { stored("groceries").items[0].done }
        wait("3 of 5 done")
        tap("Unpin: Groceries"); until { !stored("groceries").pinned }
        compose.onNodeWithText("Undo").performClick(); until { stored("groceries").pinned }
        assertEquals("a tick is not a new date", app.store.history("groceries").last().updatedAt, stored("groceries").updatedAt)
        compose.onNodeWithText("Cabin weekend").performTouchInput { longClick() }; wait("Move to trash")
        picture("memo-menu")
        compose.onNodeWithText("Move to trash").performClick(); gone("Cabin weekend")
        assertEquals(Status.Trashed, stored("cabin").status)
        compose.onNodeWithText("Trash").performClick(); wait("Gone"); wait("Cabin weekend")
        picture("trash")
        tap("Restore: Cabin weekend"); gone("Cabin weekend"); until { stored("cabin").status == Status.Active }
        compose.onNodeWithText("Empty trash").performClick(); compose.onNodeWithText("Delete for good").performClick(); wait("The trash is empty")
        assertEquals(null, app.store.get("gone"))
    }

    @Test fun labelsAreInTheSearchAndTheRowComesBackWithASwitch() {
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Search memos").performClick(); wait("Labels")
        picture("labels-search")
        compose.onAllNodesWithText("Travel").onFirst().performClick(); gone("Groceries"); wait("Cabin weekend"); wait("Show all")
        compose.onNodeWithText("Show all").performClick(); wait("Groceries")
        compose.onNodeWithText("Search memos").performClick(); wait("Labels")
        compose.onNode(hasSetTextAction() and hasContentDescription("Search memos")).performTextInput("lockb"); gone("Groceries"); wait("1 memo found")
        back(); wait("Groceries")
        compose.onNodeWithText("Settings").performClick(); wait("Appearance")
        picture("settings")
        compose.onNodeWithText("Memo size, how much shows, labels").performClick(); wait("Labels above the board")
        val switch = compose.onNode(isToggleable() and hasText("Labels above the board"))
        switch.assertIsOff(); picture("settings-board"); switch.performClick(); switch.assertIsOn()
        back(); back(); wait("All")
        compose.onNodeWithText("All").assertIsSelected()
        compose.onAllNodesWithText("Garden").onFirst().performClick(); gone("Groceries"); compose.onNodeWithText("All").assertIsNotSelected()
    }

    @Test fun aMemoIsWrittenLinkedAndFoundAgain() {
        tap("New memo"); wait("Write something")
        val body = compose.onNode(hasSetTextAction() and hasContentDescription("Write something"))
        compose.onNode(hasSetTextAction() and hasContentDescription("Title")).performTextInput("Trip")
        body.performClick(); body.performTextInput("Take what is in [[pack"); wait("Package for Ana")
        picture("link")
        compose.onAllNodesWithText("Packing").onLast().performClick()
        until { app.store.drafts().singleOrNull()?.draft?.body == "Take what is in [[memo:packing]]" }
        tap("Save and go back"); wait("Trip")
        until { app.store.drafts().isEmpty() }
        val trip = app.store.all().single { it.title == "Trip" }
        assertEquals("Take what is in [[memo:packing]]", trip.body)
        open("Trip"); wait("Saved")
        tap("Bold"); tap("Color"); tap("Rose"); picture("color"); closeSheet()
        compose.onNodeWithText("Done").performClick(); until { stored(trip.id).color == Paper.Rose }
    }

    @Test fun aListIsWrittenItemByItem() {
        open("Cabin weekend"); wait("Saved"); picture("editor-text")
        tap("Save and go back"); wait("Groceries")
        open("Groceries"); wait("Add item"); picture("editor-list")
        compose.onNodeWithText("Add item").performClick()
        compose.onNode(hasSetTextAction() and hasContentDescription("Item") and hasText("")).performTextInput("Tea\nFlour")
        picture("editor-list-typing")
        compose.onNodeWithText("Done").performClick()
        until { stored("groceries").items.map { it.text } == listOf("Eggs", "Lemons", "Olive oil", "Tea", "Flour", "Oat milk", "Rice") }
    }

    @Test fun turningThePhoneAndLeavingKeepEveryWord() {
        tap("New memo"); wait("Write something")
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextInput("Half a sent")
        compose.activityRule.scenario.recreate(); wait("Half a sent")
        compose.onNode(hasSetTextAction() and hasContentDescription("Write something")).performTextReplacement("Half a sentence")
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        until { app.store.drafts().singleOrNull()?.draft?.body == "Half a sentence" }
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        tap("Save and go back"); wait("Half a sentence")
        assertTrue(app.store.drafts().isEmpty())
    }

    @Test fun anInterruptedMemoIsOfferedAndEarlierVersionsComeBack() {
        val target = DraftTarget("tomatoes", 1)
        app.store.keepDraft("d-9", stored("tomatoes").draft.copy(title = "Tomatoes and basil"), target, 0)
        compose.activityRule.scenario.onActivity { androidx.lifecycle.ViewModelProvider(it)[MemosModel::class.java].read() }
        wait("You were not finished"); picture("unfinished")
        compose.onNodeWithText("Go on").performClick(); wait("Saved")
        compose.onNodeWithText("Done").performClick(); until { stored("tomatoes").title == "Tomatoes and basil" }
        wait("Tomatoes and basil"); gone("You were not finished")
        open("Tomatoes and basil"); wait("Saved")
        tap("More actions"); compose.onNodeWithText("Earlier versions").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Version 1", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Version 1", substring = true).performClick(); picture("history")
        compose.onNodeWithText("Go back to this version").performClick(); until { stored("tomatoes").title == "Tomatoes" }
        assertEquals(3L, stored("tomatoes").revision)
    }

    @Test fun manyMemosAreMovedTogether() {
        compose.onNodeWithText("Groceries").performTouchInput { longClick() }; wait("Select")
        compose.onNodeWithText("Select").performClick(); wait("1 selected")
        compose.onNodeWithText("Cabin weekend").performClick(); wait("2 selected"); picture("selecting")
        tap("Archive"); until { stored("cabin").status == Status.Archived && stored("groceries").status == Status.Archived }
        compose.onNodeWithText("Undo").performClick(); until { stored("cabin").pinned && stored("groceries").pinned }
    }
}
