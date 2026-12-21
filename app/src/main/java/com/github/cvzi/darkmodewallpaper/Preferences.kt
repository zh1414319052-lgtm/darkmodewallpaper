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

import android.app.WallpaperColors
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import org.json.JSONObject

class Preferences(mContext: Context, private val prefFile: StringRes) {
    companion object {
        fun movePreferencesToDeviceProtectedStorage(
            mContext: Context,
            prefFileName: String
        ): Boolean {
            try {
                val deviceContext = mContext.createDeviceProtectedStorageContext()
                if (deviceContext.moveSharedPreferencesFrom(mContext, prefFileName)) {
                    Log.d("Preferences", "Migrated shared preferences!")
                    return true
                } else {
                    Log.w("Preferences", "Failed to migrate shared preferences")
                }
            } catch (e: Exception) {
                Log.e("Preferences", "Error when migrating shared preferences", e)
            }
            return false
        }
    }

    private var context = mContext.createDeviceProtectedStorageContext()
    private val pref: SharedPreferences =
        context.getSharedPreferences(context.getString(prefFile), Context.MODE_PRIVATE)
    var colorDay: Int
        get() = pref.getString(
            context.getString(R.string.pref_color_day_key),
            context.getString(R.string.pref_color_day_default)
        )?.toIntOrNull() ?: 0
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_color_day_key),
                value.toString()
            )
        }

    var colorNight: Int
        get() = pref.getString(
            context.getString(R.string.pref_color_night_key),
            context.getString(R.string.pref_color_night_default)
        )?.toIntOrNull() ?: 0
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_color_night_key),
                value.toString()
            )
        }

    /** Value ≈-255 to 0 to ≈255 */
    var brightnessDay: Float
        get() = pref.getString(
            context.getString(R.string.pref_brightness_day_key),
            context.getString(R.string.pref_brightness_day_default)
        )?.toFloatOrNull() ?: 0f
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_brightness_day_key),
                value.toString()
            )
        }

    /** Value ≈-255 to 0 to ≈255 */
    var brightnessNight: Float
        get() = pref.getString(
            context.getString(R.string.pref_brightness_night_key),
            context.getString(R.string.pref_brightness_night_default)
        )?.toFloatOrNull() ?: 0f
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_brightness_night_key),
                value.toString()
            )
        }

    /** Value ≈0.1 to 1 to ≈1.5 */
    var contrastDay: Float
        get() = pref.getString(
            context.getString(R.string.pref_contrast_day_key),
            context.getString(R.string.pref_contrast_day_default)
        )?.toFloatOrNull() ?: 1f
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_contrast_day_key),
                value.toString()
            )
        }

    /** Value ≈0.1 to 1 to ≈1.5 */
    var contrastNight: Float
        get() = pref.getString(
            context.getString(R.string.pref_contrast_night_key),
            context.getString(R.string.pref_contrast_night_default)
        )?.toFloatOrNull() ?: 1f
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_contrast_night_key),
                value.toString()
            )
        }

    /** Value 0.0 to 100.0 */
    var blurDay: Float
        get() = (pref.getString(
            context.getString(R.string.pref_blur_day_key),
            context.getString(R.string.pref_blur_day_default)
        )?.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_blur_day_key),
                value.toString()
            )
        }

    /** Value 0.0 to 100.0 */
    var blurNight: Float
        get() = (pref.getString(
            context.getString(R.string.pref_blur_night_key),
            context.getString(R.string.pref_blur_night_default)
        )?.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_blur_night_key),
                value.toString()
            )
        }
    var scrollingModeDay: ScrollingMode
        get() = try {
            ScrollingMode.valueOf(
                pref.getString(
                    context.getString(R.string.pref_scrolling_mode_day_key),
                    ScrollingMode.entries[0].name
                ) ?: ScrollingMode.entries[0].name
            )
        } catch (_: IllegalArgumentException) {
            ScrollingMode.entries[0]
        }
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_scrolling_mode_day_key),
                value.name
            )
        }
    var scrollingModeNight: ScrollingMode
        get() = try {
            ScrollingMode.valueOf(
                pref.getString(
                    context.getString(R.string.pref_scrolling_mode_night_key),
                    ScrollingMode.entries[0].name
                ) ?: ScrollingMode.entries[0].name
            )
        } catch (_: IllegalArgumentException) {
            ScrollingMode.entries[0]
        }
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_scrolling_mode_night_key),
                value.name
            )
        }
    var useNightWallpaper: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_use_night_wallpaper_key),
            context.resources.getBoolean(R.bool.pref_use_night_wallpaper_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_use_night_wallpaper_key),
                value
            )
        }
    var useDayColor: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_use_day_color_key),
            context.resources.getBoolean(R.bool.pref_use_day_color_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_use_day_color_key),
                value
            )
        }
    var useNightColor: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_use_night_color_key),
            context.resources.getBoolean(R.bool.pref_use_night_color_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_use_night_color_key),
                value
            )
        }

    var useDayColorOnly: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_use_day_color_only_key),
            context.resources.getBoolean(R.bool.pref_use_day_color_only_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_use_day_color_only_key),
                value
            )
        }

    var useNightColorOnly: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_use_night_color_only_key),
            context.resources.getBoolean(R.bool.pref_use_night_color_only_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_use_night_color_only_key),
                value
            )
        }

    var separateLockScreen: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_separate_lock_screen_key),
            context.resources.getBoolean(R.bool.pref_separate_lock_screen_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_separate_lock_screen_key),
                value
            )
        }

    var previewMode: Int
        get() = pref.getString(
            context.getString(R.string.pref_preview_mode_key),
            context.getString(R.string.pref_preview_mode_default)
        )?.toIntOrNull() ?: 0
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_preview_mode_key),
                value.toString()
            )
        }

    var animateFromLockScreen: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_animate_from_lock_screen_key),
            context.resources.getBoolean(R.bool.pref_animate_from_lock_screen_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_animate_from_lock_screen_key),
                value
            )
        }

    var nightModeTrigger: NightModeTrigger
        get() = NightModeTrigger.valueOfOrFirst(
            pref.getString(
                context.getString(R.string.pref_night_mode_trigger_key),
                context.getString(R.string.pref_night_mode_trigger_default)
            )
        )
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_night_mode_trigger_key),
                value.toString()
            )
        }

    var nightModeTimeRange: String
        get() = pref.getString(
            context.getString(R.string.pref_night_mode_time_range_key),
            context.getString(R.string.pref_night_mode_time_range_default)
        ) ?: context.getString(R.string.pref_night_mode_time_range_default)
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_night_mode_time_range_key),
                value
            )
        }

    var zoomEnabled: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_zoom_enabled_key),
            context.resources.getBoolean(R.bool.pref_zoom_enabled_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_zoom_enabled_key),
                value
            )
        }

    var notifyColors: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_notify_colors_key),
            context.resources.getBoolean(R.bool.pref_notify_colors_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_notify_colors_key),
                value
            )
        }

    var notifyColorsImmediatelyAfterUnlock: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_notify_colors_immediately_after_unlock_key),
            context.resources.getBoolean(R.bool.pref_notify_colors_immediately_after_unlock_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_notify_colors_immediately_after_unlock_key),
                value
            )
        }

    var autoClearMemory: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_auto_clear_memory_key),
            context.resources.getBoolean(R.bool.pref_auto_clear_memory_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_auto_clear_memory_key),
                value
            )
        }

    var animatedFileDay: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_animated_file_day_key),
            context.resources.getBoolean(R.bool.pref_animated_file_day_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_animated_file_day_key),
                value
            )
        }

    var animatedFileNight: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_animated_file_night_key),
            context.resources.getBoolean(R.bool.pref_animated_file_night_default)
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_animated_file_night_key),
                value
            )
        }

    fun getWallpaperColorsDay(): WallpaperColors? {
        val primary =
            pref.getString(context.getString(R.string.pref_wallpaper_colors_primary_day_key), null)
                ?.toIntOrNull()
                ?: return null
        val secondary = pref.getString(
            context.getString(R.string.pref_wallpaper_colors_secondary_day_key),
            null
        )?.toIntOrNull()
        val tertiary =
            pref.getString(context.getString(R.string.pref_wallpaper_colors_tertiary_day_key), null)
                ?.toIntOrNull()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val supportsDarkText: Boolean = pref.getString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_text_day_key),
                null
            ).toBoolean()
            val supportsDarkTheme: Boolean = pref.getString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_theme_day_key),
                null
            ).toBoolean()
            var colorHints = 0
            if (supportsDarkText) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_TEXT
            }
            if (supportsDarkTheme) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_THEME
            }
            WallpaperColors(
                Color.valueOf(primary),
                secondary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                tertiary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                colorHints
            )
        } else {
            WallpaperColors(
                Color.valueOf(primary),
                secondary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                tertiary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) })
        }
    }

    fun setWallpaperColorsDay(wColors: WallpaperColors?) {
        pref.edit {
            putString(
                context.getString(R.string.pref_wallpaper_colors_primary_day_key),
                wColors?.primaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_secondary_day_key),
                wColors?.secondaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_tertiary_day_key),
                wColors?.tertiaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_text_day_key),
                wColors?.supportsDarkText.toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_theme_day_key),
                wColors?.supportsDarkTheme.toString()
            )
        }
    }

    fun getWallpaperColorsNight(): WallpaperColors? {
        val primary =
            pref.getString(
                context.getString(R.string.pref_wallpaper_colors_primary_night_key),
                null
            )
                ?.toIntOrNull()
                ?: return null
        val secondary = pref.getString(
            context.getString(R.string.pref_wallpaper_colors_secondary_night_key),
            null
        )?.toIntOrNull()
        val tertiary =
            pref.getString(
                context.getString(R.string.pref_wallpaper_colors_tertiary_night_key),
                null
            )
                ?.toIntOrNull()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val supportsDarkText: Boolean = pref.getString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_text_night_key),
                null
            ).toBoolean()
            val supportsDarkTheme: Boolean = pref.getString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_theme_night_key),
                null
            ).toBoolean()
            var colorHints = 0
            if (supportsDarkText) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_TEXT
            }
            if (supportsDarkTheme) {
                colorHints = colorHints or WallpaperColors.HINT_SUPPORTS_DARK_THEME
            }
            WallpaperColors(
                Color.valueOf(primary),
                secondary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                tertiary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                colorHints
            )
        } else {
            WallpaperColors(
                Color.valueOf(primary),
                secondary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) },
                tertiary?.takeUnless { it == Color.TRANSPARENT }?.let { Color.valueOf(it) }
            )
        }
    }

    fun setWallpaperColorsNight(wColors: WallpaperColors?) {
        pref.edit {
            putString(
                context.getString(R.string.pref_wallpaper_colors_primary_night_key),
                wColors?.primaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_secondary_night_key),
                wColors?.secondaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_tertiary_night_key),
                wColors?.tertiaryColor?.toArgb().toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_text_night_key),
                wColors?.supportsDarkText.toString()
            )
            putString(
                context.getString(R.string.pref_wallpaper_colors_hint_dark_theme_night_key),
                wColors?.supportsDarkTheme.toString()
            )
        }
    }

    var customWallpaperColorsDay: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_wallpaper_colors_custom_day_key),
            false
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_wallpaper_colors_custom_day_key),
                value
            )
        }

    var customWallpaperColorsNight: Boolean
        get() = pref.getBoolean(
            context.getString(R.string.pref_wallpaper_colors_custom_night_key),
            false
        )
        set(value) = pref.edit {
            putBoolean(
                context.getString(R.string.pref_wallpaper_colors_custom_night_key),
                value
            )
        }

    var luxThreshold: Int
        get() = pref.getString(
            context.getString(R.string.pref_lux_threshold_key),
            context.getString(R.string.pref_lux_threshold_default)
        )?.toIntOrNull()?.takeIf { it > 0 } ?: -1
        set(value) = pref.edit {
            putString(
                context.getString(R.string.pref_lux_threshold_key),
                value.toString()
            )
        }

    /** Value 0.0 to 2.0, default 1.0 */
    var saturationDay: Float
        get() = (pref.getString(context.getString(R.string.pref_saturation_day_key), "1.0")
            ?.toFloatOrNull() ?: 1.0f).coerceIn(0f, 2f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_saturation_day_key), value.coerceIn(0f, 2f).toString())
        }

    /** Value 0.0 to 2.0, default 1.0 */
    var saturationNight: Float
        get() = (pref.getString(context.getString(R.string.pref_saturation_night_key), "1.0")
            ?.toFloatOrNull() ?: 1.0f).coerceIn(0f, 2f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_saturation_night_key), value.coerceIn(0f, 2f).toString())
        }

    /** Value -1.0 (cool) to 1.0 (warm eye-care), default 0.0 */
    var warmthDay: Float
        get() = (pref.getString(context.getString(R.string.pref_warmth_day_key), "0.0")
            ?.toFloatOrNull() ?: 0.0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_warmth_day_key), value.coerceIn(-1f, 1f).toString())
        }

    /** Value -1.0 (cool) to 1.0 (warm eye-care), default 0.0 */
    var warmthNight: Float
        get() = (pref.getString(context.getString(R.string.pref_warmth_night_key), "0.0")
            ?.toFloatOrNull() ?: 0.0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_warmth_night_key), value.coerceIn(-1f, 1f).toString())
        }

    /** Interactive framing offset X (-1.0 to 1.0) */
    var cropOffsetXDay: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_offset_x_day_key), "0.0")
            ?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_offset_x_day_key), value.coerceIn(-1f, 1f).toString())
        }

    var cropOffsetYDay: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_offset_y_day_key), "0.0")
            ?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_offset_y_day_key), value.coerceIn(-1f, 1f).toString())
        }

    var cropScaleDay: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_scale_day_key), "1.0")
            ?.toFloatOrNull() ?: 1f).coerceIn(1f, 3f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_scale_day_key), value.coerceIn(1f, 3f).toString())
        }

    var cropOffsetXNight: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_offset_x_night_key), "0.0")
            ?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_offset_x_night_key), value.coerceIn(-1f, 1f).toString())
        }

    var cropOffsetYNight: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_offset_y_night_key), "0.0")
            ?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_offset_y_night_key), value.coerceIn(-1f, 1f).toString())
        }

    var cropScaleNight: Float
        get() = (pref.getString(context.getString(R.string.pref_crop_scale_night_key), "1.0")
            ?.toFloatOrNull() ?: 1f).coerceIn(1f, 3f)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_crop_scale_night_key), value.coerceIn(1f, 3f).toString())
        }

    var animatedFileDawn: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_animated_file_dawn_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_animated_file_dawn_key), value)
        }

    var animatedFileSunset: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_animated_file_sunset_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_animated_file_sunset_key), value)
        }

    var manualOverrideMode: ManualOverrideMode
        get() = ManualOverrideMode.valueOfOrFirst(
            pref.getString(context.getString(R.string.pref_manual_override_mode_key), ManualOverrideMode.AUTO.name)
        )
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_manual_override_mode_key), value.name)
        }

    var powerSaveNightMode: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_power_save_night_mode_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_power_save_night_mode_key), value)
        }

    var solarCityId: String
        get() = pref.getString(context.getString(R.string.pref_solar_city_id_key), "beijing") ?: "beijing"
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_solar_city_id_key), value)
        }

    var solarLatitude: Double
        get() = (pref.getString(context.getString(R.string.pref_solar_latitude_key), "39.9042")
            ?.toDoubleOrNull() ?: 39.9042).coerceIn(-89.9, 89.9)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_solar_latitude_key), value.coerceIn(-89.9, 89.9).toString())
        }

    var solarLongitude: Double
        get() = (pref.getString(context.getString(R.string.pref_solar_longitude_key), "116.4074")
            ?.toDoubleOrNull() ?: 116.4074).coerceIn(-180.0, 180.0)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_solar_longitude_key), value.coerceIn(-180.0, 180.0).toString())
        }

    var fourSlotUseSolar: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_four_slot_use_solar_key), true)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_four_slot_use_solar_key), value)
        }

    var fourSlotDawnStart: String
        get() = pref.getString(context.getString(R.string.pref_four_slot_dawn_start_key), "05:30") ?: "05:30"
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_four_slot_dawn_start_key), value)
        }

    var fourSlotDayStart: String
        get() = pref.getString(context.getString(R.string.pref_four_slot_day_start_key), "08:00") ?: "08:00"
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_four_slot_day_start_key), value)
        }

    var fourSlotSunsetStart: String
        get() = pref.getString(context.getString(R.string.pref_four_slot_sunset_start_key), "17:30") ?: "17:30"
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_four_slot_sunset_start_key), value)
        }

    var fourSlotNightStart: String
        get() = pref.getString(context.getString(R.string.pref_four_slot_night_start_key), "20:00") ?: "20:00"
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_four_slot_night_start_key), value)
        }

    var slideshowEnabled: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_slideshow_enabled_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_slideshow_enabled_key), value)
        }

    /** 0 = rotate on every unlock; >0 = interval in minutes */
    var slideshowIntervalMinutes: Int
        get() = pref.getString(context.getString(R.string.pref_slideshow_interval_minutes_key), "0")
            ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_slideshow_interval_minutes_key), value.coerceAtLeast(0).toString())
        }

    var slideshowRandomOrder: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_slideshow_random_order_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_slideshow_random_order_key), value)
        }

    var unlockAnimationStyle: UnlockAnimationStyle
        get() = UnlockAnimationStyle.valueOfOrFirst(
            pref.getString(context.getString(R.string.pref_unlock_animation_style_key), UnlockAnimationStyle.CROSSFADE.name)
        )
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_unlock_animation_style_key), value.name)
        }

    var unlockAnimationDurationMs: Int
        get() = (pref.getString(context.getString(R.string.pref_unlock_animation_duration_ms_key), "280")
            ?.toIntOrNull() ?: 280).coerceIn(150, 600)
        set(value) = pref.edit {
            putString(context.getString(R.string.pref_unlock_animation_duration_ms_key), value.coerceIn(150, 600).toString())
        }

    var keepLockScreenInMemory: Boolean
        get() = pref.getBoolean(context.getString(R.string.pref_keep_lock_screen_in_memory_key), false)
        set(value) = pref.edit {
            putBoolean(context.getString(R.string.pref_keep_lock_screen_in_memory_key), value)
        }

    fun exportToJson(): JSONObject {
        val root = JSONObject()
        for ((k, v) in pref.all) {
            if (v == null) continue
            val entry = JSONObject()
            when (v) {
                is Boolean -> {
                    entry.put("t", "b")
                    entry.put("v", v)
                }
                is Int -> {
                    entry.put("t", "i")
                    entry.put("v", v)
                }
                is Long -> {
                    entry.put("t", "l")
                    entry.put("v", v)
                }
                is Float -> {
                    entry.put("t", "f")
                    entry.put("v", v.toDouble())
                }
                is String -> {
                    entry.put("t", "s")
                    entry.put("v", v)
                }
                else -> continue
            }
            root.put(k, entry)
        }
        return root
    }

    fun importFromJson(root: JSONObject, clearExisting: Boolean = true) {
        pref.edit(commit = true) {
            if (clearExisting) {
                clear()
            }
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = root.optJSONObject(key) ?: continue
                when (entry.optString("t")) {
                    "b" -> putBoolean(key, entry.optBoolean("v"))
                    "i" -> putInt(key, entry.optInt("v"))
                    "l" -> putLong(key, entry.optLong("v"))
                    "f" -> putFloat(key, entry.optDouble("v").toFloat())
                    "s" -> putString(key, entry.optString("v"))
                }
            }
        }
    }

    override fun toString(): String {
        return super.toString() + "[${context.getString(prefFile)}]"
    }
}