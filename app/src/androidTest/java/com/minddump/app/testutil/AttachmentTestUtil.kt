package com.minddump.app.testutil

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.webkit.WebView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.platform.app.InstrumentationRegistry
import org.hamcrest.CoreMatchers.allOf
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Test utility for attachment sync testing.
 *
 * Provides helpers for generating PNG images, saving them to device storage,
 * injecting attachments via the [__mdBridge] JavaScript bridge, and creating
 * capsules via the bridge with result capture using [CountDownLatch].
 */
object AttachmentTestUtil {

    /**
     * Generates a PNG image in memory using [Bitmap] and [Bitmap.compress].
     *
     * @param width  pixel width
     * @param height pixel height
     * @param color  ARGB color value, e.g. 0xFF4488FF
     * @return PNG-encoded byte array
     */
    fun createPngImage(width: Int, height: Int, color: Int = 0xFF4488FF.toInt()): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { this.color = color }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            bitmap.recycle()
            stream.toByteArray()
        }
    }

    /**
     * Saves image bytes to the device's temporary storage and returns a
     * `file://` URI that can be passed to [__mdBridge.addMedia].
     *
     * Uses [InstrumentationRegistry.getInstrumentation().targetContext.cacheDir]
     * as the storage location.
     */
    fun saveImageToDevice(imageBytes: ByteArray, fileName: String): String {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File(cacheDir, fileName)
        FileOutputStream(file).use { it.write(imageBytes) }
        return "file://${file.absolutePath}"
    }

    /**
     * Saves image bytes to a temp file, constructs a `file://` URI, then uses
     * evaluateJavascript to call `__mdBridge.addMedia(capsuleId, uri, "image/png")`.
     *
     * @return the [capsuleId] for chaining
     */
    fun injectPngAttachmentViaBridge(
        capsuleId: String,
        imageBytes: ByteArray,
        fileName: String = "test_${System.currentTimeMillis()}.png"
    ): String {
        val fileUri = saveImageToDevice(imageBytes, fileName)
        val script = "__mdBridge.addMedia('$capsuleId', '$fileUri', 'image/png')"
        evaluateJavaScript(script)
        return capsuleId
    }

    /**
     * Uses evaluateJavascript with a callback to call [__mdBridge.saveCapsule]
     * and capture the returned capsule ID. Uses [CountDownLatch] for synchronization.
     *
     * Internally constructs a JSON payload, embeds it in a JavaScript expression
     * that parses the bridge result and returns the capsule ID.
     *
     * @param content     capsule content text
     * @param capsuleType capsule type (e.g. "BLUE", "GREEN")
     * @param timeoutMs   max wait time for the JavaScript result
     * @return the capsule ID returned by the bridge
     */
    fun createCapsuleViaBridge(
        content: String,
        capsuleType: String = "BLUE",
        timeoutMs: Long = 5000
    ): String {
        val contentEscaped = content
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "")
            .replace("\r", "")
            .replace("\t", "  ")
        val json = """{"content":"$contentEscaped","capsuleType":"$capsuleType","source":"test"}"""
        val jsonForJs = escapeForJsLiteral(json)
        val script = "(function(){return JSON.parse(__mdBridge.saveCapsule('$jsonForJs')).id;})()"
        val result = evaluateJavaScriptWithResult(script, timeoutMs)
        return try {
            JSONTokener(result).nextValue().toString()
        } catch (e: Exception) {
            throw AssertionError("Failed to parse capsule ID from: $result", e)
        }
    }

    /**
     * Fire-and-forget JavaScript evaluation. Reuses the exact same pattern
     * as [com.minddump.app.ui.RemoteSyncPushTest].
     */
    fun evaluateJavaScript(script: String) {
        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "evaluateJavaScript"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(script, null)
                }
            })
    }

    /**
     * Evaluates JavaScript and captures the return value using [CountDownLatch].
     *
     * @param script    JavaScript expression to evaluate
     * @param timeoutMs max wait time in milliseconds (default 5000)
     * @return the string result from the JavaScript evaluation, or "null" if the
     *         JS result was null
     * @throws AssertionError if the latch times out
     */
    fun evaluateJavaScriptWithResult(script: String, timeoutMs: Long = 5000): String {
        var result = ""
        val latch = CountDownLatch(1)
        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "evaluateJavaScript"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(script) { value ->
                        result = value ?: "null"
                        latch.countDown()
                    }
                }
            })
        val awaited = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        if (!awaited) {
            throw AssertionError("evaluateJavaScriptWithResult timed out after ${timeoutMs}ms")
        }
        return result
    }

    /**
     * Escapes a string for embedding in a single-quoted JavaScript string literal.
     * Escapes backslashes and single quotes.
     */
    private fun escapeForJsLiteral(s: String): String = s
        .replace("\\", "\\\\")
        .replace("'", "\\'")
}
