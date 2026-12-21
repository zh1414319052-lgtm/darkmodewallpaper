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

const val MAX_BITMAP_BYTES = 100 * 1024 * 1024

const val DONATE_HTML =
    "&#x1f49c; <a href=\"https://cvzi.github.io/.github/\">Donate &amp; Support</a>"

const val DAY = false
const val NIGHT = true

typealias DayOrNight = Boolean
typealias StringRes = Int

open class WallpaperStatus
class WallpaperStatusLoading : WallpaperStatus()
open class WallpaperStatusLoaded : WallpaperStatus()
class WallpaperStatusLoadedImage : WallpaperStatusLoaded()
class WallpaperStatusLoadedSolid : WallpaperStatusLoaded()
class WallpaperStatusLoadedBlending : WallpaperStatusLoaded()

enum class NightModeTrigger {
    SYSTEM,
    TIMERANGE,
    SOLAR,
    FOUR_SLOT;

    companion object {
        fun valueOfOrFirst(value: String?) = value?.run {
            try {
                valueOf(value)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: entries[0]
    }
}

enum class ManualOverrideMode {
    AUTO,
    FORCE_DAY,
    FORCE_NIGHT;

    fun next(): ManualOverrideMode = when (this) {
        AUTO -> FORCE_DAY
        FORCE_DAY -> FORCE_NIGHT
        FORCE_NIGHT -> AUTO
    }

    companion object {
        fun valueOfOrFirst(value: String?) = value?.run {
            try {
                valueOf(value)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: AUTO
    }
}

enum class TimeSlot {
    DAWN,
    DAY,
    SUNSET,
    NIGHT;

    fun toDayOrNight(): DayOrNight = this == NIGHT

    companion object {
        fun fromDayOrNight(dayOrNight: DayOrNight): TimeSlot =
            if (dayOrNight == com.github.cvzi.darkmodewallpaper.NIGHT) NIGHT else DAY
    }
}

enum class UnlockAnimationStyle {
    CROSSFADE,
    ZOOM_OUT,
    BLUR_DISSOLVE;

    companion object {
        fun valueOfOrFirst(value: String?) = value?.run {
            try {
                valueOf(value)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: CROSSFADE
    }
}

enum class ScrollingMode {
    AUTOMATIC, ON, OFF, REVERSE
}

data class NightVisualPreset(
    val id: String,
    val labelRes: Int,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val blur: Float,
    val overlayColor: Int
)

object NightVisualPresets {
    val SOFT_DIM = NightVisualPreset(
        id = "soft_dim",
        labelRes = R.string.preset_soft_dim,
        brightness = -45f,
        contrast = 0.95f,
        saturation = 0.85f,
        warmth = 0.25f,
        blur = 0f,
        overlayColor = 0x40000000
    )
    val DEEP_NIGHT = NightVisualPreset(
        id = "deep_night",
        labelRes = R.string.preset_deep_night,
        brightness = -90f,
        contrast = 0.90f,
        saturation = 0.75f,
        warmth = 0.15f,
        blur = 0f,
        overlayColor = 0x78000000
    )
    val FROSTED_GLASS = NightVisualPreset(
        id = "frosted_glass",
        labelRes = R.string.preset_frosted_glass,
        brightness = -35f,
        contrast = 0.95f,
        saturation = 0.90f,
        warmth = 0.0f,
        blur = 18f,
        overlayColor = 0x35000000
    )
    val AMOLED_DARK = NightVisualPreset(
        id = "amoled_dark",
        labelRes = R.string.preset_amoled_dark,
        brightness = -140f,
        contrast = 0.85f,
        saturation = 0.65f,
        warmth = 0.10f,
        blur = 0f,
        overlayColor = 0xAA000000.toInt()
    )
}
