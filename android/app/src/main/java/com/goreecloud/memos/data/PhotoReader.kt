package com.goreecloud.memos.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import com.goreecloud.memos.core.Found
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Says in words for people why a photo could not be read. */
class PhotoProblem(message: String) : Exception(message)

/** A photo that was read, and how often it has to be turned to the right before its words stand upright. */
class PhotoRead(val picture: Bitmap, val turns: Int, val lines: List<Found>)

// Letters are read best when a page is about this large. A small picture is made larger, up to twice.
private const val LARGE = 2200
private const val LONGEST_WAIT = 90_000L
private const val PLACE = "https://reader.invalid/"
private val FILES = mapOf("engine.js" to "text/javascript", "reader.js" to "text/javascript", "engine.wasm" to "application/wasm", "eng.traineddata" to "application/octet-stream")

/**
 * Reads the words in a photo on the phone itself, with the same engine as the web app. Android can only run that engine
 * inside its browser part. Memos has no internet permission, so nothing in there can reach the internet either.
 */
class PhotoReader(private val context: Context) {
    private val folder get() = File(context.cacheDir, "photo")
    private val taken get() = File(folder, "photo.jpg")

    /** Where the camera puts its photo. It is deleted as soon as it was read. */
    fun place(): Uri { forget(); folder.mkdirs(); return FileProvider.getUriForFile(context, context.packageName + ".photo", taken) }
    fun forget() { folder.deleteRecursively() }

    suspend fun readTaken(): PhotoRead = try { read { taken.inputStream() } } finally { withContext(Dispatchers.IO) { forget() } }
    suspend fun read(chosen: Uri): PhotoRead = read { context.contentResolver.openInputStream(chosen) ?: throw IOException() }

    suspend fun read(open: () -> InputStream): PhotoRead {
        val picture = withContext(Dispatchers.Default) { try { upright(open) } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: OutOfMemoryError) { null } } ?: throw PhotoProblem("This file cannot be opened as a picture.")
        val (turns, lines) = words(picture)
        return PhotoRead(picture, turns, lines)
    }

    /** The photo in a size that reads well, turned the way the camera was held. */
    private fun upright(open: () -> InputStream): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        val long = max(size.outWidth, size.outHeight)
        if (long <= 0) return null
        var step = 1
        while (long / (step * 2) >= LARGE) step *= 2
        val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = step }) } ?: return null
        val by = minOf(2f, LARGE.toFloat() / max(raw.width, raw.height))
        val fit = raw.scale(max(1, (raw.width * by).roundToInt()), max(1, (raw.height * by).roundToInt()))
        // Only a photo from a camera says how it was held. Other pictures have no such note.
        val held = try { open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } } catch (_: IOException) { ExifInterface.ORIENTATION_NORMAL }
        val turn = Matrix().apply {
            if (held in listOf(ExifInterface.ORIENTATION_FLIP_HORIZONTAL, ExifInterface.ORIENTATION_FLIP_VERTICAL, ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE)) postScale(-1f, 1f)
            postRotate(when (held) {
                ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSVERSE -> 90f
                ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f
                ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSPOSE -> 270f
                else -> 0f
            })
        }
        return if (turn.isIdentity) fit else Bitmap.createBitmap(fit, 0, 0, fit.width, fit.height, turn, true)
    }

    /** Gray dots, and nothing else of the photo. Where a picture is see-through, paper is white. */
    private fun gray(picture: Bitmap): ByteArray {
        val out = ByteArray(picture.width * picture.height)
        val row = IntArray(picture.width)
        for (y in 0 until picture.height) {
            picture.getPixels(row, 0, picture.width, 0, y, picture.width, 1)
            for (x in row.indices) {
                val dot = row[x]
                val light = ((dot shr 16 and 255) * 77 + (dot shr 8 and 255) * 150 + (dot and 255) * 29) shr 8
                val solid = dot ushr 24
                out[y * picture.width + x] = ((light * solid + 255 * (255 - solid)) / 255).toByte()
            }
        }
        return out
    }

    private class Answer { val text = CompletableDeferred<String?>(); @JavascriptInterface fun tell(words: String?) { text.complete(words) } }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun words(picture: Bitmap): Pair<Int, List<Found>> {
        val dots = withContext(Dispatchers.Default) { gray(picture) }
        val page = """<!doctype html><script src="engine.js"></script><script src="reader.js"></script><script src="page.js"></script>"""
        val script = """
            addEventListener('unhandledrejection',()=>Memos.tell(null));
            const load=name=>fetch(name).then(answer=>answer.arrayBuffer());
            Promise.all(['engine.wasm','eng.traineddata','photo'].map(load)).then(async([engine,words,photo])=>{
             await MemosReader.start({engine,words});Memos.tell(JSON.stringify(MemosReader.read(new Uint8Array(photo),${picture.width},${picture.height})));
            }).catch(()=>Memos.tell(null));
        """
        val answer = Answer()
        val json = withContext(Dispatchers.Main) {
            // A phone can be without this part of Android, or have switched it off.
            val view = try { WebView(context) } catch (_: RuntimeException) { return@withContext null }
            try {
                view.settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; setGeolocationEnabled(false) }
                view.addJavascriptInterface(answer, "Memos")
                view.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                        fun give(type: String, body: InputStream) = WebResourceResponse(type, if (type.startsWith("text/")) "utf-8" else null, 200, "OK", mapOf("Content-Security-Policy" to "default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; connect-src 'self'", "Cache-Control" to "no-store"), body)
                        val name = request.url.toString().removePrefix(PLACE)
                        return when {
                            name.isEmpty() -> give("text/html", page.byteInputStream())
                            name == "page.js" -> give("text/javascript", script.byteInputStream())
                            name == "photo" -> give("application/octet-stream", ByteArrayInputStream(dots))
                            name in FILES -> give(FILES.getValue(name), context.assets.open(name))
                            else -> WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        }
                    }
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { answer.tell(null); return true }
                }
                view.loadUrl(PLACE)
                withTimeoutOrNull(LONGEST_WAIT) { answer.text.await() ?: "" } ?: throw PhotoProblem("Reading took too long. Try a photo with less on it.")
            } finally { view.destroy() }
        }
        if (json.isNullOrEmpty()) throw PhotoProblem("This phone could not start the reader. Update “Android System WebView” in your app store and try again.")
        val read = Json.parseToJsonElement(json).jsonObject
        return read.getValue("turns").jsonPrimitive.int to read.getValue("lines").jsonArray.map { it.jsonObject }.map { line ->
            fun at(side: String) = line.getValue(side).jsonPrimitive.float
            Found(line.getValue("text").jsonPrimitive.content, line.getValue("goesOn").jsonPrimitive.boolean, at("left"), at("top"), at("right"), at("bottom"))
        }
    }
}
