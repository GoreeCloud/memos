package com.goreecloud.memos

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Look
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BoardTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)

    @Before fun board() { wait("Still to do"); compose.onNodeWithText("Memos").performClick(); wait("All memos"); wait("Groceries") }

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

    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }

    @Test fun theBoardLooksLikeTheDrawing() {
        picture("board-light")
        // The row of labels is off until somebody switches it on.
        compose.onAllNodesWithText("All").assertCountEquals(0)
        // The switch is beside the search on the Dashboard.
        compose.onNodeWithText("Dashboard").performClick(); wait("Still to do"); tap("Use the dark theme"); compose.onNodeWithContentDescription("Use the light theme").assertIsDisplayed(); compose.onNodeWithText("Memos").performClick(); wait("All memos")
        assertEquals(Look.Dark, app.choices.choices.value.look)
        picture("board-dark")
    }

    @Test fun aTickAPinAndTheTrashAreKept() {
        compose.onAllNodesWithText("Eggs").onFirst().performClick(); until { stored("groceries").items[0].done }
        wait("3 of 5 done")
        tap("Unpin: Groceries"); until { !stored("groceries").pinned }
        compose.onNodeWithText("Undo").performClick(); until { stored("groceries").pinned }
        assertEquals("a tick is not a new date", app.store.history("groceries").last().updatedAt, stored("groceries").updatedAt)
        tap("More actions: Cabin weekend"); wait("Move to trash")
        picture("memo-menu")
        compose.onNodeWithText("Move to trash").performClick(); gone("Cabin weekend")
        assertEquals(Status.Trashed, stored("cabin").status)
        compose.onNodeWithText("Menu").performClick(); wait("Unfinished"); compose.onNodeWithText("Trash").performClick(); wait("Gone"); wait("Cabin weekend")
        picture("trash")
        tap("Restore: Cabin weekend"); gone("Cabin weekend"); until { stored("cabin").status == Status.Active }
        compose.onNodeWithText("Empty trash").performClick(); compose.onNodeWithText("Delete for good").performClick(); wait("The trash is empty")
        assertEquals(null, app.store.get("gone"))
    }

    @Test fun theToolsChooseWhatShowsInWhichOrderAndHowLarge() {
        // No search here. It is on the Dashboard.
        compose.onAllNodesWithText("Search memos").assertCountEquals(0); compose.onAllNodesWithText("Search all memos").assertCountEquals(0); picture("memos-tools")
        compose.onNodeWithText("All memos").performClick(); wait("Organize"); picture("organize")
        compose.onNodeWithText("Lists").performClick(); gone("Books"); compose.onNodeWithText("By name").performClick(); until { app.choices.choices.value.memoOrder == MemoOrder.Title }
        compose.onNodeWithText("One wide").performScrollTo().performClick(); until { app.choices.choices.value.columns == com.goreecloud.memos.data.Columns.Wide }; closeSheet(); wait("Groceries"); picture("memos-lists")
        tap("Show two beside each other"); until { app.choices.choices.value.columns == com.goreecloud.memos.data.Columns.Comfortable }
        // By name, Tomatoes is below the edge. Books is in sight.
        tap("Show all memos"); wait("All memos"); wait("Books")
        tap("Find by color"); wait("Find by color"); picture("find-by-color"); compose.onNodeWithText("Green").performClick(); gone("Books"); wait("Groceries")
        // The way back first ends what is chosen here, then it leaves.
        back(); wait("All memos"); wait("Books")
        tap("Select several"); wait("Tap what you want"); compose.onNodeWithText("Books").performClick(); wait("1 selected"); tap("Stop selecting"); wait("All memos")
        back(); wait("Still to do")
    }

    @Test fun aLabelShowsItsMemosAndTheRowComesBackWithASwitch() {
        compose.onNodeWithText("Labels").performClick(); wait("New label"); compose.onNodeWithText("Travel").performClick(); wait("Cabin weekend"); gone("Groceries"); compose.onNode(hasText("Travel") and hasText("2")).assertExists()
        tap("Show all memos"); wait("Groceries")
        compose.onNodeWithText("Menu").performClick(); wait("Unfinished"); compose.onNodeWithText("Settings").performClick(); wait("Appearance")
        compose.onNodeWithText("Board").performClick(); wait("Labels above the board")
        val switch = compose.onNode(isToggleable() and hasText("Labels above the board"))
        switch.assertIsOff(); picture("settings-board"); switch.performClick(); switch.assertIsOn()
        compose.onNodeWithText("Memos").performClick(); wait("All")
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
        tap("Bold"); tap("Color"); wait("Your own color")
        val rose = compose.onNodeWithText("Rose")
        rose.performScrollTo().performClick(); rose.assertIsSelected()
        picture("color"); closeSheet()
        compose.onNodeWithText("Done").performClick(); until { stored(trip.id).color == Paper.Rose }
    }

    @Test fun aColorOfYourOwnIsMadeAndRemembered() {
        tap("More actions: Groceries"); wait("Move to trash"); compose.onNodeWithContentDescription("Green").assertIsSelected(); picture("colors-circles")
        tap("All colors"); wait("Your own color"); picture("colors-all")
        compose.onNodeWithText("Purple").performClick(); until { stored("groceries").color == Paper.Purple }
        compose.onNodeWithText("Your own color").performScrollTo().performClick(); wait("Use this color")
        val typed = compose.onNode(hasSetTextAction() and hasContentDescription("Color as HEX"))
        typed.performTextReplacement("#12"); wait("Write it like #3E8FB0"); compose.onNodeWithText("Use this color").assertIsNotEnabled()
        // A drag to the corner gives the strongest and brightest color. The sheet stays where it is.
        compose.onNodeWithContentDescription("Strength and brightness").performTouchInput { down(center); moveTo(Offset(width - 1f, 1f)); up() }; gone("Write it like #3E8FB0")
        compose.onNodeWithText("Use this color").assertIsEnabled()
        typed.performTextReplacement("3e8fb0"); picture("colors-own")
        compose.onNodeWithText("Use this color").performScrollTo().performClick(); until { stored("groceries").color.id == "#3e8fb0" }
        assertEquals(listOf("#3e8fb0", "purple"), app.choices.choices.value.recent.map { it.id })
        gone("Your own color"); compose.onNodeWithContentDescription("#3E8FB0").assertIsSelected(); compose.onNodeWithContentDescription("Purple").assertIsDisplayed()
        compose.runOnUiThread { app.choices.change(app.choices.choices.value.copy(look = Look.Dark)) }; picture("colors-circles-dark")
    }

    private fun left(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().positionInRoot.x

    @Test fun aLongMemoOpensInPlaceAndNoneChangesItsColumn() {
        val speech = (1..9).joinToString("\n\n") { "Part $it. When we met, it was raining, and you had the only umbrella on the whole street." } + "\n\nThe very end."
        app.store.add(Draft("Tools", items = List(14) { Item("$it", "Tool ${it + 1}", false) })); app.store.add(Draft("Speech for Ana", speech, color = Paper.Yellow), pinned = true); wait("Speech for Ana")
        val seen = listOf("Speech for Ana", "Groceries", "Cabin weekend", "Call the dentist before Tuesday").filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        val before = seen.associateWith(::left); val high = compose.onNodeWithContentDescription("See more: Speech for Ana").fetchSemanticsNode().boundsInRoot.top
        picture("see-more"); tap("See more: Speech for Ana"); wait("The very end."); picture("see-less")
        for (title in seen) if (compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()) assertEquals(title, before[title], left(title))
        compose.onNodeWithContentDescription("See less: Speech for Ana").performScrollTo().performClick(); gone("The very end.")
        until { compose.onAllNodesWithContentDescription("See more: Speech for Ana").fetchSemanticsNodes().singleOrNull()?.boundsInRoot?.top == high }
        for (title in seen) assertEquals(title, before[title], left(title))
        compose.onAllNodesWithContentDescription("See more: Groceries").assertCountEquals(0)
        compose.onNode(hasScrollToKeyAction()).performScrollToNode(hasText("Tools")); tap("See 6 more: Tools")
        compose.onNode(hasScrollToKeyAction()).performScrollToNode(hasContentDescription("See less: Tools")); wait("Tool 14")
    }

    @Test fun undoAndRedoTakeBackWordsTicksListsAndColors() {
        open("Tomatoes"); wait("Saved"); val undo = compose.onNodeWithContentDescription("Undo"); val redo = compose.onNodeWithContentDescription("Redo"); undo.assertIsNotEnabled(); redo.assertIsNotEnabled()
        val body = compose.onNode(hasSetTextAction() and hasContentDescription("Write something")); val start = stored("tomatoes").body
        fun words() = body.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        body.performTextReplacement("Seeds\nSoil"); undo.assertIsEnabled(); tap("Turn the text into a list"); wait("Add item"); tap("Color"); wait("Your own color"); compose.onNodeWithText("Coral").performScrollTo().performClick(); closeSheet(); picture("undo")
        undo.performClick(); undo.performClick(); until { compose.onAllNodesWithText("Add item").fetchSemanticsNodes().isEmpty() }; assertEquals("Seeds\nSoil", words())
        undo.performClick(); assertEquals(start, words()); undo.assertIsNotEnabled()
        repeat(3) { redo.performClick() }; wait("Add item"); redo.assertIsNotEnabled(); compose.onNodeWithText("Done").performClick()
        until { stored("tomatoes").let { it.color == Paper.Coral && it.items.map { item -> item.text } == listOf("Seeds", "Soil") } }
    }

    @Test fun anOldColorIsShownAsTheNearestOfToday() {
        app.store.add(Draft("From before", color = Paper.of("moss")!!)); wait("From before")
        tap("More actions: From before"); wait("Move to trash"); compose.onNodeWithContentDescription("Green").assertIsSelected()
        assertEquals("moss", app.store.all().single { it.title == "From before" }.color.id)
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
        tap("Save and go back"); wait("All memos"); wait("Half a sentence")
        until { app.store.all().any { it.body == "Half a sentence" } && app.store.drafts().isEmpty() }
    }

    @Test fun anInterruptedMemoIsOfferedAndEarlierVersionsComeBack() {
        val target = DraftTarget("tomatoes", 1)
        app.store.keepDraft("d-9", stored("tomatoes").draft.copy(title = "Tomatoes and basil"), target, 0)
        compose.activityRule.scenario.onActivity { androidx.lifecycle.ViewModelProvider(it)[MemosModel::class.java].read() }
        compose.onNodeWithText("Menu").performClick(); compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Unfinished, 1").fetchSemanticsNodes().isNotEmpty() }; tap("Unfinished, 1"); wait("You were not finished"); picture("unfinished")
        compose.onNodeWithText("Go on").performClick(); wait("Saved")
        compose.onNodeWithText("Done").performClick(); until { stored("tomatoes").title == "Tomatoes and basil" }
        wait("Nothing is unfinished"); compose.onNodeWithText("Memos").performClick(); wait("Tomatoes and basil")
        open("Tomatoes and basil"); wait("Saved")
        tap("More actions"); compose.onNodeWithText("Earlier versions").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Version 1", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Version 1", substring = true).performClick(); picture("history")
        compose.onNodeWithText("Go back to this version").performClick(); until { stored("tomatoes").title == "Tomatoes" }
        assertEquals(3L, stored("tomatoes").revision)
    }

    @Test fun aSearchIsStillThereAfterReadingAMemo() {
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Dashboard").performClick(); wait("Search all memos"); compose.onNodeWithText("Search all memos").performClick()
        compose.onNode(hasSetTextAction() and hasContentDescription("Search all memos")).performTextInput("lockb"); wait("1 memo"); picture("search-word")
        open("Cabin weekend"); wait("1 of 1")
        // The word was looked for in the memo as well. The first step back ends that.
        back(); wait("Saved"); tap("Save and go back")
        wait("1 memo"); compose.onAllNodesWithText("Groceries").assertCountEquals(0)
    }

    private fun hold(text: String) = compose.onNodeWithText(text).performTouchInput { longClick() }

    @Test fun manyMemosArePinnedArchivedAndDeletedTogether() {
        // Holding a memo is enough to begin.
        hold("Tomatoes"); wait("1 selected"); compose.onAllNodesWithText("Dashboard").assertCountEquals(0)
        compose.onNodeWithText("Books").performClick(); wait("2 selected"); picture("selecting")
        compose.onNodeWithText("Pin").performClick(); until { stored("tomatoes").pinned && stored("books").pinned }; wait("2 memos pinned"); wait("Dashboard")
        compose.onNodeWithText("Undo").performClick(); until { !stored("tomatoes").pinned && !stored("books").pinned }
        // One that is pinned already stays pinned, and gets no new version.
        val before = stored("groceries").revision
        hold("Groceries"); compose.onNodeWithText("Tomatoes").performClick(); wait("2 selected"); compose.onNodeWithText("Pin").performClick(); until { stored("tomatoes").pinned }
        assertEquals(before, stored("groceries").revision)
        hold("Groceries"); compose.onNodeWithText("Cabin weekend").performClick(); wait("2 selected"); wait("Unpin")
        compose.onNodeWithText("Archive").performClick(); until { stored("cabin").status == Status.Archived && stored("groceries").status == Status.Archived }
        compose.onNodeWithText("Undo").performClick(); until { stored("cabin").pinned && stored("groceries").pinned }
        wait("Groceries"); hold("Groceries"); tap("Select all"); wait("9 selected"); compose.onNodeWithText("Delete").performClick(); until { app.store.all().none { it.status == Status.Active } }
        compose.onNodeWithText("Undo").performClick(); until { app.store.all().count { it.status == Status.Active } == 9 }
        // A second tap leaves a memo out, and the last one ends it.
        wait("Groceries"); hold("Groceries"); wait("1 selected"); compose.onNodeWithText("Groceries").performClick(); gone("1 selected"); wait("All memos")
    }

    @Test fun manyMemosAreLabeledTogether() {
        app.store.colorLabel("Travel", Paper.Sky)
        hold("Cabin weekend"); compose.onNodeWithText("Groceries").performClick(); wait("2 selected"); compose.onNodeWithText("Label").performClick(); wait("Labels for 2 memos")
        val travel = compose.onNode(isToggleable() and hasText("Travel")); val garden = compose.onNode(isToggleable() and hasText("Garden"))
        compose.onNode(isToggleable() and hasText("Travel") and hasText("1 of 2 memos")).assertExists(); garden.assertIsOff(); picture("labels-many")
        // A tap gives it to all, the next one takes it from all.
        travel.performClick(); wait("All 2 memos"); travel.assertIsOn(); until { "Travel" in stored("groceries").labels && "Travel" in stored("cabin").labels }
        travel.performClick(); until { "Travel" !in stored("groceries").labels && "Travel" !in stored("cabin").labels }; travel.assertIsOff()
        garden.performClick(); until { "Garden" in stored("groceries").labels && "Garden" in stored("cabin").labels }
        assertEquals("other labels stay", listOf("Home", "Garden"), stored("groceries").labels)
        compose.onNode(hasSetTextAction() and hasContentDescription("Find or add a label")).performTextInput("Soon"); tap("Add this label")
        until { "Soon" in stored("groceries").labels && "Soon" in stored("cabin").labels }
        compose.onNodeWithText("Done").performClick(); wait("All memos"); gone("Labels for 2 memos")
    }

    @Test fun manyMemosAreDeletedForGoodOnlyAfterAYes() {
        compose.onNodeWithText("Menu").performClick(); wait("Unfinished"); compose.onNodeWithText("Trash").performClick(); wait("Gone")
        hold("Gone"); wait("1 selected"); compose.onAllNodesWithText("Label").assertCountEquals(0)
        compose.onNodeWithText("Delete").performClick(); wait("Delete 1 memo for good?"); picture("delete-for-good"); compose.onNodeWithText("Keep it").performClick(); wait("1 selected"); assertEquals("gone", stored("gone").id)
        compose.onNodeWithText("Delete").performClick(); wait("Delete 1 memo for good?"); compose.onNodeWithText("Delete for good").performClick(); until { app.store.get("gone") == null }
    }
}
