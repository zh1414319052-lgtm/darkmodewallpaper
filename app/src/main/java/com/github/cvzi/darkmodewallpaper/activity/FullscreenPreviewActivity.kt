/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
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
package com.github.cvzi.darkmodewallpaper.activity

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.github.cvzi.darkmodewallpaper.AppLanguageHelper
import com.github.cvzi.darkmodewallpaper.NightModeTrigger
import com.github.cvzi.darkmodewallpaper.Preferences
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.StaticDayAndNightProvider
import com.github.cvzi.darkmodewallpaper.TimeSlot
import com.github.cvzi.darkmodewallpaper.applySystemBarsPadding
import com.github.cvzi.darkmodewallpaper.databinding.ActivityFullscreenPreviewBinding
import com.github.cvzi.darkmodewallpaper.disableFullScreen
import com.github.cvzi.darkmodewallpaper.enableFullScreen
import com.github.cvzi.darkmodewallpaper.getScreenSize
import com.github.cvzi.darkmodewallpaper.supportsDarkText

/**
 * In-app fullscreen Day/Night (and optional Dawn/Sunset) comparison preview with simulated
 * status bar, lock-screen clock, and desktop icon labels reflecting dark-text contrast.
 */
class FullscreenPreviewActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_INITIAL_LOCK_SCREEN = "initial_lock_screen"
    }

    private lateinit var binding: ActivityFullscreenPreviewBinding
    private lateinit var preferencesGlobal: Preferences
    private lateinit var imageProvider: StaticDayAndNightProvider

    private var currentSlot: TimeSlot = TimeSlot.DAY
    private var previewLockScreen: Boolean = false
    private var controlsVisible: Boolean = true

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let { AppLanguageHelper.wrap(it) })
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onConfigurationChanged(newConfig)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onCreate(savedInstanceState)

        binding = ActivityFullscreenPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        enableFullScreen()

        preferencesGlobal = Preferences(this, R.string.pref_file)
        imageProvider = StaticDayAndNightProvider(this)
        previewLockScreen = intent.getBooleanExtra(EXTRA_INITIAL_LOCK_SCREEN, false)

        val screen = getScreenSize()
        binding.fullscreenPreviewView.cornerRadiusDp = 0f
        binding.fullscreenPreviewView.scaledScreenWidth = screen.x
        binding.fullscreenPreviewView.scaledScreenHeight = screen.y

        binding.topSimulatedBar.applySystemBarsPadding(applyBottom = false)
        binding.bottomPreviewControls.applySystemBarsPadding(applyTop = false)

        val isFourSlot = preferencesGlobal.nightModeTrigger == NightModeTrigger.FOUR_SLOT
        binding.buttonSlotDawn.isVisible = isFourSlot
        binding.buttonSlotSunset.isVisible = isFourSlot

        binding.fullscreenPreviewView.setOnClickListener {
            controlsVisible = !controlsVisible
            binding.bottomPreviewControls.animate()
                .alpha(if (controlsVisible) 1f else 0f)
                .setDuration(180L)
                .withStartAction {
                    if (controlsVisible) binding.bottomPreviewControls.isVisible = true
                }
                .withEndAction {
                    if (!controlsVisible) binding.bottomPreviewControls.isVisible = false
                }
                .start()
        }

        binding.buttonSlotDawn.setOnClickListener { switchSlot(TimeSlot.DAWN) }
        binding.buttonSlotDay.setOnClickListener { switchSlot(TimeSlot.DAY) }
        binding.buttonSlotSunset.setOnClickListener { switchSlot(TimeSlot.SUNSET) }
        binding.buttonSlotNight.setOnClickListener { switchSlot(TimeSlot.NIGHT) }

        binding.buttonToggleScreen.setOnClickListener {
            previewLockScreen = !previewLockScreen
            renderCurrentState()
        }

        binding.buttonClosePreview.setOnClickListener {
            finish()
        }

        renderCurrentState()
    }

    override fun onDestroy() {
        disableFullScreen()
        super.onDestroy()
    }

    private fun switchSlot(slot: TimeSlot) {
        if (currentSlot == slot) return
        currentSlot = slot
        binding.fullscreenPreviewView.animate()
            .alpha(0.75f)
            .setDuration(90L)
            .withEndAction {
                renderCurrentState()
                binding.fullscreenPreviewView.animate().alpha(1f).setDuration(140L).start()
            }
            .start()
    }

    private fun renderCurrentState() {
        val effectiveLock = previewLockScreen && preferencesGlobal.separateLockScreen
        imageProvider.get(currentSlot, effectiveLock) { img ->
            binding.fullscreenPreviewView.apply {
                color = img.color
                brightness = img.brightness
                contrast = img.contrast
                saturation = img.saturation
                warmth = img.warmth
                blur = img.blur
                cropOffsetX = img.cropOffsetX
                cropOffsetY = img.cropOffsetY
                cropScale = img.cropScale
                file = img.imageFile
            }

            // Decide simulated system text color from custom dark-text hint or day/night heuristic
            val darkText = img.customWallpaperColors?.supportsDarkText ?: (currentSlot == TimeSlot.DAY && img.brightness >= -20f)
            val fgColor = if (darkText) Color.parseColor("#181A1F") else Color.WHITE
            val shadowColor = if (darkText) Color.argb(60, 255, 255, 255) else Color.argb(140, 0, 0, 0)

            binding.textSimTime.setTextColor(fgColor)
            binding.textSimStatus.setTextColor(fgColor)
            binding.textSimLockClock.setTextColor(fgColor)
            binding.textSimLockDate.setTextColor(fgColor)
            binding.textSimLockClock.setShadowLayer(4f, 0f, 2f, shadowColor)

            listOf(binding.labelSimApp1, binding.labelSimApp2, binding.labelSimApp3, binding.labelSimApp4).forEach { tv ->
                tv.setTextColor(fgColor)
                tv.setShadowLayer(4f, 0f, 1.5f, shadowColor)
            }

            binding.layoutSimLockOverlay.visibility = if (previewLockScreen) View.VISIBLE else View.GONE
            binding.layoutSimHomeIcons.visibility = if (previewLockScreen) View.GONE else View.VISIBLE

            binding.buttonToggleScreen.setText(
                if (previewLockScreen) R.string.wallpaper_file_chooser_lock_screen else R.string.wallpaper_file_chooser_home_screen
            )

            binding.textPreviewBadge.text = buildString {
                append(
                    when (currentSlot) {
                        TimeSlot.DAWN -> getString(R.string.slot_dawn)
                        TimeSlot.DAY -> getString(R.string.heading_day_time_settings)
                        TimeSlot.SUNSET -> getString(R.string.slot_sunset)
                        TimeSlot.NIGHT -> getString(R.string.heading_night_time_settings)
                    }
                )
                append(" · ")
                append(
                    if (previewLockScreen) getString(R.string.wallpaper_file_chooser_lock_screen)
                    else getString(R.string.wallpaper_file_chooser_home_screen)
                )
            }

            // Highlight active slot button
            updateSlotButtonAlpha(binding.buttonSlotDawn, currentSlot == TimeSlot.DAWN)
            updateSlotButtonAlpha(binding.buttonSlotDay, currentSlot == TimeSlot.DAY)
            updateSlotButtonAlpha(binding.buttonSlotSunset, currentSlot == TimeSlot.SUNSET)
            updateSlotButtonAlpha(binding.buttonSlotNight, currentSlot == TimeSlot.NIGHT)
        }
    }

    private fun updateSlotButtonAlpha(view: View, selected: Boolean) {
        view.alpha = if (selected) 1.0f else 0.6f
    }
}
