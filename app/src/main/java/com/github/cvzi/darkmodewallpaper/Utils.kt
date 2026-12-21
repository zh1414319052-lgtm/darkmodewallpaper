/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
    Copyright © 2021 cuzi@openmail.cc

    This file is part of DarkModeLiveWallpaper.

    DarkModeLiveWallpaper is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    DarkModeLiveWallpaper is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with DarkModeLiveWallpaper.  If not, see <https://www.gnu.org/licenses/>.
*/
package com.github.cvzi.darkmodewallpaper

import android.app.Activity
import android.app.TimePickerDialog
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.provider.Settings
import android.text.Html
import android.text.format.DateFormat
import android.text.method.LinkMovementMethod
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.widget.SeekBar
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.Companion.isPhotoPickerAvailable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.github.cvzi.darkmodewallpaper.databinding.DialogColorBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.renderscript.Toolkit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.lang.ref.SoftReference
import java.time.LocalTime
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

const val UTILSTAG = "Utils.kt"

/**
 * The scale factor for a Drawable to fill a canvas and the resulting width and height
 */
data class DrawableScaleFactor(val scale: Float, val width: Int, val height: Int)

/**
 * Holds a Bitmap and whether the Bitmap fulfils the requested desired size
 */
data class ScaledBitmap(val bitmap: Bitmap, val isDesiredSize: Boolean)

/**
 * Holds the result of storing an image to disk and whether the image is an animation
 */
data class StoreFileResult(val success: Boolean, val isAnimated: Boolean)

/**
 * Save the drawable to image file
 */
fun storeFile(file: File, drawable: Drawable): Boolean {
    val width = drawable.intrinsicWidth
    val height = drawable.intrinsicHeight
    if (width <= 0 || height <= 0) {
        return false
    }
    val bitmap = createBitmap(width, height)
    return try {
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        storeFile(file, bitmap)
    } finally {
        bitmap.recycle()
    }
}

/**
 * Save the bitmap to image file
 */
fun storeFile(file: File, bitmap: Bitmap): Boolean {
    var outputStream: FileOutputStream? = null
    try {
        outputStream = FileOutputStream(file)
        bitmap.compress(
            if (file.extension.lowercase(Locale.ROOT) == "webp") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            } else {
                Bitmap.CompressFormat.PNG
            }, 100, outputStream
        )
        return true
    } catch (e: IOException) {
        Log.e(UTILSTAG, "$e")
    } finally {
        try {
            outputStream?.close()
        } catch (e: IOException) {
            Log.e(UTILSTAG, e.stackTraceToString())
        }
    }
    return false
}

/**
 * Save the stream content to file.
 * Optionally scale it down. Animated files are never scaled.
 */
fun storeFile(file: File, inputStream: InputStream, maximumSize: Int): StoreFileResult {
    var outputStream: FileOutputStream? = null
    val tmpFile = File(file.parent, "${file.name}.tmp")
    var success = false
    var isAnimated = false
    try {
        outputStream = FileOutputStream(tmpFile)
        inputStream.use { input ->
            outputStream.use { output ->
                val buffer = ByteArray(4 * 1024) // buffer size
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) {
                        break
                    }
                    output.write(buffer, 0, n)
                }
                output.flush()
            }
        }
        success = true
    } catch (e: IOException) {
        Log.e(UTILSTAG, "$e")
    } finally {
        try {
            outputStream?.close()
        } catch (e: IOException) {
            Log.e(UTILSTAG, e.stackTraceToString())
        }
        try {
            inputStream.close()
        } catch (e: IOException) {
            Log.e(UTILSTAG, e.stackTraceToString())
        }
    }

    if (success) {
        isAnimated = isAnimatedImage(tmpFile)
        if (!isAnimated && maximumSize > 0) {
            // Down sample the image
            val bitmap = loadImageFile(tmpFile, maximumSize, maximumSize)
            return if (bitmap != null) {
                val stored = try {
                    storeFile(file, bitmap)
                } finally {
                    bitmap.recycle()
                }
                tmpFile.delete()
                StoreFileResult(success = stored, isAnimated = false)
            } else {
                tmpFile.delete()
                StoreFileResult(success = false, isAnimated = false)
            }
        } else {
            file.delete()
            if (!tmpFile.renameTo(file)) {
                try {
                    tmpFile.copyTo(file, overwrite = true)
                    tmpFile.delete()
                } catch (e: IOException) {
                    Log.e(UTILSTAG, "Failed to move temp file $tmpFile to $file", e)
                    tmpFile.delete()
                    return StoreFileResult(success = false, isAnimated = false)
                }
            }
        }
    } else {
        tmpFile.delete()
    }
    return StoreFileResult(success = success, isAnimated = isAnimated)
}

/**
 * Check whether ImageDecoder can read a file as an animation or not
 */
fun isAnimatedImage(file: File): Boolean {
    return loadImageFile(file) is AnimatedImageDrawable
}

/**
 * Load an image into a Drawable
 */
fun loadImageFile(imageFile: File): Drawable? {
    return try {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(imageFile))
    } catch (e: IOException) {
        Log.e(UTILSTAG, "Failed to open image from file $imageFile", e)
        null
    } catch (e: IllegalStateException) {
        Log.e(UTILSTAG, "Failed to decode image from file $imageFile", e)
        null
    }
}


/**
 * Load a downscaled version of file into a bitmap
 */
fun loadImageFile(file: File, requestWidth: Int = 0, requestHeight: Int = 0): Bitmap? {
    return try {
        BitmapFactory.Options().run {
            if (requestWidth > 0 && requestHeight > 0) {
                inJustDecodeBounds = true
                BitmapFactory.decodeFile(file.absolutePath, this)
                inSampleSize = calculateInSampleSize(this, requestWidth, requestHeight)
                inJustDecodeBounds = false
            }
            BitmapFactory.decodeFile(file.absolutePath, this)
        }
    } catch (e: Exception) {
        Log.e(UTILSTAG, e.stackTraceToString())
        null
    }
}

/**
 * Calculate sample size necessary to fulfill requested dimensions
 *  https://developer.android.com/topic/performance/graphics/load-bitmap
 */
fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    // Raw height and width of image
    val (height: Int, width: Int) = options.run { outHeight to outWidth }
    var inSampleSize = 1

    if (height > reqHeight || width > reqWidth) {

        val halfHeight: Int = height / 2
        val halfWidth: Int = width / 2

        // Calculate the largest inSampleSize value that is a power of 2 and keeps both
        // height and width larger than the requested height and width.
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
    }

    return inSampleSize
}

/**
 * Let user choose an image file
 * If forceGetContent is true, a file picker will be used even on Android 13 Tiramisu
 */
fun imagePickIntent(context: Context, forceGetContent: Boolean = false): Intent {
    if (!forceGetContent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SdkExtensions.getExtensionVersion(
            Build.VERSION_CODES.R
        ) >= 2
    ) {
        val pickImagesIntent = Intent(MediaStore.ACTION_PICK_IMAGES).apply {
            setTypeAndNormalize("image/*")
        }
        val resolvedActivity = pickImagesIntent.resolveActivity(context.packageManager)
        if (resolvedActivity != null && isPhotoPickerAvailable(context)) {
            // Use the new Photo picker
            // https://developer.android.com/about/versions/13/features/photopicker
            return pickImagesIntent
        }
    }

    return Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setDataAndTypeAndNormalize(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "image/*"
        )
    }

}

/**
 * Show app chooser with a label for an intent
 * The given label is only shown until Android 11 R / SDK 30
 * For later Android versions there is no label at all.
 */
fun imageChooserIntent(context: Context, label: String): Intent {
    return Intent.createChooser(imagePickIntent(context, forceGetContent = true), label)
}


/**
 * Create color matrix to adjust brightness, contrast, saturation, and eye-care color temperature (warmth).
 */
fun createColorMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float = 1f,
    warmth: Float = 0f
): ColorMatrixColorFilter {
    val result = ColorMatrix()
    if (abs(saturation - 1f) > 0.01f) {
        val satMatrix = ColorMatrix().apply { setSaturation(saturation.coerceIn(0f, 2f)) }
        result.postConcat(satMatrix)
    }
    if (abs(warmth) > 0.01f) {
        val w = warmth.coerceIn(-1f, 1f)
        val rScale = (1f + 0.18f * w).coerceIn(0.6f, 1.35f)
        val gScale = (1f + 0.04f * w).coerceIn(0.75f, 1.2f)
        val bScale = (1f - 0.24f * w).coerceIn(0.55f, 1.35f)
        val warmMatrix = ColorMatrix(
            floatArrayOf(
                rScale, 0f, 0f, 0f, 0f,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(warmMatrix)
    }
    if (abs(brightness) > 3f || abs(contrast - 1f) > 0.01f) {
        val b = (brightness - contrast) / 2f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, b,
                0f, contrast, 0f, 0f, b,
                0f, 0f, contrast, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(bcMatrix)
    }
    return ColorMatrixColorFilter(result)
}


/**
 * Returns new bitmap that it blurred by radius pixels.
 * Uses RenderEffect.createBlurEffect() on Android S+ with
 * hardware acceleration. Otherwise a  modified version
 * of Renderscript.Toolkit.blur() is used.
 */
fun blur(mSrc: Bitmap, radius: Float): Bitmap {
    var r = max(1f, radius)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val canvas = Canvas()
        if (canvas.isHardwareAccelerated) {
            var src = mSrc
            if (r > 25f) {
                src = blur(mSrc, r - 25f)
                r = 25f
            }
            Log.d(UTILSTAG, "Using RenderEffect.createBlurEffect($r, $r)")
            val result =
                createBitmap(src.width, src.height, src.config ?: Bitmap.Config.ARGB_8888)
            canvas.setBitmap(result)
            val bitmapEffect = RenderEffect.createBitmapEffect(src)
            val blurEffect =
                RenderEffect.createBlurEffect(r, r, bitmapEffect, Shader.TileMode.MIRROR)
            val renderNode = RenderNode(null)
            renderNode.setRenderEffect(blurEffect)
            try {
                canvas.drawRenderNode(renderNode)
                return result
            } catch (e: IllegalArgumentException) {
                Log.d(UTILSTAG, "RenderEffect failed:", e)
            }
        }
    }
    Log.v(UTILSTAG, "Using renderscript.Toolkit.blur($r)")
    return Toolkit.blurMulti(mSrc, radius.toInt())
}


/**
 * Scale a bitmap so it fits destWidth X destHeight or desiredMinWidth X desiredMinHeight, choose
 * by comparing the image ratio to the given dimensions.
 * Adjust contrast and brightness if provided:
 * drawBitmap() with a ColorMatrix is slow, therefore it is done once before scaling the
 * bitmap instead of every time the bitmap is drawn.
 */
fun scaleAndAdjustBitmap(
    src: Bitmap,
    destWidth: Int,
    destHeight: Int,
    desiredMinWidth: Int,
    desiredMinHeight: Int,
    changeBrightness: Float?,
    changeContrast: Float?,
    blur: Float?,
    changeSaturation: Float? = null,
    changeWarmth: Float? = null
): ScaledBitmap {
    val brightness = changeBrightness ?: 0f
    val contrast = changeContrast ?: 1f
    val saturation = changeSaturation ?: 1f
    val warmth = changeWarmth ?: 0f
    val needsColorAdjust = abs(brightness) > 3f ||
        abs(contrast - 1f) > 0.01f ||
        abs(saturation - 1f) > 0.01f ||
        abs(warmth) > 0.01f
    val adjustedBitmap = if (needsColorAdjust) {
        val paint = Paint().apply {
            colorFilter = createColorMatrix(brightness, contrast, saturation, warmth)
        }
        createBitmap(src.width, src.height, src.config ?: Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            canvas.drawBitmap(src, 0f, 0f, paint)
        }
    } else src
    var scaled =
        scaleBitmap(adjustedBitmap, destWidth, destHeight, desiredMinWidth, desiredMinHeight)
    if (adjustedBitmap !== src && scaled.bitmap !== adjustedBitmap) {
        adjustedBitmap.recycle()
    }
    if (blur != null && blur > 1.0f) {
        val prev = scaled.bitmap
        val blurred = blur(prev, blur)
        if (blurred !== prev && prev !== src) {
            prev.recycle()
        }
        scaled = ScaledBitmap(blurred, scaled.isDesiredSize)
    }
    return scaled
}

/**
 * Scale a bitmap so it fits destWidth X destHeight or desiredMinWidth X desiredMinHeight, choose
 * by comparing the image ratio to the given dimensions.
 */
fun scaleBitmap(
    src: Bitmap,
    destWidth: Int,
    destHeight: Int,
    desiredMinWidth: Int,
    desiredMinHeight: Int
): ScaledBitmap {
    Log.d(
        UTILSTAG,
        "scaleBitmap() From ${src.width}x${src.height} -> ${destWidth}x$destHeight or ${desiredMinWidth}x$desiredMinHeight"
    )
    if (src.width <= 0 || src.height <= 0 || destWidth <= 0 || destHeight <= 0 || desiredMinWidth <= 0 || desiredMinHeight <= 0) {
        return ScaledBitmap(src, false)
    }

    if (src.width == desiredMinWidth && src.height == desiredMinHeight) {
        return ScaledBitmap(src, true)
    }
    if (src.width == destWidth && src.height == destHeight) {
        return ScaledBitmap(src, false)
    }

    // Check which ratio is closer to image ratio
    val bitmapRatio = src.width.toFloat() / src.height
    val destRatio = destWidth.toFloat() / destHeight
    val desiredRatio = desiredMinWidth.toFloat() / desiredMinHeight
    val boundingWidth: Int
    val boundingHeight: Int

    var isDesired: Boolean


    Log.d(
        UTILSTAG,
        "scaleBitmap() abs(bitmapRatio - destRatio) > abs(bitmapRatio - desiredRatio) = abs($bitmapRatio - $destRatio) > abs($bitmapRatio - $desiredRatio)) = ${
            abs(bitmapRatio - destRatio)
        } > ${abs(bitmapRatio - desiredRatio)}"
    )
    if (abs(bitmapRatio - destRatio) >= abs(bitmapRatio - desiredRatio)) {
        isDesired = true
        boundingWidth = desiredMinWidth
        boundingHeight = desiredMinHeight
        Log.d(UTILSTAG, "scaleBitmap() Choosing desired width $desiredMinWidth x $desiredMinHeight")
    } else {
        isDesired = false
        boundingWidth = destWidth
        boundingHeight = destHeight
        Log.d(UTILSTAG, "scaleBitmap() Choosing destination width $destWidth x $destHeight")
    }

    val widthScale = boundingWidth.toFloat() / src.width
    val heightScale = boundingHeight.toFloat() / src.height

    var scale = max(widthScale, heightScale)

    Log.d(
        UTILSTAG,
        "scaleBitmap() New dim ${src.width}x${src.height} -> ${ceil(src.width * scale).toInt()} x ${
            ceil(
                src.height * scale
            ).toInt()
        }"
    )

    var newBm =
        src.scale(max(1, ceil(src.width * scale).toInt()), max(1, ceil(src.height * scale).toInt()))
    Log.d(
        UTILSTAG,
        "scaleBitmap() created newBm = ${newBm.width}x${newBm.height}@${newBm.byteCount}"
    )

    if (newBm.byteCount > MAX_BITMAP_BYTES) {
        Log.d(
            UTILSTAG,
            "scaleBitmap() Bitmap (isDesired=$isDesired) is too large"
        )

        if (isDesired && (destWidth < desiredMinWidth || destHeight < desiredMinHeight)) {
            isDesired = false
            Log.d(
                UTILSTAG,
                "scaleBitmap() Downsizing to destination dim: $destWidth x $destHeight"
            )
            newBm.recycle()
            newBm = scaleBitmap(
                src,
                destWidth,
                destHeight,
                destWidth,
                destHeight
            ).bitmap
        } else {
            isDesired = false
            while (newBm.byteCount > MAX_BITMAP_BYTES) {
                newBm.recycle()
                Log.d(
                    UTILSTAG,
                    "scaleBitmap() Downsizing $scale -> ${scale * 2f / 3f}"
                )
                scale *= 2f / 3f
                Log.d(
                    UTILSTAG,
                    "scaleBitmap() New size: ${ceil(src.width * scale).toInt()} x ${
                        ceil(
                            src.height * scale
                        ).toInt()
                    }"
                )
                newBm = src.scale(
                    max(1, ceil(src.width * scale).toInt()),
                    max(1, ceil(src.height * scale).toInt())
                )
            }
        }

    }
    return ScaledBitmap(
        newBm, isDesired
    )
}

/**
 * Real screen size of the device, roughly corresponds to lock screen wallpaper size
 */
fun Activity.getScreenSize(): Point {
    val screenSize = Point(0, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && display != null) {
        windowManager.maximumWindowMetrics.bounds.run {
            screenSize.x = width()
            screenSize.y = height()
        }
    } else {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealSize(screenSize)
    }
    return screenSize
}

/**
 * Capture event when a seek bar is moving
 */
class OnSeekBarProgress(val onProgress: (progress: Int) -> Unit) : SeekBar.OnSeekBarChangeListener {
    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
        onProgress(progress)
    }

    override fun onStartTrackingTouch(seekBar: SeekBar?) {}

    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
}

/**
 * Make an activity go full screen
 */
fun Activity.enableFullScreen() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
        }
        window.insetsController?.let {
            it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    } else {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN)
    }
}

/**
 * Revert Activity.enableFullScreen()
 */
fun Activity.disableFullScreen() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(true)
        }
        window.insetsController?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        window.insetsController?.systemBarsBehavior =
            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
    }
}

/**
 * Call dismiss() on a Dialog and catch the IllegalArgumentException that is thrown if the context
 * of the dialog was already destroyed
 */
fun DialogInterface.safeDismiss() {
    try {
        this.dismiss()
    } catch (_: IllegalArgumentException) {
        // no-op
    }
}

fun createTimePicker(
    context: Context,
    load: (() -> String),
    save: ((String) -> Unit)
): TimePickerDialog {
    val listener = { _: TimePicker, hour: Int, minute: Int ->
        save(String.format(Locale.ROOT, "%02d:%02d", hour, minute))
    }
    val parts = load().trim().split(":")
    val parsedHour = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 }
    val parsedMinute = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 }
    val (hour, minute) = if (parsedHour == null || parsedMinute == null) {
        // default to current time
        Calendar.getInstance().run {
            Pair(get(Calendar.HOUR_OF_DAY), get(Calendar.MINUTE))
        }
    } else {
        Pair(parsedHour, parsedMinute)
    }
    val is24HourView = DateFormat.is24HourFormat(context)
    return TimePickerDialog(context, listener, hour, minute, is24HourView)
}

fun timeIsInTimeRange(timeRangeStr: String, now: LocalTime = LocalTime.now()): Boolean {
    val (startTime, endTime) = try {
        val parts = timeRangeStr.trim().split("-")
        if (parts.size != 2) {
            LocalTime.of(20, 0) to LocalTime.of(8, 0)
        } else {
            LocalTime.parse(parts[0].trim()) to LocalTime.parse(parts[1].trim())
        }
    } catch (e: Exception) {
        Log.w(UTILSTAG, "Invalid time range '$timeRangeStr', falling back to 20:00-08:00", e)
        LocalTime.of(20, 0) to LocalTime.of(8, 0)
    }
    return when {
        startTime == endTime -> false
        startTime.isAfter(endTime) -> !now.isBefore(startTime) || now.isBefore(endTime)
        else -> !now.isBefore(startTime) && now.isBefore(endTime)
    }
}

/**
 * Open the wallpaper preview to set a live wallpaper
 */
fun applyLiveWallpaper(activity: Activity, c: Int, onError: () -> Unit) {
    Preferences(activity, R.string.pref_file).previewMode = c
    Intent(
        WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER
    ).apply {
        putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(activity, DarkWallpaperService::class.java)
        )
        if (resolveActivity(activity.packageManager) != null) {
            activity.startActivity(this)
        } else {
            onError()
        }
    }
}

/**
 * Decide whether scrolling should be enabled
 */
fun shouldScrollingBeEnabled(
    isDesiredSize: Boolean,
    scrollingMode: ScrollingMode? = null
): Boolean {
    return when (scrollingMode) {
        ScrollingMode.ON, ScrollingMode.REVERSE -> true
        ScrollingMode.OFF -> false
        else -> isDesiredSize
    }
}

/**
 * Turn Point into string "XxY"
 */
fun Point.toSizeString() = "${x}x${y}"

/**
 * Turn WallpaperColors to readable text
 */
fun Color?.toPrettyString() = this?.let {
    String.format("#%06X", 0xFFFFFF and toArgb())
} ?: ""

/**
 * Turn WallpaperColors to readable text
 */
fun WallpaperColors.toPrettyString(prefix: String = "") =
    "${prefix}${primaryColor.toPrettyString()} ${secondaryColor.toPrettyString()} ${tertiaryColor.toPrettyString()} ${
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "\n" + prettyColorHints(prefix)
        } else ""
    }"

fun WallpaperColors.toPrettyString(context: Context, prefix: String = "") =
    "${prefix}${primaryColor.toPrettyString()} ${secondaryColor.toPrettyString()} ${tertiaryColor.toPrettyString()}${
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "\n" + prettyColorHints(context, prefix)
        } else ""
    }"

/**
 * Turn WallpaperColors.colorHints to readable text
 */
fun WallpaperColors.prettyColorHints(prefix: String = ""): String {
    var s = "${prefix}Dark text supported: "
    s += when (supportsDarkText) {
        true -> "yes"
        false -> "no"
        else -> "undefined"
    }
    s += "\n${prefix}Dark theme supported: "
    s += when (supportsDarkTheme) {
        true -> "yes"
        false -> "no"
        else -> "undefined"
    }
    return s
}

fun WallpaperColors.prettyColorHints(context: Context, prefix: String = ""): String {
    fun boolLabel(value: Boolean?): String = when (value) {
        true -> context.getString(R.string.debug_yes)
        false -> context.getString(R.string.debug_no)
        else -> context.getString(R.string.debug_undefined)
    }
    val darkTextLine = context.getString(R.string.debug_dark_text_supported, prefix, boolLabel(supportsDarkText))
    val darkThemeLine = context.getString(R.string.debug_dark_theme_supported, prefix, boolLabel(supportsDarkTheme))
    return "$darkTextLine\n$darkThemeLine"
}

/**
 * Check if flag HINT_SUPPORTS_DARK_TEXT is set
 */
val WallpaperColors.supportsDarkText: Boolean?
    get() {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        } else {
            null
        }
    }

/**
 * Check if flag HINT_SUPPORTS_DARK_THEME is set
 */
val WallpaperColors.supportsDarkTheme: Boolean?
    get() {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colorHints and WallpaperColors.HINT_SUPPORTS_DARK_THEME != 0
        } else {
            null
        }
    }


/**
 * Keeps a reference to the bitmap or drawable to later generate WallpaperColors
 */
class WallpaperColorsHelper(
    var bitmapOrDrawable: BitmapOrDrawable,
    val key: String?,
    val file: File?,
    val customWallpaperColors: WallpaperColors?
) {
    private var isRecycled = false

    /**
     * Returns true the first time it is called and then false
     */
    fun use(): Boolean {
        val t = isRecycled
        isRecycled = true
        return !t
    }
}

/**
 * Holds a Bitmap or a Drawable or both null
 */
class BitmapOrDrawable(var bitmap: Bitmap? = null, var drawable: Drawable? = null) {
    fun isNull(): Boolean {
        return bitmap == null && drawable == null
    }

    fun isValid(): Boolean {
        return (drawable != null) || (bitmap != null && bitmap?.isRecycled == false)
    }

    fun recycle() {
        bitmap?.recycle()
        bitmap = null
        drawable = null
    }

    fun set(b: Bitmap?, d: Drawable?) {
        bitmap = b
        drawable = d
    }

    fun set(bitmapOrDrawable: BitmapOrDrawable?) {
        bitmap = bitmapOrDrawable?.bitmap
        drawable = bitmapOrDrawable?.drawable
    }

    fun set(scaledBitmapOrDrawable: ScaledBitmapOrDrawable?) {
        bitmap = scaledBitmapOrDrawable?.scaledBitmap?.bitmap
        drawable = scaledBitmapOrDrawable?.drawable
    }

    override fun toString(): String {
        return "${super.toString()}[${bitmap ?: drawable ?: "null,null"}]"
    }
}

/**
 * Holds a ScaledBitmap or a Drawable or both null
 */
class ScaledBitmapOrDrawable(
    var scaledBitmap: ScaledBitmap? = null,
    var drawable: Drawable? = null
) {
    var isDesiredSize: Boolean = false
        get() = scaledBitmap?.isDesiredSize ?: field

    fun isValid(): Boolean {
        return (drawable != null) || (scaledBitmap?.bitmap != null && scaledBitmap?.bitmap?.isRecycled == false)
    }

    fun getBitmapOrDrawable() = BitmapOrDrawable(scaledBitmap?.bitmap, drawable)

    override fun toString(): String {
        return "${super.toString()}[${scaledBitmap ?: drawable ?: "null,null"}]"
    }
}

/**
 * Get a scale factor to scale the Drawable to fill the whole canvas
 * Can be used with canvas.scale(factor,factor).
 * returns the scale factor and the size of the image if the factor was applied
 */
fun scaleDrawableToCanvas(
    drawable: Drawable,
    canvasWidth: Int,
    canvasHeight: Int
): DrawableScaleFactor {
    var scale = 1f
    var drawableWidth = drawable.intrinsicWidth
    var drawableHeight = drawable.intrinsicHeight

    if (drawableWidth < canvasWidth || drawableHeight < canvasHeight || (drawableWidth > canvasWidth && drawableHeight > canvasHeight)) {
        scale = max(
            canvasWidth.toFloat() / drawable.intrinsicWidth,
            canvasHeight.toFloat() / drawable.intrinsicHeight
        )
        drawableHeight = (scale * drawableHeight).toInt()
        drawableWidth = (scale * drawableWidth).toInt()
    }

    return DrawableScaleFactor(scale, drawableWidth, drawableHeight)
}


/**
 * Generate the usual checkered background to highlight transparency
 */
fun checkeredBackground(): Bitmap {
    return createBitmap(19, 19).apply {
        Canvas(this).apply {
            val dark = Paint().apply {
                color = 0xffCDCDCD.toInt()
            }
            val light = Paint().apply {
                color = 0xffF1F1F1.toInt()
            }
            drawRect(0f, 0f, 19f, 19f, dark)
            drawRect(9f, 0f, 19f, 9f, light)
            drawRect(0f, 9f, 9f, 19f, light)
        }
    }
}

fun Activity.colorChooserDialog(
    title: String,
    showAlpha: Boolean,
    getColor: (() -> Int),
    storeColor: ((color: Int) -> Unit)
) {
    val dialogBinding = DialogColorBinding.inflate(layoutInflater)

    val builder = MaterialAlertDialogBuilder(this)
    builder.setTitle(title)
    builder.setView(dialogBinding.root)
    builder.setPositiveButton(android.R.string.ok) { dialog, _ ->
        val color = dialogBinding.colorPicker.color
        storeColor(color)
        dialog.safeDismiss()
    }
    builder.setNegativeButton(android.R.string.cancel, null)
    builder.show()
    dialogBinding.colorPicker.apply {
        color = getColor()
        showAlpha(showAlpha)
        showHex(true)
    }
}

fun Activity.colorChooserDialog(
    title: StringRes,
    showAlpha: Boolean,
    getColor: (() -> Int),
    storeColor: ((color: Int) -> Unit)
) = colorChooserDialog(getString(title), showAlpha, getColor, storeColor)

class WallpaperColorsEditor(wallpaperColors: WallpaperColors?) {
    private var primaryColor: Color = wallpaperColors?.primaryColor ?: Color.valueOf(Color.WHITE)
    private var secondaryColor = wallpaperColors?.secondaryColor
    private var tertiaryColor = wallpaperColors?.tertiaryColor
    private var darkText = wallpaperColors?.supportsDarkText
    private var darkTheme = wallpaperColors?.supportsDarkTheme
    fun setPrimaryColor(color: Int): WallpaperColorsEditor {
        primaryColor = Color.valueOf(color)
        return this
    }

    fun setSecondaryColor(color: Int): WallpaperColorsEditor {
        secondaryColor = Color.valueOf(color)
        return this
    }

    fun setTertiaryColor(color: Int): WallpaperColorsEditor {
        tertiaryColor = Color.valueOf(color)
        return this
    }

    fun setPrimaryColor(color: Color): WallpaperColorsEditor {
        primaryColor = color
        return this
    }

    fun setSecondaryColor(color: Color): WallpaperColorsEditor {
        secondaryColor = color
        return this
    }

    fun setTertiaryColor(color: Color): WallpaperColorsEditor {
        tertiaryColor = color
        return this
    }

    fun setDarkText(enabled: Boolean): WallpaperColorsEditor {
        darkText = enabled
        return this
    }

    fun setDarkTheme(enabled: Boolean): WallpaperColorsEditor {
        darkTheme = enabled
        return this
    }

    /**
     * Creates new WallpaperColors, missing values are filled with default values
     */
    fun build(): WallpaperColors {
        val second: Color?
        val tertiary: Color?
        if (secondaryColor == null && tertiaryColor != null) {
            // tertiaryColor can't be specified when secondaryColor is null -> swap them
            second = tertiaryColor
            tertiary = null
        } else {
            second = secondaryColor
            tertiary = tertiaryColor
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            var colorHints = 0
            if (darkText == true) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_TEXT
            }
            if (darkTheme == true) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_THEME
            }
            WallpaperColors(primaryColor, second, tertiary, colorHints)
        } else {
            WallpaperColors(primaryColor, second, tertiary)
        }

    }

}

/**
 * Return a WallpaperColorsEditor to edit the colors
 * Use .build() to get a new WallpaperColors object
 */
fun WallpaperColors?.edit() = WallpaperColorsEditor(this)

/**
 * Mix two WallpaperColors
 */
fun mix(custom: WallpaperColors, calculated: WallpaperColors?): WallpaperColors {
    val ce = WallpaperColorsEditor(custom)
    if (calculated == null) {
        return ce.build()
    }
    if (custom.primaryColor.toArgb() == Color.TRANSPARENT) {
        ce.setPrimaryColor(calculated.primaryColor)
    }
    val calculatedSecondaryColor = calculated.secondaryColor
    if ((custom.secondaryColor == null || custom.secondaryColor?.toArgb() == Color.TRANSPARENT) && calculatedSecondaryColor != null) {
        ce.setSecondaryColor(calculatedSecondaryColor)
    }
    val calculatedTertiaryColor = calculated.tertiaryColor
    if ((custom.tertiaryColor == null || custom.tertiaryColor?.toArgb() == Color.TRANSPARENT) && calculatedTertiaryColor != null) {
        ce.setTertiaryColor(calculatedTertiaryColor)
    }
    return ce.build()
}

/**
 * Open a URL in the system default external browser only when explicitly triggered by the user.
 */
fun Context.openExternalUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    if (this !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.about_open_browser_failed, Toast.LENGTH_LONG).show()
    }
}

/**
 * Configure clean edge-to-edge transparent system bars matching Light/Dark Editorial theme polarity.
 */
@Suppress("DEPRECATION")
fun Activity.applyEditorialSystemBars(forceDarkIcons: Boolean? = null) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = Color.TRANSPARENT
    window.navigationBarColor = Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }
    val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val lightBars = forceDarkIcons ?: !isNight
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.isAppearanceLightStatusBars = lightBars
    controller.isAppearanceLightNavigationBars = lightBars
}

/**
 * Lightweight tactile scale press feedback (M-03) on compositor layer; never blocks clicks and respects
 * system reduced-motion setting (ANIMATOR_DURATION_SCALE == 0).
 */
fun View.attachEditorialPressFeedback() {
    val interp = DecelerateInterpolator()
    setOnTouchListener { v, event ->
        val scale = try {
            Settings.Global.getFloat(v.context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } catch (_: Exception) {
            1f
        }
        if (scale > 0f) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90L).setInterpolator(interp).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f).setDuration(130L).setInterpolator(interp).start()
                }
            }
        }
        false
    }
}

/**
 * Bind an opaque top status-bar spacer view height to the real status bar + display cutout top inset.
 */
fun View.applyStatusBarSpacerHeight() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, windowInsets ->
        val insets = windowInsets.getInsets(
            WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
        )
        if (v.layoutParams.height != insets.top) {
            v.layoutParams = v.layoutParams.apply { height = insets.top }
        }
        windowInsets
    }
    ViewCompat.requestApplyInsets(this)
}

/**
 * Apply edge-to-edge system bars & display cutout padding while preserving XML initial padding.
 */
fun View.applySystemBarsPadding(
    applyTop: Boolean = true,
    applyBottom: Boolean = true,
    applyHorizontal: Boolean = true
) {
    val initialLeft = paddingLeft
    val initialTop = paddingTop
    val initialRight = paddingRight
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, windowInsets ->
        val insets = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        v.setPadding(
            initialLeft + if (applyHorizontal) insets.left else 0,
            initialTop + if (applyTop) insets.top else 0,
            initialRight + if (applyHorizontal) insets.right else 0,
            initialBottom + if (applyBottom) insets.bottom else 0
        )
        windowInsets
    }
    ViewCompat.requestApplyInsets(this)
}


fun Context.setHtmlText(
    textView: TextView,
    stringRes: StringRes,
    vararg formatArgs: Any?
): TextView {
    return setHtmlText(textView, getString(stringRes, *formatArgs))
}

fun setHtmlText(textView: TextView, htmlString: String): TextView {
    return textView.apply {
        movementMethod = LinkMovementMethod()
        text = Html.fromHtml(
            htmlString,
            Html.FROM_HTML_SEPARATOR_LINE_BREAK_DIV
        )
    }
}

class ImageCache {
    val size: Int
        get() = softImageCache.size + hardImageCache.size + pinnedImageCache.size
    private var useSoftReferences = true

    fun clear() {
        softImageCache.clear()
        hardImageCache.clear()
        pinnedImageCache.clear()
    }

    fun clearNonPinned() {
        softImageCache.clear()
        hardImageCache.clear()
    }

    private val softImageCache: ConcurrentHashMap<String, SoftReference<ScaledBitmapOrDrawable>?> =
        ConcurrentHashMap()

    private val hardImageCache: ConcurrentHashMap<String, ScaledBitmapOrDrawable?> =
        ConcurrentHashMap()

    private val pinnedImageCache: ConcurrentHashMap<String, ScaledBitmapOrDrawable> =
        ConcurrentHashMap()

    operator fun get(
        key: String
    ): ScaledBitmapOrDrawable? =
        pinnedImageCache[key] ?: hardImageCache.getOrElse(key) {
            softImageCache[key]?.get()
        }

    operator fun set(key: String, value: ScaledBitmapOrDrawable?) {
        if (useSoftReferences) {
            softImageCache[key] = SoftReference(value)
        } else {
            hardImageCache[key] = value
        }
    }

    fun setPinned(key: String, value: ScaledBitmapOrDrawable) {
        // Limit pinned lock-screen entries to 4 to keep memory bounded
        if (pinnedImageCache.size >= 4 && !pinnedImageCache.containsKey(key)) {
            pinnedImageCache.clear()
        }
        pinnedImageCache[key] = value
    }

    fun clearPinned() {
        pinnedImageCache.clear()
    }

    fun enableSoftReferences(useSoftReferences: Boolean) {
        this.useSoftReferences = useSoftReferences
        if (useSoftReferences) {
            hardImageCache.clear()
        } else {
            softImageCache.forEach { (key, softRef) ->
                softRef?.get()?.let {
                    hardImageCache[key] = it
                }
            }
        }
    }

    fun remove(key: String) {
        softImageCache.remove(key)
        hardImageCache.remove(key)
        pinnedImageCache.remove(key)
    }
}
