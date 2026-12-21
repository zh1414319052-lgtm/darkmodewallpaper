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
package com.github.cvzi.darkmodewallpaper

import android.app.WallpaperColors
import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.IOException

/**
 * All relevant properties of a Wallpaper
 *
 * @property brightness Value from ≈-255 to 0 to ≈255
 * @property contrast Value from ≈0.1 to 1 to ≈1.5
 * @property blur Value from 0.0 to 100.0
 * @property saturation Value from 0.0 to 2.0 (1.0 = original)
 * @property warmth Value from -1.0 (cool) to 1.0 (warm eye-care)
 * @property cropOffsetX Framing pan X (-1.0 to 1.0)
 * @property cropOffsetY Framing pan Y (-1.0 to 1.0)
 * @property cropScale Framing zoom scale (1.0 to 3.0)
 */
data class WallpaperImage(
    val imageFile: File?,
    val color: Int,
    val brightness: Float,
    val contrast: Float,
    val blur: Float,
    val scrollingMode: ScrollingMode,
    val expiration: Int?,
    val animated: Boolean,
    val customWallpaperColors: WallpaperColors?,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val cropOffsetX: Float = 0f,
    val cropOffsetY: Float = 0f,
    val cropScale: Float = 1f,
    val timeSlot: TimeSlot = TimeSlot.DAY
)

const val IMAGEPROVIDERTAG = "ImageProvider"

abstract class ImageProvider {
    abstract fun get(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        callback: ((WallpaperImage) -> Unit)
    )

    open fun get(
        timeSlot: TimeSlot,
        isLockScreen: Boolean,
        callback: ((WallpaperImage) -> Unit)
    ) = get(timeSlot.toDayOrNight(), isLockScreen, callback)

    abstract fun storeFileLocation(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean
    ): File
}

class StaticDayAndNightProvider(val context: Context) : ImageProvider() {
    private val preferencesLockScreen =
        Preferences(context, R.string.pref_file_lock_screen)
    private val preferencesHomeScreen =
        Preferences(context, R.string.pref_file)
    private val slideshowManager = SlideshowManager(context)

    private fun dayFileName(isLockScreen: Boolean): String {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return dayFileName(isLockScreen, currentPreferences.animatedFileDay)
    }

    private fun nightFileName(isLockScreen: Boolean): String {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return nightFileName(isLockScreen, currentPreferences.animatedFileNight)
    }

    private fun dayFileName(isLockScreen: Boolean, isAnimated: Boolean): String {
        return if (isAnimated) {
            context.getString(if (isLockScreen) R.string.file_name_gif_day_lock_wallpaper else R.string.file_name_gif_day_wallpaper)
        } else {
            context.getString(if (isLockScreen) R.string.file_name_day_lock_wallpaper else R.string.file_name_day_wallpaper)
        }
    }

    private fun nightFileName(isLockScreen: Boolean, isAnimated: Boolean): String {
        return if (isAnimated) {
            context.getString(if (isLockScreen) R.string.file_name_gif_night_lock_wallpaper else R.string.file_name_gif_night_wallpaper)
        } else {
            context.getString(if (isLockScreen) R.string.file_name_night_lock_wallpaper else R.string.file_name_night_wallpaper)
        }
    }

    private fun extraSlotFileName(slot: TimeSlot, isLockScreen: Boolean, isAnimated: Boolean): String {
        return when (slot) {
            TimeSlot.DAWN -> if (isAnimated) {
                context.getString(if (isLockScreen) R.string.file_name_gif_dawn_lock_wallpaper else R.string.file_name_gif_dawn_wallpaper)
            } else {
                context.getString(if (isLockScreen) R.string.file_name_dawn_lock_wallpaper else R.string.file_name_dawn_wallpaper)
            }
            TimeSlot.SUNSET -> if (isAnimated) {
                context.getString(if (isLockScreen) R.string.file_name_gif_sunset_lock_wallpaper else R.string.file_name_gif_sunset_wallpaper)
            } else {
                context.getString(if (isLockScreen) R.string.file_name_sunset_lock_wallpaper else R.string.file_name_sunset_wallpaper)
            }
            TimeSlot.DAY -> dayFileName(isLockScreen, isAnimated)
            TimeSlot.NIGHT -> nightFileName(isLockScreen, isAnimated)
        }
    }

    fun extraSlotFileLocation(slot: TimeSlot, isLockScreen: Boolean, isAnimated: Boolean): File {
        return File(
            context.createDeviceProtectedStorageContext().filesDir,
            extraSlotFileName(slot, isLockScreen, isAnimated)
        )
    }

    fun extraSlotFileLocation(slot: TimeSlot, isLockScreen: Boolean): File {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        val animated = when (slot) {
            TimeSlot.DAWN -> currentPreferences.animatedFileDawn
            TimeSlot.SUNSET -> currentPreferences.animatedFileSunset
            TimeSlot.DAY -> currentPreferences.animatedFileDay
            TimeSlot.NIGHT -> currentPreferences.animatedFileNight
        }
        return extraSlotFileLocation(slot, isLockScreen, animated)
    }

    fun setNewExtraSlotFile(slot: TimeSlot, isLockScreen: Boolean, isAnimated: Boolean, file: File) {
        if (slot == TimeSlot.DAY || slot == TimeSlot.NIGHT) {
            setNewFile(slot.toDayOrNight(), isLockScreen, isAnimated, file)
            return
        }
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        extraSlotFileLocation(slot, isLockScreen, isAnimated = false).run { if (exists()) delete() }
        extraSlotFileLocation(slot, isLockScreen, isAnimated = true).run { if (exists()) delete() }
        file.renameTo(extraSlotFileLocation(slot, isLockScreen, isAnimated = isAnimated))
        if (slot == TimeSlot.DAWN) {
            currentPreferences.animatedFileDawn = isAnimated
        } else if (slot == TimeSlot.SUNSET) {
            currentPreferences.animatedFileSunset = isAnimated
        }
    }

    fun clearExtraSlotFile(slot: TimeSlot, isLockScreen: Boolean) {
        if (slot != TimeSlot.DAWN && slot != TimeSlot.SUNSET) return
        extraSlotFileLocation(slot, isLockScreen, isAnimated = false).delete()
        extraSlotFileLocation(slot, isLockScreen, isAnimated = true).delete()
    }

    private fun dayFileLocation(isLockScreen: Boolean, isAnimated: Boolean): File {
        val oldFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            dayFileName(isLockScreen, isAnimated)
        )
        val newFile = File(
            context.createDeviceProtectedStorageContext().filesDir,
            dayFileName(isLockScreen, isAnimated)
        )
        if (newFile.exists() || !oldFile.exists()) {
            return newFile
        }
        return oldFile
    }

    private fun nightFileLocation(isLockScreen: Boolean, isAnimated: Boolean): File {
        val oldFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            nightFileName(isLockScreen, isAnimated)
        )
        val newFile = File(
            context.createDeviceProtectedStorageContext().filesDir,
            nightFileName(isLockScreen, isAnimated)
        )
        if (newFile.exists() || !oldFile.exists()) {
            return newFile
        }
        return oldFile
    }

    private fun dayFileLocation(isLockScreen: Boolean): File {
        val oldFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            dayFileName(isLockScreen)
        )
        val newFile = File(
            context.createDeviceProtectedStorageContext().filesDir,
            dayFileName(isLockScreen)
        )
        if (newFile.exists() || !oldFile.exists()) {
            return newFile
        }
        return oldFile
    }

    private fun nightFileLocation(isLockScreen: Boolean): File {
        val oldFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            nightFileName(isLockScreen)
        )
        val newFile = File(
            context.createDeviceProtectedStorageContext().filesDir,
            nightFileName(isLockScreen)
        )
        if (newFile.exists() || !oldFile.exists()) {
            return newFile
        }
        return oldFile
    }

    private fun migrateLegacyFile(oldFile: File, newFile: File) {
        if (!oldFile.exists() || newFile.exists()) {
            return
        }
        try {
            oldFile.copyTo(newFile).let { copied ->
                if (copied.exists() && copied.canRead() && copied.length() > 0L && copied.length() == oldFile.length()) {
                    Log.v(IMAGEPROVIDERTAG, "Successfully copied $oldFile to $newFile")
                    oldFile.delete()
                } else {
                    Log.e(IMAGEPROVIDERTAG, "Could not copy $oldFile to $newFile")
                }
            }
        } catch (e: IOException) {
            Log.e(IMAGEPROVIDERTAG, "Error migrating $oldFile to $newFile", e)
        } catch (e: SecurityException) {
            Log.e(IMAGEPROVIDERTAG, "Permission error migrating $oldFile to $newFile", e)
        }
    }

    fun moveFilesToDeviceProtectedStorage() {
        val deviceContext = context.createDeviceProtectedStorageContext()
        val legacyDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return
        Log.d(IMAGEPROVIDERTAG, "Moving files to device protected storage")

        val homeDayName = dayFileName(isLockScreen = false, preferencesHomeScreen.animatedFileDay)
        migrateLegacyFile(File(legacyDir, homeDayName), File(deviceContext.filesDir, homeDayName))

        val homeNightName = nightFileName(isLockScreen = false, preferencesHomeScreen.animatedFileNight)
        migrateLegacyFile(File(legacyDir, homeNightName), File(deviceContext.filesDir, homeNightName))

        val lockDayName = dayFileName(isLockScreen = true, preferencesLockScreen.animatedFileDay)
        migrateLegacyFile(File(legacyDir, lockDayName), File(deviceContext.filesDir, lockDayName))

        val lockNightName = nightFileName(isLockScreen = true, preferencesLockScreen.animatedFileNight)
        migrateLegacyFile(File(legacyDir, lockNightName), File(deviceContext.filesDir, lockNightName))
    }

    fun setNewFile(dayOrNight: DayOrNight, isLockScreen: Boolean, isAnimated: Boolean, file: File) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        // Delete existing files
        storeFileLocation(dayOrNight, isLockScreen, isAnimated = false).run {
            if (exists()) {
                try {
                    delete()
                } catch (e: IOException) {
                    Log.e(IMAGEPROVIDERTAG, "Could not delete old static file: $this", e)
                }
            }
        }
        storeFileLocation(dayOrNight, isLockScreen, isAnimated = true).run {
            if (exists()) {
                try {
                    delete()
                } catch (e: IOException) {
                    Log.e(IMAGEPROVIDERTAG, "Could not delete animated static file: $this", e)
                }
            }
        }

        // Rename file to name depending on whether it is animated or not
        file.renameTo(storeFileLocation(dayOrNight, isLockScreen, isAnimated = isAnimated))

        if (dayOrNight == NIGHT) {
            currentPreferences.animatedFileNight = isAnimated
        } else {
            currentPreferences.animatedFileDay = isAnimated
        }
    }

    fun setBrightness(dayOrNight: DayOrNight, isLockScreen: Boolean, brightness: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.brightnessNight = brightness
        } else {
            currentPreferences.brightnessDay = brightness
        }
    }

    fun getBrightness(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.brightnessNight else currentPreferences.brightnessDay
    }

    fun setContrast(dayOrNight: DayOrNight, isLockScreen: Boolean, contrast: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.contrastNight = contrast
        } else {
            currentPreferences.contrastDay = contrast
        }
    }

    fun getContrast(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.contrastNight else currentPreferences.contrastDay
    }

    fun setSaturation(dayOrNight: DayOrNight, isLockScreen: Boolean, saturation: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.saturationNight = saturation
        } else {
            currentPreferences.saturationDay = saturation
        }
    }

    fun getSaturation(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.saturationNight else currentPreferences.saturationDay
    }

    fun setWarmth(dayOrNight: DayOrNight, isLockScreen: Boolean, warmth: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.warmthNight = warmth
        } else {
            currentPreferences.warmthDay = warmth
        }
    }

    fun getWarmth(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.warmthNight else currentPreferences.warmthDay
    }

    fun setCrop(dayOrNight: DayOrNight, isLockScreen: Boolean, offsetX: Float, offsetY: Float, scale: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.cropOffsetXNight = offsetX
            currentPreferences.cropOffsetYNight = offsetY
            currentPreferences.cropScaleNight = scale
        } else {
            currentPreferences.cropOffsetXDay = offsetX
            currentPreferences.cropOffsetYDay = offsetY
            currentPreferences.cropScaleDay = scale
        }
    }

    fun getCropOffsetX(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.cropOffsetXNight else currentPreferences.cropOffsetXDay
    }

    fun getCropOffsetY(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.cropOffsetYNight else currentPreferences.cropOffsetYDay
    }

    fun getCropScale(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.cropScaleNight else currentPreferences.cropScaleDay
    }

    fun setBlur(dayOrNight: DayOrNight, isLockScreen: Boolean, blur: Float) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.blurNight = blur
        } else {
            currentPreferences.blurDay = blur
        }
    }

    fun getBlur(dayOrNight: DayOrNight, isLockScreen: Boolean): Float {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.blurNight else currentPreferences.blurDay
    }

    fun setColor(dayOrNight: DayOrNight, isLockScreen: Boolean, color: Int) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.colorNight = color
        } else {
            currentPreferences.colorDay = color
        }
    }

    fun getColor(dayOrNight: DayOrNight, isLockScreen: Boolean): Int {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.colorNight else currentPreferences.colorDay
    }

    fun setUseColor(dayOrNight: DayOrNight, isLockScreen: Boolean, enabled: Boolean) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.useNightColor = enabled
        } else {
            currentPreferences.useDayColor = enabled
        }
    }

    fun getUseColor(dayOrNight: DayOrNight, isLockScreen: Boolean): Boolean {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.useNightColor else currentPreferences.useDayColor
    }

    fun setUseColorOnly(dayOrNight: DayOrNight, isLockScreen: Boolean, enabled: Boolean) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.useNightColorOnly = enabled
        } else {
            currentPreferences.useDayColorOnly = enabled
        }
    }

    fun getUseColorOnly(dayOrNight: DayOrNight, isLockScreen: Boolean): Boolean {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) currentPreferences.useNightColorOnly else currentPreferences.useDayColorOnly
    }

    fun setUseNightWallpaper(isLockScreen: Boolean, enabled: Boolean) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        currentPreferences.useNightWallpaper = enabled
    }

    fun getUseNightWallpaper(isLockScreen: Boolean): Boolean {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return currentPreferences.useNightWallpaper
    }

    fun setScrollingMode(dayOrNight: DayOrNight, scrollingMode: ScrollingMode) {
        if (dayOrNight == NIGHT) {
            preferencesHomeScreen.scrollingModeNight = scrollingMode
        } else {
            preferencesHomeScreen.scrollingModeDay = scrollingMode
        }
    }

    fun getScrollingMode(dayOrNight: DayOrNight): ScrollingMode {
        return if (dayOrNight == NIGHT) {
            preferencesHomeScreen.scrollingModeNight
        } else {
            preferencesHomeScreen.scrollingModeDay
        }
    }

    fun isAnimated(dayOrNight: DayOrNight, isLockScreen: Boolean): Boolean {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (preferencesHomeScreen.slideshowEnabled) {
            val slide = resolveSlideshowFile(dayOrNight, isLockScreen, currentPreferences)
            if (slide != null) {
                return slideshowManager.isAnimatedFile(slide)
            }
        }
        return if (dayOrNight == NIGHT && currentPreferences.useNightWallpaper) {
            currentPreferences.animatedFileNight
        } else {
            currentPreferences.animatedFileDay
        }
    }

    private fun resolveSlideshowFile(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        currentPreferences: Preferences
    ): File? {
        if (!preferencesHomeScreen.slideshowEnabled) return null
        if (dayOrNight == NIGHT) {
            if (currentPreferences.useNightWallpaper) {
                slideshowManager.getCurrentFile(NIGHT, isLockScreen)?.let { return it }
            }
            return slideshowManager.getCurrentFile(DAY, isLockScreen)
        }
        return slideshowManager.getCurrentFile(DAY, isLockScreen)
    }

    override fun get(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        callback: ((WallpaperImage) -> Unit)
    ) {
        get(TimeSlot.fromDayOrNight(dayOrNight), isLockScreen, callback)
    }

    override fun get(
        timeSlot: TimeSlot,
        isLockScreen: Boolean,
        callback: ((WallpaperImage) -> Unit)
    ) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        val dayOrNight = timeSlot.toDayOrNight()

        // Handle optional dedicated Dawn / Sunset images in 4-slot sky mode
        if (timeSlot == TimeSlot.DAWN || timeSlot == TimeSlot.SUNSET) {
            val dedicated = extraSlotFileLocation(timeSlot, isLockScreen)
            val hasDedicated = dedicated.exists() && dedicated.canRead()
            val baseFile = if (hasDedicated) {
                dedicated
            } else if (currentPreferences.useDayColorOnly) {
                null
            } else {
                resolveSlideshowFile(DAY, isLockScreen, currentPreferences) ?: dayFileLocation(isLockScreen)
            }
            val animated = if (hasDedicated) {
                if (timeSlot == TimeSlot.DAWN) currentPreferences.animatedFileDawn else currentPreferences.animatedFileSunset
            } else if (baseFile != null && preferencesHomeScreen.slideshowEnabled) {
                slideshowManager.isAnimatedFile(baseFile)
            } else {
                currentPreferences.animatedFileDay
            }
            var brightness = currentPreferences.brightnessDay
            var contrast = currentPreferences.contrastDay
            var saturation = currentPreferences.saturationDay
            var warmth = currentPreferences.warmthDay
            var overlayColor = if (currentPreferences.useDayColor) currentPreferences.colorDay else 0
            if (!hasDedicated) {
                // Automatic atmospheric lighting grade when no separate dawn/sunset image was uploaded
                if (timeSlot == TimeSlot.DAWN) {
                    brightness = (brightness - 18f).coerceIn(-255f, 255f)
                    warmth = (warmth + 0.22f).coerceIn(-1f, 1f)
                    if (overlayColor == 0) overlayColor = 0x22FF9E44
                } else {
                    brightness = (brightness - 28f).coerceIn(-255f, 255f)
                    saturation = (saturation * 1.08f).coerceIn(0f, 2f)
                    warmth = (warmth + 0.45f).coerceIn(-1f, 1f)
                    if (overlayColor == 0) overlayColor = 0x33E06020
                }
            }
            val customColors = if (currentPreferences.customWallpaperColorsDay) {
                getWallpaperColors(DAY, isLockScreen)
            } else null

            callback(
                WallpaperImage(
                    imageFile = baseFile,
                    color = overlayColor,
                    brightness = brightness,
                    contrast = contrast,
                    blur = currentPreferences.blurDay,
                    scrollingMode = currentPreferences.scrollingModeDay,
                    expiration = -1,
                    animated = animated,
                    customWallpaperColors = customColors,
                    saturation = saturation,
                    warmth = warmth,
                    cropOffsetX = currentPreferences.cropOffsetXDay,
                    cropOffsetY = currentPreferences.cropOffsetYDay,
                    cropScale = currentPreferences.cropScaleDay,
                    timeSlot = timeSlot
                )
            )
            return
        }

        val slideFile = resolveSlideshowFile(dayOrNight, isLockScreen, currentPreferences)
        val imageFile =
            if ((dayOrNight == NIGHT && currentPreferences.useNightColorOnly) || (dayOrNight == DAY && currentPreferences.useDayColorOnly)) {
                null
            } else if (slideFile != null) {
                slideFile
            } else if (dayOrNight == NIGHT && currentPreferences.useNightWallpaper && nightFileLocation(
                    isLockScreen
                ).exists()
            ) {
                nightFileLocation(isLockScreen)
            } else {
                dayFileLocation(isLockScreen)
            }

        val overlayColor = if (dayOrNight == NIGHT && currentPreferences.useNightColor) {
            currentPreferences.colorNight
        } else if (dayOrNight == DAY && currentPreferences.useDayColor) {
            currentPreferences.colorDay
        } else {
            0
        }

        val brightness =
            if (dayOrNight == NIGHT) currentPreferences.brightnessNight else currentPreferences.brightnessDay
        val contrast =
            if (dayOrNight == NIGHT) currentPreferences.contrastNight else currentPreferences.contrastDay
        val saturation =
            if (dayOrNight == NIGHT) currentPreferences.saturationNight else currentPreferences.saturationDay
        val warmth =
            if (dayOrNight == NIGHT) currentPreferences.warmthNight else currentPreferences.warmthDay
        val blur =
            if (dayOrNight == NIGHT) currentPreferences.blurNight else currentPreferences.blurDay
        val cropOffsetX =
            if (dayOrNight == NIGHT) currentPreferences.cropOffsetXNight else currentPreferences.cropOffsetXDay
        val cropOffsetY =
            if (dayOrNight == NIGHT) currentPreferences.cropOffsetYNight else currentPreferences.cropOffsetYDay
        val cropScale =
            if (dayOrNight == NIGHT) currentPreferences.cropScaleNight else currentPreferences.cropScaleDay

        val scrollingMode =
            if (dayOrNight == NIGHT) currentPreferences.scrollingModeNight else currentPreferences.scrollingModeDay

        val animated = if (slideFile != null) {
            slideshowManager.isAnimatedFile(slideFile)
        } else {
            isAnimated(dayOrNight, isLockScreen)
        }

        val customWallpaperColors =
            if (dayOrNight == NIGHT && currentPreferences.customWallpaperColorsNight) {
                getWallpaperColors(NIGHT, isLockScreen)
            } else if (dayOrNight == DAY && currentPreferences.customWallpaperColorsDay) {
                getWallpaperColors(DAY, isLockScreen)
            } else {
                null
            }

        callback(
            WallpaperImage(
                imageFile = imageFile,
                color = overlayColor,
                brightness = brightness,
                contrast = contrast,
                blur = blur,
                scrollingMode = scrollingMode,
                expiration = -1,
                animated = animated,
                customWallpaperColors = customColorsOrNull(customWallpaperColors),
                saturation = saturation,
                warmth = warmth,
                cropOffsetX = cropOffsetX,
                cropOffsetY = cropOffsetY,
                cropScale = cropScale,
                timeSlot = timeSlot
            )
        )
    }

    private fun customColorsOrNull(c: WallpaperColors?): WallpaperColors? = c

    fun storeFileLocation(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        isAnimated: Boolean
    ): File {
        return if (dayOrNight == NIGHT) nightFileLocation(
            isLockScreen,
            isAnimated
        ) else dayFileLocation(
            isLockScreen, isAnimated
        )
    }

    override fun storeFileLocation(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean
    ): File {
        return if (dayOrNight == NIGHT) nightFileLocation(isLockScreen) else dayFileLocation(
            isLockScreen
        )
    }

    fun getWallpaperColors(dayOrNight: DayOrNight, isLockScreen: Boolean): WallpaperColors? {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) {
            currentPreferences.getWallpaperColorsNight()
        } else {
            currentPreferences.getWallpaperColorsDay()
        }
    }

    fun setWallpaperColors(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        wallpaperColors: WallpaperColors?
    ) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.setWallpaperColorsNight(wallpaperColors)
        } else {
            currentPreferences.setWallpaperColorsDay(wallpaperColors)
        }
    }

    fun setUseCustomWallpaperColors(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        enabled: Boolean
    ) {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        if (dayOrNight == NIGHT) {
            currentPreferences.customWallpaperColorsNight = enabled
        } else {
            currentPreferences.customWallpaperColorsDay = enabled
        }
    }

    fun useCustomWallpaperColors(dayOrNight: DayOrNight, isLockScreen: Boolean): Boolean {
        val currentPreferences = if (isLockScreen) preferencesLockScreen else preferencesHomeScreen
        return if (dayOrNight == NIGHT) {
            currentPreferences.customWallpaperColorsNight
        } else {
            currentPreferences.customWallpaperColorsDay
        }
    }
}
