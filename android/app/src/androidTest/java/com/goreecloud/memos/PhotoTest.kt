package com.goreecloud.memos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.memos.data.PhotoProblem
import com.goreecloud.memos.data.PhotoReader
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Real reading on the phone, of a page that is drawn here. */
@RunWith(AndroidJUnit4::class)
class PhotoTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Drawn()).around(compose)

    private val cake = listOf("LEMON CAKE", "200 g flour", "150 g sugar", "3 eggs", "2 lemons", "120 g butter", "35 minutes at 180 °C")
    private val file = File(app.cacheDir, "test-photo.jpg")
    @After fun clean() { file.delete() }

    // The engine needs this much of Android's browser part. The emulator with Android 8 has an older one.
    private val canRead get() = (WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0) >= 97

    /** On wood, a little askew and half in a shadow, held the way the camera noted. */
    private fun page(lines: List<String>, held: Int = ExifInterface.ORIENTATION_NORMAL) {
        val picture = Bitmap.createBitmap(1500, 1700, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(picture).apply {
            drawColor(Color.rgb(138, 93, 59)); rotate(-3f, 750f, 850f)
            paint.color = Color.rgb(250, 245, 232); drawRect(260f, 150f, 1240f, 1560f, paint)
            paint.color = Color.rgb(47, 42, 32)
            lines.forEachIndexed { i, line -> paint.typeface = Typeface.create(Typeface.SERIF, if (i == 0) Typeface.BOLD else Typeface.NORMAL); paint.textSize = if (i == 0) 76f else 58f; drawText(line, 350f, 300f + i * 110f, paint) }
            paint.shader = LinearGradient(260f, 150f, 1240f, 1560f, intArrayOf(0, 0, 0x80000000.toInt(), 0x80000000.toInt()), floatArrayOf(0f, .45f, .6f, 1f), Shader.TileMode.CLAMP); drawRect(260f, 150f, 1240f, 1560f, paint)
        }
        val stored = if (held == ExifInterface.ORIENTATION_ROTATE_90) Bitmap.createBitmap(picture, 0, 0, 1500, 1700, Matrix().apply { postRotate(270f) }, true) else picture
        file.outputStream().use { stored.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (held != ExifInterface.ORIENTATION_NORMAL) ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "$held"); saveAttributes() }
    }

    private fun wait(text: String, long: Long = 10_000) = compose.waitUntil(long) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun tap(label: String) = compose.onNodeWithContentDescription(label).performClick()
    private fun picture(name: String) { compose.waitForIdle(); photograph(name) }

    /** As if the gallery had handed over the photo. */
    private fun hand() = compose.runOnUiThread {
        val model = ViewModelProvider(compose.activity)[MemosModel::class.java]
        model.photo.read(model.editorFor(model.writing.value!!)) { read { file.inputStream() } }
    }

    @Test fun thePhoneReadsAPageByItself() {
        page(cake)
        if (!canRead) try { runBlocking { PhotoReader(app).read { file.inputStream() } }; fail("read without an engine") } catch (problem: PhotoProblem) { assertTrue(problem.message!!.contains("Android System WebView")); return }
        val read = runBlocking { PhotoReader(app).read { file.inputStream() } }
        assertEquals(cake, read.lines.map { it.text }); assertEquals(0, read.turns)
        page(cake, ExifInterface.ORIENTATION_ROTATE_90)
        val turned = runBlocking { PhotoReader(app).read { file.inputStream() } }
        assertEquals(cake, turned.lines.map { it.text }); assertEquals("the note of the camera was not used", 0, turned.turns); assertTrue(turned.picture.height > turned.picture.width)
    }

    @Test fun aFileThatIsNoPictureSaysSo() {
        file.writeText("words")
        try { runBlocking { PhotoReader(app).read { file.inputStream() } }; fail("opened") } catch (problem: PhotoProblem) { assertEquals("This file cannot be opened as a picture.", problem.message) }
    }

    @Test fun thePhotoOfTheCameraIsNotKept() {
        val reader = PhotoReader(app)
        assertEquals("content", reader.place().scheme); file.writeText("words"); val taken = File(app.cacheDir, "photo/photo.jpg"); file.copyTo(taken)
        try { runBlocking { reader.readTaken() } } catch (_: PhotoProblem) { }
        assertFalse(taken.exists())
    }

    @Test fun whatWasFoundIsShownFirstAndThenGoesIntoTheMemo() {
        wait("Still to do"); compose.onNodeWithText("New Memo").performClick(); compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Title").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Title").performTextReplacement("Lemon cake"); compose.onNodeWithContentDescription("Write something").performTextReplacement("For Sunday, when Ana comes.")
        tap("Text from a photo"); wait("Take a photo"); compose.onNodeWithText("Choose a photo").assertIsDisplayed(); picture("photo-choose")
        page(cake); hand()
        if (!canRead) { compose.waitUntil(30_000) { compose.onAllNodesWithText("Android System WebView", substring = true).fetchSemanticsNodes().isNotEmpty() }; picture("photo-old-phone") }
        assumeTrue("Android's browser part is too old on this emulator", canRead)
        wait("Found in your photo", 60_000); wait("6 of 7 lines"); picture("photo-found")
        compose.onNodeWithContentDescription("Line 3").performScrollTo().performTextReplacement("4 eggs"); compose.onNodeWithContentDescription("Leave out line 6").performScrollTo().performClick(); wait("5 of 7 lines")
        compose.onNodeWithText("Text").performScrollTo().performClick(); wait("200 g flour\n150 g sugar\n4 eggs\n2 lemons\n120 g butter"); compose.onNodeWithText("List").performClick()
        compose.onNodeWithText("Add to memo").performClick(); wait("5 items added from your photo"); wait("4 eggs"); wait("For Sunday, when Ana comes."); picture("photo-added")
        compose.onNodeWithText("Undo").performClick(); gone("4 eggs"); gone("5 items added from your photo"); wait("For Sunday, when Ana comes.")
        tap("Redo"); wait("4 eggs"); compose.onNodeWithText("Done").performClick(); compose.waitUntil(10_000) { app.store.all().any { it.title == "Lemon cake" && it.items.size == 5 } }
    }
}
