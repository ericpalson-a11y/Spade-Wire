package com.example.platform

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource as androidVectorResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import com.example.BuildConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Everything the shared game and screen code needs from Android. The browser build swaps this
// file for web/src/wasmJsMain/kotlin/com/example/platform/WebPlatform.kt, so keep the two in step.

object AppPlatform {
    const val supportsAccounts = true
    const val supportsAppUpdates = true
    val versionName: String get() = BuildConfig.VERSION_NAME
    const val saveDescription =
        "Store the full 271-hex battlefield, squad dice, trenches, flares, and cycle clock in your cloud War Office archive."
}

typealias SaveTime = Timestamp

fun saveTimeNow(): SaveTime = Timestamp(Date())

fun formatSaveTime(time: SaveTime?): String =
    SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(time?.toDate() ?: Date())

/** The save backend's own error, if it caused this one. */
fun Throwable.storageErrorOrNull(): Throwable? =
    generateSequence(this) { it.cause }.firstOrNull { it is FirebaseFirestoreException }

fun logWarning(tag: String, message: String, error: Throwable) {
    Log.w(tag, message, error)
}

@Composable
fun BackHandler(onBack: () -> Unit) = androidx.activity.compose.BackHandler(onBack = onBack)

@Composable
fun stringResource(@StringRes id: Int): String = androidx.compose.ui.res.stringResource(id)

@Composable
fun vectorResource(@DrawableRes id: Int): ImageVector = ImageVector.androidVectorResource(id)

fun resourceFont(@FontRes id: Int, weight: FontWeight): Font = Font(id, weight)

fun argbImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

enum class CanvasTextFont { MONOSPACE_BOLD, SANS, SANS_BOLD }

/** Paint for text drawn straight onto a canvas, centred horizontally on its x position. */
class CanvasTextPaint(font: CanvasTextFont) {
    internal val native = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        when (font) {
            CanvasTextFont.MONOSPACE_BOLD -> typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            CanvasTextFont.SANS -> Unit
            CanvasTextFont.SANS_BOLD -> isFakeBoldText = true
        }
    }

    var textSize: Float by native::textSize
    var color: Int by native::color
    val ascent: Float get() = native.ascent()
    val descent: Float get() = native.descent()
}

fun DrawScope.drawCenteredText(text: String, x: Float, baselineY: Float, paint: CanvasTextPaint) {
    drawContext.canvas.nativeCanvas.drawText(text, x, baselineY, paint.native)
}
