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

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import com.github.cvzi.darkmodewallpaper.AppLanguageHelper
import com.github.cvzi.darkmodewallpaper.BuildConfig
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.applyEditorialSystemBars
import com.github.cvzi.darkmodewallpaper.applyStatusBarSpacerHeight
import com.github.cvzi.darkmodewallpaper.applySystemBarsPadding
import com.github.cvzi.darkmodewallpaper.attachEditorialPressFeedback
import com.github.cvzi.darkmodewallpaper.databinding.ActivityAboutBinding
import com.github.cvzi.darkmodewallpaper.openExternalUrl
import com.github.cvzi.darkmodewallpaper.safeDismiss
import com.github.cvzi.darkmodewallpaper.setHtmlText
import com.github.cvzi.darkmodewallpaper.updates.HaokeUpdateChecker
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AboutActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAboutBinding

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let { AppLanguageHelper.wrap(it) })
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onConfigurationChanged(newConfig)
        applyEditorialSystemBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onCreate(savedInstanceState)
        applyEditorialSystemBars()

        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.statusBarSpacer.applyStatusBarSpacerHeight()
        binding.scrollViewAbout.applySystemBarsPadding(applyTop = false, applyBottom = true)

        binding.buttonBackAbout.setOnClickListener { finish() }
        binding.buttonHaokeTools.attachEditorialPressFeedback()
        binding.buttonAboutUpdates.attachEditorialPressFeedback()
        binding.buttonAboutOpenSourceLicenses.attachEditorialPressFeedback()

        setHtmlText(binding.textViewHaokeSourceRepo, R.string.about_haoke_source_repo)
        setHtmlText(binding.textViewAboutLicense, R.string.about_license)

        binding.buttonHaokeTools.setOnClickListener {
            openExternalUrl(getString(R.string.haoke_website_url))
        }

        binding.buttonAboutUpdates.setOnClickListener {
            HaokeUpdateChecker.checkManually(this) { checking ->
                binding.buttonAboutUpdates.isEnabled = !checking
            }
        }

        binding.buttonAboutOpenSourceLicenses.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.about_open_source_licenses))
                .setView(WebView(this).apply {
                    loadUrl("file:///android_asset/open_source_licenses.html")
                })
                .setPositiveButton(android.R.string.ok) { dialog, _ ->
                    dialog.safeDismiss()
                }
                .show()
        }

        setHtmlText(
            binding.textViewAppVersion,
            R.string.about_version,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
            BuildConfig.BUILD_TYPE
        )

        setHtmlText(binding.textViewIssues, R.string.about_issues)
        setHtmlText(binding.textViewTranslate, R.string.about_translate)
        setHtmlText(binding.textViewDonate, R.string.donate_html)
    }

    override fun onPause() {
        super.onPause()
        HaokeUpdateChecker.cancelForegroundWork()
    }
}
