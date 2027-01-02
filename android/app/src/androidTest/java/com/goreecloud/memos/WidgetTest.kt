package com.goreecloud.memos

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.memos.core.*
import com.goreecloud.memos.data.Shown
import com.goreecloud.memos.ui.light
import com.goreecloud.memos.ui.night
import com.goreecloud.memos.widget.BoardWidget
import com.goreecloud.memos.widget.Known
import com.goreecloud.memos.widget.ListWidget
import com.goreecloud.memos.widget.Widgets
import com.goreecloud.memos.widget.WriteWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class WidgetTest {
    @get:Rule val drawn = Drawn()
    private val tools = InstrumentationRegistry.getInstrumentation()

    private fun mode(dark: Boolean): Context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO })
    private val known get() = Known(app.store.all().sortedWith(boardOrder))
    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()
    private fun View.words() = all().filterIsInstance<TextView>().filter { it.isShown || it.rootView.parent == null && it.visibility == View.VISIBLE }.map { it.text.toString() }.filter { it.isNotEmpty() }

    /** Draws a widget as the home screen does, in light and dark, and checks that nothing sticks out. */
    private fun show(name: String, width: Int, height: Int, make: (SizeF) -> RemoteViews): View {
        lateinit var last: View
        for (dark in listOf(true, false)) tools.runOnMainSync {
            val context = mode(dark)
            val density = context.resources.displayMetrics.density
            val parent = FrameLayout(context)
            last = make(SizeF(width.toFloat(), height.toFloat())).apply(context, parent)
            parent.addView(last)
            val w = (width * density).roundToInt(); val h = (height * density).roundToInt()
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            parent.layout(0, 0, w, h)
            save("widget-$name-${if (dark) "dark" else "light"}", Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) })
            for (text in parent.all().filterIsInstance<TextView>().filter { it.visibility == View.VISIBLE && it.text.isNotEmpty() }) {
                val place = android.graphics.Rect(0, 0, text.width, text.height); parent.offsetDescendantRectToMyCoords(text, place)
                assertTrue("$name: ${text.text} ends at ${place.bottom} of $h", place.bottom <= h && place.right <= w)
            }
        }
        return last
    }

    @Test fun theListLooksLikeTheDrawing() {
        val list = { memo: String? -> { size: SizeF -> Widgets.list(app, 7, memo, known, size) } }
        assertEquals(listOf("Groceries", "Eggs", "Lemons", "Olive oil", "Oat milk", "Rice"), show("list", 216, 300, list("groceries")).words())
        assertTrue(show("list-low", 216, 190, list("groceries")).words().last().endsWith("more in Memos"))
        assertEquals(listOf("Groceries", "3", "left"), show("list-small", 111, 104, list("groceries")).words())
        assertEquals(listOf("Private until you choose", "Choose a list"), show("list-private", 280, 236, list(null)).words())
        assertEquals(listOf("This list is in the trash", "Choose another"), show("list-gone", 280, 236, list("gone")).words())
        assertEquals(listOf("Could not open your memos", "Nothing was lost.", "Try again"), show("problem", 280, 236) { Widgets.list(app, 7, "groceries", Known(null), it) }.words())
        for (item in 0..2) app.store.tick("groceries", "$item", true)
        assertEquals(listOf("All done", "5 of 5", "Start again"), show("list-done", 280, 236, list("groceries")).words())
    }

    @Test fun theBoardLooksLikeTheDrawing() {
        val board = { shown: Shown? -> { size: SizeF -> Widgets.board(app, 8, shown, known, size) } }
        val words = show("board", 376, 318, board(Shown.Pinned)).words()
        assertEquals("Pinned", words.first()); assertTrue("Call the dentist before Tuesday" in words && "and 2 done" in words)
        assertTrue(show("board-all", 376, 318, board(Shown.All)).words().any { it.contains("more") })
        show("board-narrow", 180, 260, board(Shown.All)); show("board-wide", 620, 360, board(Shown.All))
        assertEquals(listOf("Travel", "2", "memos"), show("board-small", 111, 104, board(Shown.Label("Travel"))).words())
        assertEquals(listOf("Private until you choose", "Choose memos"), show("board-private", 280, 236, board(null)).words())
        assertFalse("nothing from the archive or the trash", show("board-tall", 376, 700, board(Shown.All)).words().any { it.startsWith("Old plan") || it.startsWith("Gone") })
    }

    @Test fun writingFitsEverySize() {
        assertEquals(listOf("Write a memo"), show("write", 376, 72) { Widgets.write(app, it) }.words())
        assertEquals(listOf("Write"), show("write-narrow", 236, 62) { Widgets.write(app, it) }.words())
        show("write-high", 376, 110) { Widgets.write(app, it) }; show("write-small", 111, 104) { Widgets.write(app, it) }
    }

    @Test fun theColorsAreThoseOfTheApp() {
        fun same(name: String, id: Int, color: androidx.compose.ui.graphics.Color, dark: Boolean) = assertEquals("$name $dark", android.graphics.Color.valueOf(color.red, color.green, color.blue, color.alpha).toArgb(), mode(dark).getColor(id))
        for ((look, dark) in listOf(light to false, night to true)) {
            same("canvas", R.color.canvas, look.canvas, dark); same("text", R.color.text, look.text, dark); same("soft", R.color.soft, look.soft, dark); same("mark", R.color.mark, look.mark, dark)
            same("on mark", R.color.on_mark, look.onMark, dark); same("shade", R.color.shade, look.shade, dark); same("tonal", R.color.tonal, look.tonal, dark); same("brand", R.color.sunflower, look.brand, dark); same("on brand", R.color.on_brand, look.onBrand, dark)
            // Match by name rather than ordinal. A future Paper fails here until it has its own
            // resource, and every paper is compared in both appearances.
            for (paper in Paper.entries) {
                val resource = when (paper) {
                    Paper.Neutral -> R.color.paper_neutral
                    Paper.Red -> R.color.paper_red
                    Paper.Coral -> R.color.paper_coral
                    Paper.Orange -> R.color.paper_orange
                    Paper.Amber -> R.color.paper_amber
                    Paper.Yellow -> R.color.paper_yellow
                    Paper.Lime -> R.color.paper_lime
                    Paper.Green -> R.color.paper_green
                    Paper.Emerald -> R.color.paper_emerald
                    Paper.Teal -> R.color.paper_teal
                    Paper.Cyan -> R.color.paper_cyan
                    Paper.Sky -> R.color.paper_sky
                    Paper.Blue -> R.color.paper_blue
                    Paper.Indigo -> R.color.paper_indigo
                    Paper.Purple -> R.color.paper_purple
                    Paper.Lavender -> R.color.paper_lavender
                    Paper.Pink -> R.color.paper_pink
                    Paper.Rose -> R.color.paper_rose
                    Paper.Sand -> R.color.paper_sand
                    Paper.Slate -> R.color.paper_slate
                    Paper.Gray -> R.color.paper_gray
                    else -> error("$paper has no color here")
                }
                same(paper.id, resource, look.paper(paper), dark)
            }
        }
    }

    @Test fun aColorOfYourOwnReachesTheHomeScreen() {
        val own = Paper.of("#3e8fb0")!!
        val memo = create(Draft("Paint", items = listOf(Item("1", "Two liters", false)), color = own), "paint", now())
        val root = show("list-own", 216, 190) { Widgets.list(app, 7, "paint", Known(listOf(memo)), it) }.all().first { it.id == R.id.root }
        assertEquals(if (Build.VERSION.SDK_INT >= 31) own.shades.paper else null, root.backgroundTintList?.defaultColor)
        // The same view is used again for another memo. It must not keep the color.
        tools.runOnMainSync { Widgets.list(app, 7, "groceries", known, SizeF(216f, 190f)).reapply(mode(false), root) }
        assertNull(root.backgroundTintList)
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }
    private fun until(what: String, ready: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ready()) { assertTrue("waited for $what", System.currentTimeMillis() < end); Thread.sleep(80) }
    }

    /** A real widget on a real host: placed, chosen, ticked, changed from the app, taken away. */
    @Test fun aPlacedWidgetFollowsTheMemo() {
        shell("appwidget grantbind --package com.goreecloud.memos --user 0")
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 77)
        val shown = HashMap<Int, AppWidgetHostView>()
        try {
            tools.runOnMainSync { host.startListening() }
            fun place(type: Class<*>, width: Int, height: Int): Int {
                val id = host.allocateAppWidgetId()
                val size = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height) }
                assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, type), size))
                tools.runOnMainSync { shown[id] = host.createView(app, id, manager.getAppWidgetInfo(id)).apply { updateAppWidgetOptions(size) } }
                return id
            }
            fun words(id: Int): List<String> { var found = emptyList<String>(); tools.runOnMainSync { found = shown.getValue(id).words() }; return found }
            val list = place(ListWidget::class.java, 216, 300)
            val board = place(BoardWidget::class.java, 376, 318)
            place(WriteWidget::class.java, 376, 72)
            until("the private list") { "Private until you choose" in words(list) }
            until("the private board") { "Private until you choose" in words(board) }
            app.widgetChoices.chooseList(list, "groceries"); app.widgetChoices.chooseBoard(board, Shown.Pinned)
            app.scope.launchDraw(); until("the list") { "Eggs" in words(list) }; until("the board") { "Cabin weekend" in words(board) }

            tools.runOnMainSync { shown.getValue(list).all().first { it.contentDescription?.startsWith("Eggs") == true }.performClick() }
            until("the tick in the store") { app.store.get("groceries")!!.items[0].done }
            until("the tick on the board") { "and 3 done" in words(board) }
            // A change in the app reaches the home screen without anybody asking for it.
            app.store.update(app.store.get("cabin")!!) { revise(it, it.revision, now(), it.draft.copy(title = "Cabin in May")) }
            until("the new title") { "Cabin in May" in words(board) }
            app.store.update(app.store.get("groceries")!!) { revise(it, it.revision, now(), status = Status.Trashed) }
            until("the trash") { "This list is in the trash" in words(list) && "Groceries" !in words(board) }
            host.deleteAppWidgetId(list)
            until("the forgotten choice") { app.widgetChoices.list(list) == null }
        } finally {
            tools.runOnMainSync { host.stopListening() }
            host.deleteHost()
        }
    }

    @Test fun aLateTapChangesNothing() {
        assertTrue(app.store.tick("groceries", "0", true)!!.items[0].done)
        assertNull(app.store.tick("groceries", "0", true)); assertNull(app.store.tick("gone", "0", true)); assertNull(app.store.tick("groceries", "99", true))
        assertEquals(0, app.store.startAgain("groceries")!!.done); assertNull(app.store.startAgain("groceries"))
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchDraw() = launch { Widgets.draw(app) }
