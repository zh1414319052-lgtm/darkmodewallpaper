/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
    Copyright © 2021 cuzi@openmail.cc
    Haoke Community Optimization additions Copyright © 2026 Haoke Tools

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
package com.github.cvzi.darkmodewallpaper.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewOutlineProvider
import androidx.core.content.ContextCompat
import androidx.core.graphics.withSave
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.blur
import com.github.cvzi.darkmodewallpaper.createColorMatrix
import com.github.cvzi.darkmodewallpaper.loadImageFile
import com.github.cvzi.darkmodewallpaper.scaleBitmap
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.max

class PreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    companion object {
        private const val TAG = "PreviewView.kt"
        private val lock = ReentrantLock(false)
        private val bitmaps: ConcurrentHashMap<String, WeakReference<Bitmap>?> = ConcurrentHashMap()
        private val blurExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PreviewView.blur").apply { isDaemon = true }
        }
    }

    private val overlayPaint = Paint()
    private val placeholderPaint = Paint()
    private val textPaint = Paint()
    private val bitmapPaint = Paint()
    private val clippingPaint = Paint()
    var cornerRadiusDp: Float = 14f
        set(value) {
            field = value
            applyOutlineClip()
        }
    private var bitmap: Bitmap? = null
    private var cachedBlurBitmap: Bitmap? = null
    private var cachedBlurSource: Bitmap? = null
    private var cachedBlurRadius: Float = -1f
    private val blurGeneration = AtomicInteger(0)
    @Volatile
    private var loadingKey: String? = null
    private var w = 0
    private var h = 0
    private var errorLoadingFile: String? = null
    var scaledScreenWidth: Int? = 0
    var scaledScreenHeight: Int? = 0

    private var shouldScroll = true

    /** Enable interactive single-finger pan & two-finger pinch zoom framing */
    var interactiveFramingEnabled: Boolean = false
    var onCropChanged: ((offsetX: Float, offsetY: Float, scale: Float) -> Unit)? = null

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isDragging = false

    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!interactiveFramingEnabled) return false
                val nextScale = (cropScale * detector.scaleFactor).coerceIn(1f, 3f)
                if (abs(nextScale - cropScale) > 0.002f) {
                    cropScale = nextScale
                    onCropChanged?.invoke(cropOffsetX, cropOffsetY, cropScale)
                }
                return true
            }
        }
    )

    init {
        overlayPaint.style = Paint.Style.FILL
        placeholderPaint.style = Paint.Style.FILL
        placeholderPaint.color = ContextCompat.getColor(context, R.color.editorial_preview_placeholder)
        textPaint.isAntiAlias = true
        textPaint.color = ContextCompat.getColor(context, R.color.editorial_text_secondary)
        textPaint.textAlign = Paint.Align.CENTER
        clippingPaint.color = 0x88777777.toInt()
        clippingPaint.strokeWidth = 3f
        clippingPaint.blendMode = BlendMode.PLUS
        applyOutlineClip()
    }

    private fun applyOutlineClip() {
        val radiusPx = cornerRadiusDp * resources.displayMetrics.density
        if (radiusPx > 0.5f) {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
        } else {
            clipToOutline = false
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        invalidateOutline()
    }

    var color = 0x78FF0000
        set(value) {
            field = value
            invalidate()
        }

    var contrast = 1f
        set(value) {
            field = value
            updateColorMatrix()
            invalidate()
        }

    var brightness = 0f
        set(value) {
            field = value
            updateColorMatrix()
            invalidate()
        }

    var saturation = 1f
        set(value) {
            field = value.coerceIn(0f, 2f)
            updateColorMatrix()
            invalidate()
        }

    var warmth = 0f
        set(value) {
            field = value.coerceIn(-1f, 1f)
            updateColorMatrix()
            invalidate()
        }

    var cropOffsetX = 0f
        set(value) {
            field = value.coerceIn(-1f, 1f)
            invalidate()
        }

    var cropOffsetY = 0f
        set(value) {
            field = value.coerceIn(-1f, 1f)
            invalidate()
        }

    var cropScale = 1f
        set(value) {
            field = value.coerceIn(1f, 3f)
            invalidate()
        }

    var blur = 0f
        set(value) {
            val changed = abs(field - value) > 0.05f
            field = value
            if (value <= 1.0f) {
                blurGeneration.incrementAndGet()
                clearCachedBlur()
                invalidate()
            } else if (changed) {
                scheduleAsyncBlur()
                invalidate()
            }
        }

    var file: File? = null
        set(value) {
            field?.let {
                for (i in bitmaps) {
                    if (i.key.endsWith(it.absolutePath)) {
                        bitmaps.remove(i.key)
                    }
                }
                bitmap = null
            }
            blurGeneration.incrementAndGet()
            clearCachedBlur()
            loadingKey = null
            field = value
            errorLoadingFile = null
            loadFile()
        }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactiveFramingEnabled) {
            return super.onTouchEvent(event)
        }
        parent?.requestDisallowInterceptTouchEvent(true)
        scaleGestureDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                isDragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleGestureDetector.isInProgress && isDragging && event.pointerCount == 1) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    val bm = bitmap?.takeUnless { it.isRecycled }
                    val slackX = if (bm != null) max(width * 0.25f, (bm.width * cropScale - width) * 0.5f) else width * 0.25f
                    val slackY = if (bm != null) max(height * 0.25f, (bm.height * cropScale - height) * 0.5f) else height * 0.25f
                    cropOffsetX = (cropOffsetX + dx / max(1f, slackX)).coerceIn(-1f, 1f)
                    cropOffsetY = (cropOffsetY + dy / max(1f, slackY)).coerceIn(-1f, 1f)
                    onCropChanged?.invoke(cropOffsetX, cropOffsetY, cropScale)
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val nextIndex = if (event.actionIndex == 0) 1 else 0
                if (nextIndex < event.pointerCount) {
                    lastTouchX = event.getX(nextIndex)
                    lastTouchY = event.getY(nextIndex)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return true
    }

    private fun clearCachedBlur() {
        val old = cachedBlurBitmap
        cachedBlurBitmap = null
        cachedBlurSource = null
        cachedBlurRadius = -1f
        if (old != null && old !== bitmap && !old.isRecycled) {
            old.recycle()
        }
    }

    private fun scheduleAsyncBlur() {
        val src = bitmap?.takeUnless { it.isRecycled } ?: return
        val radius = blur
        if (radius <= 1.0f) {
            clearCachedBlur()
            return
        }
        if (cachedBlurSource === src && cachedBlurBitmap?.isRecycled == false && abs(cachedBlurRadius - radius) <= 0.1f) {
            return
        }
        val gen = blurGeneration.incrementAndGet()
        blurExecutor.execute {
            if (gen != blurGeneration.get() || src.isRecycled) {
                return@execute
            }
            val blurred = try {
                blur(src, radius)
            } catch (e: RuntimeException) {
                Log.e(TAG, "Async blur failed", e)
                null
            } ?: return@execute

            post {
                if (gen != blurGeneration.get() || bitmap !== src || blur <= 1.0f || !isAttachedToWindow) {
                    if (blurred !== src && !blurred.isRecycled) {
                        blurred.recycle()
                    }
                    return@post
                }
                val prev = cachedBlurBitmap
                cachedBlurBitmap = blurred
                cachedBlurSource = src
                cachedBlurRadius = radius
                if (prev != null && prev !== blurred && prev !== bitmap && !prev.isRecycled) {
                    prev.recycle()
                }
                invalidate()
            }
        }
    }

    private fun updateColorMatrix() {
        bitmapPaint.colorFilter = createColorMatrix(brightness, contrast, saturation, warmth)
    }

    private fun loadFile() {
        val targetW = w
        val targetH = h
        if (targetW <= 0 || targetH <= 0) {
            return
        }
        val fileToLoad = file
        if (fileToLoad == null) {
            errorLoadingFile = null
            loadingKey = null
            post { invalidate() }
            return
        }
        val key = "$targetW $targetH ${fileToLoad.absolutePath}"
        if (loadingKey == key) {
            return
        }
        loadingKey = key
        val targetScaledW = scaledScreenWidth ?: targetW
        val targetScaledH = scaledScreenHeight ?: targetH

        object : Thread("PreviewView.loadFile") {
            override fun run() {
                lock.withLock {
                    if (file != fileToLoad || w != targetW || h != targetH) {
                        if (loadingKey == key) loadingKey = null
                        return
                    }
                    val cached = bitmaps[key]?.get()?.takeUnless { it.isRecycled }
                    if (cached != null) {
                        post {
                            if (file == fileToLoad && w == targetW && h == targetH) {
                                bitmap = cached
                                loadingKey = null
                                if (blur > 1.0f) scheduleAsyncBlur()
                                invalidate()
                            }
                        }
                        return
                    }

                    var loaded: Bitmap? = null
                    var err: String? = null
                    var nextShouldScroll = shouldScroll

                    if (fileToLoad.exists() && fileToLoad.canRead()) {
                        Log.d(TAG, "Loading bitmap from $fileToLoad")
                        val original = loadImageFile(fileToLoad, targetW, targetH)
                        if (original != null) {
                            val (bm, isDesired) = scaleBitmap(
                                original,
                                targetScaledW,
                                targetScaledH,
                                targetW,
                                targetH
                            )
                            if (bm !== original) {
                                original.recycle()
                            }
                            nextShouldScroll = isDesired
                            loaded = bm
                        } else {
                            err = context.getString(R.string.preview_failed_to_load)
                            Log.e(TAG, "Failed to load file $fileToLoad")
                        }
                    } else {
                        err = if (fileToLoad.exists()) {
                            Log.e(TAG, "Failed to read file $fileToLoad")
                            context.getString(R.string.preview_failed_to_read)
                        } else {
                            context.getString(R.string.preview_no_image_set)
                        }
                    }

                    if (loaded != null) {
                        bitmaps[key] = WeakReference(loaded)
                    }

                    post {
                        if (loadingKey == key) loadingKey = null
                        if (file == fileToLoad && w == targetW && h == targetH) {
                            shouldScroll = nextShouldScroll
                            errorLoadingFile = err
                            bitmap = loaded
                            clearCachedBlur()
                            if (loaded != null && blur > 1.0f) {
                                scheduleAsyncBlur()
                            }
                            invalidate()
                        }
                    }
                }
            }
        }.start()
    }

    override fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(width, height, oldw, oldh)
        w = width
        h = height
        bitmap = null
        loadingKey = null
        blurGeneration.incrementAndGet()
        clearCachedBlur()
    }

    override fun onDetachedFromWindow() {
        blurGeneration.incrementAndGet()
        clearCachedBlur()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        overlayPaint.color = color
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), placeholderPaint)

        if (file == null) {
            bitmap = null
        } else if (bitmap == null && errorLoadingFile == null) {
            w = width
            h = height
            loadFile()
            canvas.drawText(
                context.getString(R.string.preview_loading),
                width / 2f,
                height / 2f,
                textPaint.apply {
                    textSize = (width / 9.5f).coerceIn(11f * resources.displayMetrics.density, 14f * resources.displayMetrics.density)
                })
        } else if (errorLoadingFile != null) {
            canvas.drawText(
                errorLoadingFile ?: context.getString(R.string.preview_error),
                width / 2f,
                height / 2f,
                textPaint.apply {
                    textSize = (width / 9.5f).coerceIn(11f * resources.displayMetrics.density, 14f * resources.displayMetrics.density)
                })
        }

        val currentBitmap = bitmap?.takeUnless { it.isRecycled }
        if (currentBitmap != null) {
            val drawBm = if (blur > 1.0f) {
                val blurred = cachedBlurBitmap
                if (cachedBlurSource === currentBitmap && blurred != null && !blurred.isRecycled) {
                    blurred
                } else {
                    scheduleAsyncBlur()
                    currentBitmap
                }
            } else {
                currentBitmap
            }
            val scaledW = drawBm.width * cropScale
            val scaledH = drawBm.height * cropScale
            val slackX = max(0f, (scaledW - width) * 0.5f)
            val slackY = max(0f, (scaledH - height) * 0.5f)
            val panX = cropOffsetX * slackX
            val panY = cropOffsetY * slackY

            canvas.withSave {
                translate(panX, panY)
                if (cropScale > 1.001f) {
                    scale(cropScale, cropScale, width * 0.5f, height * 0.5f)
                }
                drawBitmap(
                    drawBm,
                    -0.5f * (drawBm.width - width),
                    -0.5f * (drawBm.height - height),
                    bitmapPaint
                )
            }
        }
        if (currentBitmap == null && file == null) {
            overlayPaint.color = overlayPaint.color or 0xFF000000.toInt()
        }
        canvas.drawPaint(overlayPaint)

        // Draw screen boundaries
        if (!shouldScroll) {
            val screenWidth = scaledScreenWidth?.toFloat()
            val screenHeight = scaledScreenHeight?.toFloat()
            if (screenWidth != null && screenHeight != null && screenWidth > 0 && screenHeight > 0) {
                canvas.drawLine(
                    width / 2f - screenWidth / 2f,
                    height / 2f - screenHeight / 2f,
                    width / 2f - screenWidth / 2f,
                    height / 2f + screenHeight / 2f,
                    clippingPaint
                )
                canvas.drawLine(
                    width / 2f + screenWidth / 2f,
                    height / 2f - screenHeight / 2f,
                    width / 2f + screenWidth / 2f,
                    height / 2f + screenHeight / 2f,
                    clippingPaint
                )
            }
        }
    }
}
