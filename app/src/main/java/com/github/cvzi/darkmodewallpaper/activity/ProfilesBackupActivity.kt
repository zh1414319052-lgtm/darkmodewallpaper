/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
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
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.github.cvzi.darkmodewallpaper.AppLanguageHelper
import com.github.cvzi.darkmodewallpaper.ProfileManager
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.WallpaperProfile
import com.github.cvzi.darkmodewallpaper.applyEditorialSystemBars
import com.github.cvzi.darkmodewallpaper.applyStatusBarSpacerHeight
import com.github.cvzi.darkmodewallpaper.applySystemBarsPadding
import com.github.cvzi.darkmodewallpaper.attachEditorialPressFeedback
import com.github.cvzi.darkmodewallpaper.databinding.ActivityProfilesBackupBinding
import com.github.cvzi.darkmodewallpaper.databinding.ItemProfileBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/**
 * Named Wallpaper Profiles & Local SAF ZIP Backup/Restore screen (Style B Editorial Minimal).
 */
class ProfilesBackupActivity : AppCompatActivity() {
    private lateinit var binding: ActivityProfilesBackupBinding
    private lateinit var profileManager: ProfileManager
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var exportZipLauncher: ActivityResultLauncher<String>
    private lateinit var importZipLauncher: ActivityResultLauncher<Array<String>>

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

        binding = ActivityProfilesBackupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.statusBarSpacer.applyStatusBarSpacerHeight()
        binding.scrollViewProfiles.applySystemBarsPadding(applyTop = false, applyBottom = true)

        binding.buttonBackProfiles.setOnClickListener { finish() }
        binding.buttonSaveProfile.attachEditorialPressFeedback()
        binding.buttonExportBackup.attachEditorialPressFeedback()
        binding.buttonImportBackup.attachEditorialPressFeedback()

        profileManager = ProfileManager(this)

        exportZipLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) performExportZip(uri)
        }

        importZipLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) confirmAndImportZip(uri)
        }

        binding.buttonSaveProfile.setOnClickListener {
            val name = binding.editTextProfileName.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                Toast.makeText(this, R.string.profile_name_empty, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            setBusy(true)
            ioExecutor.execute {
                val created = profileManager.saveCurrentAsProfile(name)
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    setBusy(false)
                    if (created != null) {
                        binding.editTextProfileName.setText("")
                        Toast.makeText(this, getString(R.string.profile_saved, created.name), Toast.LENGTH_SHORT).show()
                        refreshProfiles()
                    } else {
                        Toast.makeText(this, R.string.profile_save_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        binding.buttonExportBackup.setOnClickListener {
            exportZipLauncher.launch("darkmodewallpaper_backup.zip")
        }

        binding.buttonImportBackup.setOnClickListener {
            importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }

        refreshProfiles()
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun setBusy(busy: Boolean) {
        binding.progressProfiles.isVisible = busy
        binding.buttonSaveProfile.isEnabled = !busy
        binding.buttonExportBackup.isEnabled = !busy
        binding.buttonImportBackup.isEnabled = !busy
    }

    private fun refreshProfiles() {
        ioExecutor.execute {
            val list = profileManager.listProfiles()
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                renderProfiles(list)
            }
        }
    }

    private fun renderProfiles(list: List<WallpaperProfile>) {
        binding.containerProfiles.removeAllViews()
        binding.textProfilesEmpty.isVisible = list.isEmpty()
        val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        for (profile in list) {
            val itemBinding = ItemProfileBinding.inflate(layoutInflater, binding.containerProfiles, false)
            itemBinding.textProfileName.text = profile.name
            itemBinding.textProfileMeta.text = getString(
                R.string.profile_item_meta,
                profile.imageCount,
                df.format(Date(profile.createdAtMs))
            )
            itemBinding.buttonApplyProfile.setOnClickListener {
                setBusy(true)
                ioExecutor.execute {
                    val ok = profileManager.applyProfile(profile.id)
                    runOnUiThread {
                        if (isDestroyed || isFinishing) return@runOnUiThread
                        setBusy(false)
                        Toast.makeText(
                            this,
                            if (ok) getString(R.string.profile_applied, profile.name) else getString(R.string.profile_apply_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            itemBinding.buttonDeleteProfile.setOnClickListener {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.profile_delete_confirm_title)
                    .setMessage(getString(R.string.profile_delete_confirm_message, profile.name))
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        ioExecutor.execute {
                            profileManager.deleteProfile(profile.id)
                            runOnUiThread {
                                if (!isDestroyed && !isFinishing) refreshProfiles()
                            }
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            binding.containerProfiles.addView(itemBinding.root)
        }
    }

    private fun performExportZip(uri: Uri) {
        setBusy(true)
        ioExecutor.execute {
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    profileManager.exportBackupZip(out)
                } ?: false
            } catch (_: Exception) {
                false
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                setBusy(false)
                Toast.makeText(
                    this,
                    if (ok) R.string.backup_export_success else R.string.backup_export_failed,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun confirmAndImportZip(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.backup_import_confirm_title)
            .setMessage(R.string.backup_import_confirm_message)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                setBusy(true)
                ioExecutor.execute {
                    val result = try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            profileManager.importBackupZip(input)
                        }
                    } catch (_: Exception) {
                        null
                    }
                    runOnUiThread {
                        if (isDestroyed || isFinishing) return@runOnUiThread
                        setBusy(false)
                        if (result?.success == true) {
                            Toast.makeText(
                                this,
                                getString(R.string.backup_import_success, result.importedFiles),
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(this, R.string.backup_import_failed, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
