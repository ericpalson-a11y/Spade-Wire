package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font as fontFromBytes
import com.example.R
import com.example.web.resources.Res
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface

// Browser versions of everything in the Android app's AndroidPlatform.kt. Keep the two in step.

object AppPlatform {
    const val supportsAccounts = false
    const val supportsAppUpdates = false
    const val versionName = "web"
    const val saveDescription =
        "Store the full 271-hex battlefield, squad dice, trenches, flares, and cycle clock in this browser. Clearing your browsing data deletes it."
}

/** Milliseconds since the Unix epoch. */
typealias SaveTime = Double

@JsFun("() => Date.now()")
external fun saveTimeNow(): SaveTime

@JsFun(
    """(ms) => {
        const d = new Date(ms);
        const day = d.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
        const time = d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit', hour12: false });
        return day + ' · ' + time;
    }"""
)
private external fun formatTime(ms: Double): String

fun formatSaveTime(time: SaveTime?): String = formatTime(time ?: saveTimeNow())

@Suppress("UnusedReceiverParameter")
fun Throwable.storageErrorOrNull(): Throwable? = null

fun logWarning(tag: String, message: String, error: Throwable) {
    println("$tag: $message: $error")
}

@Composable
fun BackHandler(onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    DisposableEffect(Unit) {
        val handler = { current() }
        BackNavigation.handlers.add(handler)
        onDispose { BackNavigation.handlers.remove(handler) }
    }
}

@Composable
fun stringResource(id: StringResource): String = org.jetbrains.compose.resources.stringResource(id)

@Composable
fun vectorResource(id: DrawableResource): ImageVector = org.jetbrains.compose.resources.vectorResource(id)

private val fontBytes = mutableMapOf<String, ByteArray>()

/** Must finish before any shared text style is used, because those are created only once. */
suspend fun loadFonts() {
    for (name in listOf(R.font.oswald, R.font.lora, R.font.jetbrains_mono)) {
        fontBytes[name] = Res.readBytes("font/$name.ttf")
    }
}

fun resourceFont(name: String, weight: FontWeight): Font =
    fontFromBytes(identity = "$name-${weight.weight}", data = fontBytes.getValue(name), weight = weight)

fun argbImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(pixels.size * 4)
    var i = 0
    for (p in pixels) {
        bytes[i++] = p.toByte()
        bytes[i++] = (p ushr 8).toByte()
        bytes[i++] = (p ushr 16).toByte()
        bytes[i++] = (p ushr 24).toByte()
    }
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    bitmap.installPixels(bytes)
    bitmap.setImmutable()
    return bitmap.asComposeImageBitmap()
}

enum class CanvasTextFont(internal val file: String, internal val weight: Float) {
    MONOSPACE_BOLD(R.font.jetbrains_mono, 700f),
    SANS(R.font.oswald, 400f),
    SANS_BOLD(R.font.oswald, 700f)
}

private val typefaces = mutableMapOf<CanvasTextFont, Typeface>()

private fun typefaceFor(font: CanvasTextFont): Typeface = typefaces.getOrPut(font) {
    val base = checkNotNull(FontMgr.default.makeFromData(Data.makeFromBytes(fontBytes.getValue(font.file))))
    base.makeClone(FontVariation("wght", font.weight))
}

/** Paint for text drawn straight onto a canvas, centred horizontally on its x position. */
class CanvasTextPaint(font: CanvasTextFont) {
    internal val skiaFont = org.jetbrains.skia.Font(typefaceFor(font), 12f)
    internal val skiaPaint = Paint().apply { isAntiAlias = true }

    var textSize: Float by skiaFont::size
    var color: Int by skiaPaint::color
    val ascent: Float get() = skiaFont.metrics.ascent
    val descent: Float get() = skiaFont.metrics.descent
}

fun DrawScope.drawCenteredText(text: String, x: Float, baselineY: Float, paint: CanvasTextPaint) {
    val line = TextLine.make(text, paint.skiaFont)
    drawContext.canvas.skiaCanvas.drawTextLine(line, x - line.width / 2f, baselineY, paint.skiaPaint)
    line.close()
}
