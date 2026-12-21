/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
    Copyright © 2021 cuzi@openmail.cc
    Haoke Community Optimization (Style B Editorial Minimal) Copyright © 2026 Haoke Tools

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

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import com.github.cvzi.darkmodewallpaper.DarkWallpaperService
import com.github.cvzi.darkmodewallpaper.OnSeekBarProgress
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.UnlockAnimationStyle

/**
 * Separate settings for lock screen wallpaper
 */
open class LockScreenActivity : MainActivity() {
    init {
        isLockScreenActivity = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding.buttonHeaderBack.isVisible = true
        binding.textViewPageTitle.setText(R.string.button_lock_screen_settings)
        binding.buttonHeaderProfiles.isVisible = false
        binding.buttonMoreSettings.isVisible = false

        binding.switchSeparateLockScreen.setOnCheckedChangeListener { _, isChecked ->
            preferencesGlobal.separateLockScreen = isChecked
            DarkWallpaperService.lockScreenSettingsChanged()
        }

        binding.switchAnimateFromLockScreen.setOnCheckedChangeListener { _, isChecked ->
            preferencesGlobal.animateFromLockScreen = isChecked
        }

        ArrayAdapter.createFromResource(
            this,
            R.array.unlock_animation_style_values,
            R.layout.item_spinner_editorial
        ).also { adapter ->
            adapter.setDropDownViewResource(R.layout.item_spinner_editorial_dropdown)
            binding.spinnerUnlockAnimStyle.adapter = adapter
            binding.spinnerUnlockAnimStyle.setSelection(preferencesGlobal.unlockAnimationStyle.ordinal)
            binding.spinnerUnlockAnimStyle.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                    val style = UnlockAnimationStyle.entries.getOrElse(pos) { UnlockAnimationStyle.CROSSFADE }
                    preferencesGlobal.unlockAnimationStyle = style
                }

                override fun onNothingSelected(parent: AdapterView<*>) {}
            }
        }

        binding.seekBarUnlockDuration.max = 450 // 150..600 ms
        binding.seekBarUnlockDuration.setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
            val durationMs = 150 + progress
            preferencesGlobal.unlockAnimationDurationMs = durationMs
            binding.textUnlockDurationLabel.text = getString(R.string.unlock_anim_duration_value, durationMs)
        })

        binding.switchKeepLockInMemory.setOnCheckedChangeListener { _, isChecked ->
            preferencesGlobal.keepLockScreenInMemory = isChecked
            DarkWallpaperService.setKeepLockScreenInMemory(isChecked)
        }
    }

    override fun onResume() {
        super.onResume()

        binding.apply {
            buttonLockScreenSettings.isVisible = false
            dividerQuickLinksVertical.isVisible = false
            buttonApplyWallpaper.isVisible = false
            spaceBottomBarGap.isVisible = false

            textViewLockScreenDescription.isVisible = true
            cardViewLockScreenSwitch.isVisible = true
            imageViewLockSymbolDay.isVisible = true
            imageViewLockSymbolNight.isVisible = true
            tableRowSwitchZoom.isVisible = false

            switchAnimateFromLockScreen.isChecked = preferencesGlobal.animateFromLockScreen
            switchSeparateLockScreen.isChecked = preferencesGlobal.separateLockScreen
            spinnerUnlockAnimStyle.setSelection(preferencesGlobal.unlockAnimationStyle.ordinal)
            val dur = preferencesGlobal.unlockAnimationDurationMs
            seekBarUnlockDuration.progress = (dur - 150).coerceIn(0, 450)
            textUnlockDurationLabel.text = getString(R.string.unlock_anim_duration_value, dur)
            switchKeepLockInMemory.isChecked = preferencesGlobal.keepLockScreenInMemory
        }
    }
}
