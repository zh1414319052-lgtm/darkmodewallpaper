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
package com.github.cvzi.darkmodewallpaper.animation

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.github.cvzi.darkmodewallpaper.BitmapOrDrawable
import com.github.cvzi.darkmodewallpaper.scaleDrawableToCanvas

class BlendImages(
    private val blendFromBitmapOrDrawable: BitmapOrDrawable?,
    private val blendFromColor: Int,
    private val blendFromOffsetXPixel: Float,
    private val blendFromOffsetYPixel: Float,
    private val durationMs: Long = 280L
) {
    private var blendToBitmap: Bitmap? = null
    private var blendToDrawable: Drawable? = null
    private val overlayPaint = Paint()
    private val toPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
        isAntiAlias = false
    }
    private var startTimeMs: Long = -1L

    fun draw(
        canvas: Canvas,
        toBitmapOrDrawable: BitmapOrDrawable? = null,
        newColor: Int,
        offsetX: Float,
        offsetY: Float,
        reverseScroll: Boolean,
        width: Int,
        height: Int
    ): Boolean {
        val now = SystemClock.uptimeMillis()
        if (startTimeMs < 0L) {
            startTimeMs = now
        }
        val elapsed = (now - startTimeMs).coerceAtLeast(0L)
        val fraction = if (durationMs <= 0L) 1f else (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val blendAlpha = (5 + (250f * fraction).toInt()).coerceIn(0, 255)

        if (blendToBitmap == null && blendToDrawable == null && toBitmapOrDrawable != null) {
            if (toBitmapOrDrawable.bitmap != null) {
                blendToBitmap = toBitmapOrDrawable.bitmap
            } else {
                blendToDrawable = toBitmapOrDrawable.drawable
            }
        }
        val blendFromBitmap = blendFromBitmapOrDrawable?.bitmap?.takeUnless { it.isRecycled }
        val blendFromDrawable = blendFromBitmapOrDrawable?.drawable

        val toBM = blendToBitmap?.takeUnless { it.isRecycled || it === blendFromBitmap }
        val toDrawable = blendToDrawable?.takeUnless { it === blendFromDrawable }

        // Old content
        if (blendFromBitmap != null) {
            canvas.drawBitmap(
                blendFromBitmap,
                blendFromOffsetXPixel,
                blendFromOffsetYPixel,
                null
            )
        } else if (blendFromDrawable != null) {
            canvas.withTranslation(blendFromOffsetXPixel, blendFromOffsetYPixel) {
                val (scale, _, _) = scaleDrawableToCanvas(blendFromDrawable, width, height)
                if (scale != 1f) {
                    scale(scale, scale)
                }
                blendFromDrawable.draw(this)
            }
        }

        // Old color overlay
        overlayPaint.color = blendFromColor
        if (overlayPaint.color != 0) {
            canvas.drawPaint(overlayPaint)
        }

        // New content
        val ox = if (reverseScroll) {
            -(1f - offsetX)
        } else {
            -offsetX
        }
        if (toBM != null) {
            toPaint.alpha = blendAlpha
            canvas.drawBitmap(
                toBM,
                ox * (toBM.width - width),
                -offsetY * (toBM.height - height),
                toPaint
            )
        } else if (toDrawable != null) {
            toDrawable.alpha = blendAlpha
            toDrawable.setTintBlendMode(BlendMode.SRC_OVER)

            canvas.withSave {
                val (scale, imageWidth, imageHeight) = scaleDrawableToCanvas(
                    toDrawable,
                    width,
                    height
                )
                translate(ox * (imageWidth - width), -offsetY * (imageHeight - height))
                if (scale != 1f) {
                    scale(scale, scale)
                }
                toDrawable.draw(this)
            }
        }

        // New color overlay
        overlayPaint.color = newColor
        if (overlayPaint.color != 0) {
            val targetAlpha = overlayPaint.alpha
            overlayPaint.alpha = if (blendAlpha < targetAlpha) blendAlpha else targetAlpha
            canvas.drawPaint(overlayPaint)
        }

        if (fraction >= 1f) {
            toDrawable?.alpha = 255
            return false
        }
        return true
    }
}
