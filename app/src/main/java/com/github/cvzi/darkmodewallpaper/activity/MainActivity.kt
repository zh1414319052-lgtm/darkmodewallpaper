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

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.annotation.SuppressLint
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.DragEvent
import android.view.DragEvent.ACTION_DROP
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.github.cvzi.darkmodewallpaper.AppLanguageHelper
import com.github.cvzi.darkmodewallpaper.DAY
import com.github.cvzi.darkmodewallpaper.DarkWallpaperService
import com.github.cvzi.darkmodewallpaper.DayOrNight
import com.github.cvzi.darkmodewallpaper.ManualOverrideMode
import com.github.cvzi.darkmodewallpaper.NIGHT
import com.github.cvzi.darkmodewallpaper.NightModeTrigger
import com.github.cvzi.darkmodewallpaper.NightVisualPreset
import com.github.cvzi.darkmodewallpaper.NightVisualPresets
import com.github.cvzi.darkmodewallpaper.OnSeekBarProgress
import com.github.cvzi.darkmodewallpaper.Preferences
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.ScrollingMode
import com.github.cvzi.darkmodewallpaper.SlideshowManager
import com.github.cvzi.darkmodewallpaper.SolarCalculator
import com.github.cvzi.darkmodewallpaper.StaticDayAndNightProvider
import com.github.cvzi.darkmodewallpaper.StoreFileResult
import com.github.cvzi.darkmodewallpaper.TimeSlot
import com.github.cvzi.darkmodewallpaper.applyEditorialSystemBars
import com.github.cvzi.darkmodewallpaper.applyLiveWallpaper
import com.github.cvzi.darkmodewallpaper.applyStatusBarSpacerHeight
import com.github.cvzi.darkmodewallpaper.applySystemBarsPadding
import com.github.cvzi.darkmodewallpaper.attachEditorialPressFeedback
import com.github.cvzi.darkmodewallpaper.colorChooserDialog
import com.github.cvzi.darkmodewallpaper.createTimePicker
import com.github.cvzi.darkmodewallpaper.databinding.ActivityMainBinding
import com.github.cvzi.darkmodewallpaper.databinding.DialogAdvancedBinding
import com.github.cvzi.darkmodewallpaper.databinding.LayoutAdvancedBinding
import com.github.cvzi.darkmodewallpaper.getScreenSize
import com.github.cvzi.darkmodewallpaper.imageChooserIntent
import com.github.cvzi.darkmodewallpaper.imagePickIntent
import com.github.cvzi.darkmodewallpaper.openExternalUrl
import com.github.cvzi.darkmodewallpaper.safeDismiss
import com.github.cvzi.darkmodewallpaper.storeFile
import com.github.cvzi.darkmodewallpaper.toPrettyString
import com.github.cvzi.darkmodewallpaper.toSizeString
import com.github.cvzi.darkmodewallpaper.updates.HaokeUpdateChecker
import com.github.cvzi.darkmodewallpaper.view.PreviewView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.exp
import kotlin.math.log
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Wallpaper studio & settings (Style B — Daylight Editorial Minimal)
 */
open class MainActivity : AppCompatActivity() {
    companion object {
        private const val TAG = "MainActivity"
        private val SLIDESHOW_INTERVAL_MINUTES = intArrayOf(0, 15, 60, 360, 1440)
        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        var originalDesiredWidth = -1
        var originalDesiredHeight = -1
        private var hasPromptedInitialImport = false
    }

    protected lateinit var preferencesGlobal: Preferences
    protected var isLockScreenActivity = false
    protected lateinit var imageProvider: StaticDayAndNightProvider
    private lateinit var slideshowManager: SlideshowManager
    private var pendingSlideshowDayOrNight: DayOrNight = DAY
    private var isSyncingUi = false

    protected lateinit var binding: ActivityMainBinding
    private lateinit var previewViewDay: PreviewView
    private lateinit var previewViewNight: PreviewView

    private var isPaused = false
    private var activeAdvancedDayOrNight: DayOrNight? = null
    private var activeAdvancedBinding: LayoutAdvancedBinding? = null
    private var previewScale = 1f

    private lateinit var startForPickDayHomeScreenFile: ActivityResultLauncher<Intent>
    private lateinit var startForPickNightHomeScreenFile: ActivityResultLauncher<Intent>
    private lateinit var startForPickDayLockScreenFile: ActivityResultLauncher<Intent>
    private lateinit var startForPickNightLockScreenFile: ActivityResultLauncher<Intent>
    private lateinit var startForPickDawnFile: ActivityResultLauncher<Intent>
    private lateinit var startForPickSunsetFile: ActivityResultLauncher<Intent>
    private lateinit var startForSlideshowMultiImages: ActivityResultLauncher<Array<String>>
    private lateinit var startForSlideshowFolder: ActivityResultLauncher<Uri?>
    private lateinit var startForStoragePermission: ActivityResultLauncher<String>

    private var importFileThread: Thread? = null

    private lateinit var advancedLayoutBackPressedCallback: OnBackPressedCallback
    protected val mainHandler = Handler(Looper.getMainLooper())
    protected val hideRootRunnable = Runnable {
        if (isPaused && !isDestroyed && !isFinishing) {
            binding.layoutRoot.visibility = View.INVISIBLE
        }
    }
    private val statusUpdateRunnable = Runnable {
        updateStatusValues()
    }

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let { AppLanguageHelper.wrap(it) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onCreate(savedInstanceState)
        applyEditorialSystemBars()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.statusBarSpacer.applyStatusBarSpacerHeight()
        binding.bottomActionBar.applySystemBarsPadding(applyTop = false, applyBottom = true)

        // Try moving preferences to device protected storage
        Preferences.movePreferencesToDeviceProtectedStorage(this, getString(R.string.pref_file))
        Preferences.movePreferencesToDeviceProtectedStorage(
            this,
            getString(R.string.pref_file_lock_screen)
        )
        StaticDayAndNightProvider(this).moveFilesToDeviceProtectedStorage()

        imageProvider = StaticDayAndNightProvider(this)
        slideshowManager = SlideshowManager(this)

        startForPickDayHomeScreenFile = registerForActivityResult(
            dayOrNight = DAY, isLockScreen = false
        )
        startForPickNightHomeScreenFile = registerForActivityResult(
            dayOrNight = NIGHT, isLockScreen = false
        )
        startForPickDayLockScreenFile = registerForActivityResult(
            dayOrNight = DAY, isLockScreen = true
        )
        startForPickNightLockScreenFile = registerForActivityResult(
            dayOrNight = NIGHT, isLockScreen = true
        )
        startForPickDawnFile = registerForExtraSlotResult(TimeSlot.DAWN)
        startForPickSunsetFile = registerForExtraSlotResult(TimeSlot.SUNSET)
        startForSlideshowMultiImages = registerForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNotEmpty()) {
                importSlideshowUris(uris, pendingSlideshowDayOrNight)
            }
        }
        startForSlideshowFolder = registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { treeUri ->
            if (treeUri != null) {
                importSlideshowFolder(treeUri, pendingSlideshowDayOrNight)
            }
        }
        startForStoragePermission = registerForActivityResult(
            RequestPermission()
        ) { isGranted: Boolean ->
            if (isGranted) {
                askImportWhichWallpaper()
            } else {
                Toast.makeText(
                    this, R.string.wallpaper_import_permission_missing, Toast.LENGTH_LONG
                ).show()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    showWallpaperExportHint()
                }
            }
        }

        preferencesGlobal = Preferences(this, R.string.pref_file)

        val wallpaperManager = WallpaperManager.getInstance(this)
        originalDesiredWidth = wallpaperManager.desiredMinimumWidth
        originalDesiredHeight = wallpaperManager.desiredMinimumHeight

        previewViewDay = binding.viewColorDay
        previewViewNight = binding.viewColorNight

        makeCardViewReceiveDragAndDrop(
            binding.cardViewDay, dayOrNight = DAY, isLockScreen = isLockScreenActivity
        )
        makeCardViewReceiveDragAndDrop(
            binding.cardViewNight, dayOrNight = NIGHT, isLockScreen = isLockScreenActivity
        )

        configureCardPreviewMetrics(previewViewDay)
        configureCardPreviewMetrics(previewViewNight)

        // Tactile press feedback (M-03) on primary buttons and pills
        listOf(
            binding.buttonFullscreenPreview,
            binding.buttonApplyWallpaper,
            binding.buttonSelectFileDay,
            binding.buttonNightPresets,
            binding.buttonSelectFileNight,
            binding.buttonSlideshowNextNow
        ).forEach { it.attachEditorialPressFeedback() }

        // Header navigation & icon buttons
        binding.buttonHeaderBack.setOnClickListener { finish() }
        binding.buttonHeaderProfiles.setOnClickListener {
            startActivity(Intent(this, ProfilesBackupActivity::class.java))
        }
        binding.buttonMoreSettings.setOnClickListener {
            startActivity(Intent(this, MoreSettingsActivity::class.java))
        }

        // Quick links & bottom CTA bar
        binding.buttonLockScreenSettings.setOnClickListener {
            mainHandler.removeCallbacks(hideRootRunnable)
            mainHandler.postDelayed(hideRootRunnable, 200)
            startActivity(Intent(this, LockScreenActivity::class.java))
        }
        binding.buttonProfilesBackup.setOnClickListener {
            startActivity(Intent(this, ProfilesBackupActivity::class.java))
        }
        binding.buttonImportWallpaper.setOnClickListener {
            askToImport()
        }
        binding.buttonFullscreenPreview.setOnClickListener {
            startActivity(
                Intent(this, FullscreenPreviewActivity::class.java).apply {
                    putExtra(FullscreenPreviewActivity.EXTRA_INITIAL_LOCK_SCREEN, isLockScreenActivity)
                }
            )
        }
        binding.buttonApplyWallpaper.setOnClickListener {
            var c = 1
            if (isDayOrNightMode() == NIGHT) {
                c += 10
            }
            applyLiveWallpaper(this@MainActivity, c) {
                Toast.makeText(
                    this@MainActivity, R.string.apply_wallpaper_unavailable, Toast.LENGTH_LONG
                ).show()
                binding.buttonApplyWallpaper.isEnabled = false
            }
        }
        Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@MainActivity, DarkWallpaperService::class.java)
            )
            if (resolveActivity(packageManager) == null) {
                binding.buttonApplyWallpaper.isEnabled = false
            }
        }
        binding.buttonAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        // Debug expandable section
        binding.rowToggleDebug.setOnClickListener {
            beginSubtleTransition(binding.cardViewSecondaryTools)
            binding.layoutDebugDetails.isVisible = !binding.layoutDebugDetails.isVisible
        }

        // Color overlay switches
        binding.switchColorDay.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            imageProvider.setUseColor(DAY, isLockScreenActivity, isChecked)
            previewViewDay.color =
                if (isChecked) imageProvider.getColor(DAY, isLockScreenActivity) else 0
            if (!isChecked) {
                imageProvider.setUseColorOnly(DAY, isLockScreenActivity, false)
            }
            DarkWallpaperService.invalidate()
        }

        binding.switchColorNight.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            imageProvider.setUseColor(NIGHT, isLockScreenActivity, isChecked)
            previewViewNight.color =
                if (isChecked) imageProvider.getColor(NIGHT, isLockScreenActivity) else 0
            if (!isChecked) {
                imageProvider.setUseColorOnly(NIGHT, isLockScreenActivity, false)
            }
            DarkWallpaperService.invalidate()
        }

        // Image pickers & night presets
        binding.buttonSelectFileDay.setOnClickListener {
            imageProvider.setUseColorOnly(DAY, isLockScreenActivity, false)
            if (isLockScreenActivity) {
                startForPickDayLockScreenFile.launch(imagePickIntent(this@MainActivity))
            } else {
                startForPickDayHomeScreenFile.launch(imagePickIntent(this@MainActivity))
            }
        }

        binding.buttonNightPresets.setOnClickListener {
            openAdvancedLayoutNight()
        }

        binding.buttonSelectFileNight.setOnClickListener {
            imageProvider.setUseColorOnly(NIGHT, isLockScreenActivity, false)
            imageProvider.setUseNightWallpaper(isLockScreenActivity, true)
            if (isLockScreenActivity) {
                startForPickNightLockScreenFile.launch(imagePickIntent(this@MainActivity))
            } else {
                startForPickNightHomeScreenFile.launch(imagePickIntent(this@MainActivity))
            }
        }

        binding.switchWallpaperReuseDay.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            imageProvider.setUseNightWallpaper(isLockScreenActivity, !isChecked)
            previewViewNight.file = currentNightFile()
            updateNightCardDependentRows()
            DarkWallpaperService.invalidate()
        }

        // Color swatch pickers
        binding.buttonColorSwatchDay.setOnClickListener {
            colorChooserDialog(R.string.color_chooser_day, showAlpha = true, {
                imageProvider.getColor(DAY, isLockScreenActivity)
            }, { color ->
                imageProvider.setColor(DAY, isLockScreenActivity, color)
                imageProvider.setUseColor(DAY, isLockScreenActivity, true)
                isSyncingUi = true
                binding.switchColorDay.isChecked = true
                isSyncingUi = false
                setColorSwatchDot(binding.imageButtonColorDay, color)
                previewViewDay.color = color
                DarkWallpaperService.invalidate()
            })
        }

        binding.buttonColorSwatchNight.setOnClickListener {
            colorChooserDialog(R.string.color_chooser_night, showAlpha = true, {
                imageProvider.getColor(NIGHT, isLockScreenActivity)
            }, { color ->
                imageProvider.setColor(NIGHT, isLockScreenActivity, color)
                imageProvider.setUseColor(NIGHT, isLockScreenActivity, true)
                isSyncingUi = true
                binding.switchColorNight.isChecked = true
                isSyncingUi = false
                setColorSwatchDot(binding.imageButtonColorNight, color)
                previewViewNight.color = color
                DarkWallpaperService.invalidate()
            })
        }

        // Preview tap -> clean Material 3 Action Dialog
        previewViewDay.setOnClickListener { openAdvancedDialog(DAY) }
        previewViewNight.setOnClickListener { openAdvancedDialog(NIGHT) }
        binding.textBadgeDayEdit.setOnClickListener { openAdvancedLayoutDay() }
        binding.textBadgeNightEdit.setOnClickListener { openAdvancedLayoutNight() }

        // Scrolling mode single-choice editorial rows
        if (isLockScreenActivity) {
            binding.dividerDayScroll.isVisible = false
            binding.linearLayoutScrollingModeDay.isVisible = false
            binding.linearLayoutScrollingModeNight.isVisible = false
        } else {
            binding.linearLayoutScrollingModeDay.setOnClickListener {
                showScrollingModePicker(DAY)
            }
            binding.linearLayoutScrollingModeNight.setOnClickListener {
                showScrollingModePicker(NIGHT)
            }
        }

        setupTriggerControls()
        setupManualOverrideSegmentedControl()
        setupSolarControls()
        setupFourSlotControls()
        setupSlideshowControls()

        binding.textViewStartTime.setOnClickListener {
            createTimePicker(
                this,
                load = { binding.textViewStartTime.text.toString() },
                save = { v ->
                    binding.textViewStartTime.text = v
                    saveTimeRange()
                }
            ).show()
        }
        binding.textViewEndTime.setOnClickListener {
            createTimePicker(
                this,
                load = { binding.textViewEndTime.text.toString() },
                save = { v ->
                    binding.textViewEndTime.text = v
                    saveTimeRange()
                }
            ).show()
        }
        loadTimeRange()

        binding.textZoomEnabled.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.zoom_effect)
                .setMessage(R.string.zoom_effect_description)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        binding.switchZoomEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            preferencesGlobal.zoomEnabled = isChecked
        }

        advancedLayoutBackPressedCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (activeAdvancedDayOrNight != null) {
                    goBackFromAdvancedLayout()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, advancedLayoutBackPressedCallback)

        if (intent != null &&
            (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_ATTACH_DATA) &&
            intent.type?.startsWith("image/") == true
        ) {
            handleSendToAction(intent)
        } else if (savedInstanceState == null &&
            !hasPromptedInitialImport &&
            !imageProvider.storeFileLocation(
                dayOrNight = DAY, isLockScreen = isLockScreenActivity
            ).exists() && !DarkWallpaperService.isRunning() && !isLockScreenActivity &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            hasPromptedInitialImport = true
            askToImport()
        }
    }

    private fun isReducedMotionEnabled(): Boolean {
        return try {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }

    private fun beginSubtleTransition(sceneRoot: ViewGroup) {
        if (isReducedMotionEnabled()) return
        val transition = AutoTransition().apply {
            duration = 200L
            interpolator = FastOutSlowInInterpolator()
        }
        TransitionManager.beginDelayedTransition(sceneRoot, transition)
    }

    private fun setColorSwatchDot(dot: View, color: Int) {
        val drawable = dot.background.mutate()
        if (drawable is GradientDrawable) {
            drawable.setColor(color)
            dot.background = drawable
        } else {
            dot.setBackgroundColor(color)
        }
    }

    private fun updateNightCardDependentRows() {
        val separateNight = imageProvider.getUseNightWallpaper(isLockScreenActivity)
        binding.buttonSelectFileNight.isVisible = separateNight
        binding.linearLayoutScrollingModeNight.isVisible = separateNight && !isLockScreenActivity
    }

    private fun showScrollingModePicker(dayOrNight: DayOrNight) {
        val labels = resources.getStringArray(R.array.scrolling_mode_values)
        val current = imageProvider.getScrollingMode(dayOrNight).ordinal
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.scrolling_mode)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                val mode = ScrollingMode.entries.getOrElse(which) { ScrollingMode.AUTOMATIC }
                imageProvider.setScrollingMode(dayOrNight, mode)
                updateScrollingModeLabels()
                DarkWallpaperService.invalidate()
                dialog.safeDismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateScrollingModeLabels() {
        val labels = resources.getStringArray(R.array.scrolling_mode_values)
        val dayMode = imageProvider.getScrollingMode(DAY).ordinal.coerceIn(labels.indices)
        val nightMode = imageProvider.getScrollingMode(NIGHT).ordinal.coerceIn(labels.indices)
        binding.textScrollingModeDayValue.text =
            getString(R.string.scrolling_mode_summary, labels[dayMode])
        binding.textScrollingModeNightValue.text =
            getString(R.string.scrolling_mode_summary, labels[nightMode])
    }

    private fun configureCardPreviewMetrics(previewView: PreviewView, expanded: Boolean = false) {
        val density = resources.displayMetrics.density
        val targetW = ((if (expanded) 200 else 104) * density).roundToInt().coerceAtLeast(1)
        val targetH = ((if (expanded) 300 else 152) * density).roundToInt().coerceAtLeast(1)
        previewView.scaledScreenWidth = targetW
        previewView.scaledScreenHeight = targetH
        val wallpaperManager = WallpaperManager.getInstance(this)
        previewScale = max(
            wallpaperManager.desiredMinimumWidth / targetW.toFloat(),
            wallpaperManager.desiredMinimumHeight / targetH.toFloat()
        ).coerceAtLeast(1f)
    }

    private fun refreshPreviewsFromPreferences() {
        previewViewDay.apply {
            color = if (imageProvider.getUseColor(DAY, isLockScreenActivity)) {
                imageProvider.getColor(DAY, isLockScreenActivity)
            } else 0
            brightness = imageProvider.getBrightness(DAY, isLockScreenActivity)
            contrast = imageProvider.getContrast(DAY, isLockScreenActivity)
            saturation = imageProvider.getSaturation(DAY, isLockScreenActivity)
            warmth = imageProvider.getWarmth(DAY, isLockScreenActivity)
            blur = imageProvider.getBlur(DAY, isLockScreenActivity) / previewScale
            cropOffsetX = imageProvider.getCropOffsetX(DAY, isLockScreenActivity)
            cropOffsetY = imageProvider.getCropOffsetY(DAY, isLockScreenActivity)
            cropScale = imageProvider.getCropScale(DAY, isLockScreenActivity)
            file = currentDayFile()
        }
        previewViewNight.apply {
            color = if (imageProvider.getUseColor(NIGHT, isLockScreenActivity)) {
                imageProvider.getColor(NIGHT, isLockScreenActivity)
            } else 0
            brightness = imageProvider.getBrightness(NIGHT, isLockScreenActivity)
            contrast = imageProvider.getContrast(NIGHT, isLockScreenActivity)
            saturation = imageProvider.getSaturation(NIGHT, isLockScreenActivity)
            warmth = imageProvider.getWarmth(NIGHT, isLockScreenActivity)
            blur = imageProvider.getBlur(NIGHT, isLockScreenActivity) / previewScale
            cropOffsetX = imageProvider.getCropOffsetX(NIGHT, isLockScreenActivity)
            cropOffsetY = imageProvider.getCropOffsetY(NIGHT, isLockScreenActivity)
            cropScale = imageProvider.getCropScale(NIGHT, isLockScreenActivity)
            file = currentNightFile()
        }
    }

    private fun setupTriggerControls() {
        binding.rowTriggerRule.setOnClickListener {
            beginSubtleTransition(binding.layoutRulesCardContent)
            binding.layoutTriggerConfigurator.isVisible = !binding.layoutTriggerConfigurator.isVisible
        }

        ArrayAdapter.createFromResource(
            this, R.array.night_mode_trigger_values, R.layout.item_spinner_editorial
        ).also { adapter ->
            adapter.setDropDownViewResource(R.layout.item_spinner_editorial_dropdown)
            binding.spinnerNightModeTrigger.adapter = adapter
            binding.spinnerNightModeTrigger.setSelection(preferencesGlobal.nightModeTrigger.ordinal, false)
            binding.spinnerNightModeTrigger.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                    if (isSyncingUi) return
                    val next = NightModeTrigger.entries.getOrElse(pos) { NightModeTrigger.SYSTEM }
                    if (preferencesGlobal.nightModeTrigger != next) {
                        preferencesGlobal.nightModeTrigger = next
                        DarkWallpaperService.updateNightMode()
                    }
                    updateTriggerPanelsVisibility()
                    updateActiveSlotLabel()
                }

                override fun onNothingSelected(parent: AdapterView<*>) {}
            }
        }
        updateTriggerPanelsVisibility()
    }

    private fun setupManualOverrideSegmentedControl() {
        val segments = listOf(
            binding.segOverrideAuto to ManualOverrideMode.AUTO,
            binding.segOverrideDay to ManualOverrideMode.FORCE_DAY,
            binding.segOverrideNight to ManualOverrideMode.FORCE_NIGHT
        )
        for ((tv, mode) in segments) {
            tv.setOnClickListener {
                if (preferencesGlobal.manualOverrideMode != mode) {
                    preferencesGlobal.manualOverrideMode = mode
                    DarkWallpaperService.updateNightMode()
                    updateManualOverrideUi(animate = true)
                    updateActiveSlotLabel()
                }
            }
        }
        binding.segmentedOverrideContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateManualOverrideUi(animate = false)
        }
        binding.segmentedOverrideContainer.post { updateManualOverrideUi(animate = false) }
    }

    private fun updateManualOverrideUi(animate: Boolean) {
        val mode = preferencesGlobal.manualOverrideMode
        val index = when (mode) {
            ManualOverrideMode.AUTO -> 0
            ManualOverrideMode.FORCE_DAY -> 1
            ManualOverrideMode.FORCE_NIGHT -> 2
        }
        val container = binding.segmentedOverrideContainer
        val innerWidth = container.width - container.paddingLeft - container.paddingRight
        if (innerWidth > 0) {
            val segWidth = innerWidth / 3f
            val lp = binding.viewOverrideIndicator.layoutParams
            val targetW = segWidth.roundToInt()
            if (lp.width != targetW) {
                lp.width = targetW
                binding.viewOverrideIndicator.layoutParams = lp
            }
            val targetX = index * segWidth
            val duration = if (animate && !isReducedMotionEnabled()) 200L else 0L
            binding.viewOverrideIndicator.animate().cancel()
            if (duration == 0L) {
                binding.viewOverrideIndicator.translationX = targetX
            } else {
                binding.viewOverrideIndicator.animate()
                    .translationX(targetX)
                    .setDuration(duration)
                    .setInterpolator(FastOutSlowInInterpolator())
                    .start()
            }
        }

        val activeColor = ContextCompat.getColor(this, R.color.editorial_text_primary)
        val mutedColor = ContextCompat.getColor(this, R.color.editorial_text_secondary)
        val views = listOf(binding.segOverrideAuto, binding.segOverrideDay, binding.segOverrideNight)
        views.forEachIndexed { i, tv ->
            val selected = i == index
            tv.setTextColor(if (selected) activeColor else mutedColor)
            tv.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun updateTriggerPanelsVisibility() {
        val trigger = preferencesGlobal.nightModeTrigger
        binding.tableRowTimeRangeTrigger.visibility =
            if (trigger == NightModeTrigger.TIMERANGE) View.VISIBLE else View.GONE
        binding.layoutSolarTrigger.visibility =
            if (trigger == NightModeTrigger.SOLAR || (trigger == NightModeTrigger.FOUR_SLOT && preferencesGlobal.fourSlotUseSolar)) {
                View.VISIBLE
            } else {
                View.GONE
            }
        binding.layoutFourSlotTrigger.visibility =
            if (trigger == NightModeTrigger.FOUR_SLOT) View.VISIBLE else View.GONE
        if (binding.layoutSolarTrigger.isVisible) {
            updateSolarTimesSummary()
        }
        if (binding.layoutFourSlotTrigger.isVisible) {
            updateExtraSlotStatuses()
        }
        updateTriggerSummaryRow()
    }

    private fun updateTriggerSummaryRow() {
        val trigger = preferencesGlobal.nightModeTrigger
        val labels = resources.getStringArray(R.array.night_mode_trigger_values)
        binding.textTriggerValue.text = labels.getOrElse(trigger.ordinal) { labels.first() }
        binding.textTriggerSubtitle.text = when (trigger) {
            NightModeTrigger.SYSTEM -> getString(R.string.wallpaper_description)
            NightModeTrigger.TIMERANGE -> preferencesGlobal.nightModeTimeRange
            NightModeTrigger.SOLAR, NightModeTrigger.FOUR_SLOT -> {
                val city = SolarCalculator.PRESET_CITIES.firstOrNull { it.id == preferencesGlobal.solarCityId }
                val cityLabel = city?.let { getString(it.nameRes) } ?: ""
                val times = SolarCalculator.calculate(preferencesGlobal.solarLatitude, preferencesGlobal.solarLongitude)
                val summary = getString(
                    R.string.solar_times_summary,
                    times.sunrise.format(TIME_FMT),
                    times.sunset.format(TIME_FMT)
                )
                if (cityLabel.isNotBlank()) "$cityLabel · $summary" else summary
            }
        }
    }

    private fun setupSolarControls() {
        val cityNames = SolarCalculator.PRESET_CITIES.map { getString(it.nameRes) }
        val adapter = ArrayAdapter(this, R.layout.item_spinner_editorial, cityNames).apply {
            setDropDownViewResource(R.layout.item_spinner_editorial_dropdown)
        }
        binding.spinnerSolarCity.adapter = adapter
        val initIdx = SolarCalculator.PRESET_CITIES.indexOfFirst { it.id == preferencesGlobal.solarCityId }
            .takeIf { it >= 0 } ?: 0
        binding.spinnerSolarCity.setSelection(initIdx, false)
        binding.layoutCustomCoords.isVisible = SolarCalculator.PRESET_CITIES[initIdx].id == "custom"
        binding.editTextSolarLat.setText(String.format(Locale.US, "%.4f", preferencesGlobal.solarLatitude))
        binding.editTextSolarLon.setText(String.format(Locale.US, "%.4f", preferencesGlobal.solarLongitude))

        binding.spinnerSolarCity.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                if (isSyncingUi) return
                val city = SolarCalculator.PRESET_CITIES.getOrElse(pos) { SolarCalculator.PRESET_CITIES.first() }
                val changed = preferencesGlobal.solarCityId != city.id
                preferencesGlobal.solarCityId = city.id
                binding.layoutCustomCoords.isVisible = city.id == "custom"
                if (city.id != "custom") {
                    preferencesGlobal.solarLatitude = city.latitude
                    preferencesGlobal.solarLongitude = city.longitude
                    binding.editTextSolarLat.setText(String.format(Locale.US, "%.4f", city.latitude))
                    binding.editTextSolarLon.setText(String.format(Locale.US, "%.4f", city.longitude))
                    if (changed) {
                        DarkWallpaperService.updateNightMode()
                    }
                }
                updateSolarTimesSummary()
                updateTriggerSummaryRow()
                updateActiveSlotLabel()
            }

            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        binding.buttonSaveCoords.setOnClickListener {
            val lat = binding.editTextSolarLat.text.toString().trim().toDoubleOrNull()
            val lon = binding.editTextSolarLon.text.toString().trim().toDoubleOrNull()
            if (lat == null || lon == null || lat !in -89.9..89.9 || lon !in -180.0..180.0) {
                Toast.makeText(this, R.string.solar_coords_invalid, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            preferencesGlobal.solarCityId = "custom"
            preferencesGlobal.solarLatitude = lat
            preferencesGlobal.solarLongitude = lon
            updateSolarTimesSummary()
            updateTriggerSummaryRow()
            DarkWallpaperService.updateNightMode()
            updateActiveSlotLabel()
            Toast.makeText(this, R.string.solar_coords_saved, Toast.LENGTH_SHORT).show()
        }
        updateSolarTimesSummary()
    }

    private fun updateSolarTimesSummary() {
        val times = SolarCalculator.calculate(preferencesGlobal.solarLatitude, preferencesGlobal.solarLongitude)
        binding.textSolarTimesSummary.text = getString(
            R.string.solar_times_summary,
            times.sunrise.format(TIME_FMT),
            times.sunset.format(TIME_FMT)
        )
    }

    private fun setupFourSlotControls() {
        binding.switchFourSlotUseSolar.isChecked = preferencesGlobal.fourSlotUseSolar
        binding.switchFourSlotUseSolar.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            preferencesGlobal.fourSlotUseSolar = isChecked
            updateTriggerPanelsVisibility()
            DarkWallpaperService.updateNightMode()
            updateActiveSlotLabel()
        }
        binding.buttonSelectDawnImage.setOnClickListener {
            startForPickDawnFile.launch(imagePickIntent(this))
        }
        binding.buttonClearDawnImage.setOnClickListener {
            imageProvider.clearExtraSlotFile(TimeSlot.DAWN, isLockScreenActivity)
            updateExtraSlotStatuses()
            DarkWallpaperService.invalidate(forceReload = true)
        }
        binding.buttonSelectSunsetImage.setOnClickListener {
            startForPickSunsetFile.launch(imagePickIntent(this))
        }
        binding.buttonClearSunsetImage.setOnClickListener {
            imageProvider.clearExtraSlotFile(TimeSlot.SUNSET, isLockScreenActivity)
            updateExtraSlotStatuses()
            DarkWallpaperService.invalidate(forceReload = true)
        }
        updateExtraSlotStatuses()
    }

    private fun updateExtraSlotStatuses() {
        val dawnExists = imageProvider.extraSlotFileLocation(TimeSlot.DAWN, isLockScreenActivity).exists()
        val sunsetExists = imageProvider.extraSlotFileLocation(TimeSlot.SUNSET, isLockScreenActivity).exists()
        binding.textDawnImageStatus.setText(
            if (dawnExists) R.string.slot_image_custom_set else R.string.slot_image_auto_fallback
        )
        binding.textSunsetImageStatus.setText(
            if (sunsetExists) R.string.slot_image_custom_set else R.string.slot_image_auto_fallback
        )
    }

    private fun registerForExtraSlotResult(slot: TimeSlot): ActivityResultLauncher<Intent> {
        return registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val uri = result.data?.data ?: return@registerForActivityResult
                saveExtraSlotFileFromUri(uri, slot)
            }
        }
    }

    private fun saveExtraSlotFileFromUri(uri: Uri, slot: TimeSlot) {
        val wallpaperManager = WallpaperManager.getInstance(this)
        val desiredMax = max(wallpaperManager.desiredMinimumWidth, wallpaperManager.desiredMinimumHeight)
        val tmpFile = imageProvider.extraSlotFileLocation(slot, isLockScreenActivity, isAnimated = false).run {
            File(parent, "${nameWithoutExtension}.tmp")
        }
        val progressDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.image_file_import_loading_title)
            .setView(ProgressBar(this))
            .setCancelable(false)
            .show()
        Thread({
            var res: StoreFileResult? = null
            try {
                contentResolver.openInputStream(uri)?.use { ifs ->
                    res = storeFile(tmpFile, ifs, desiredMax)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error storing extra slot file for $slot", e)
            }
            runOnUiThread {
                progressDialog.safeDismiss()
                if (res?.success == true && tmpFile.exists()) {
                    imageProvider.setNewExtraSlotFile(slot, isLockScreenActivity, res?.isAnimated == true, tmpFile)
                    updateExtraSlotStatuses()
                    DarkWallpaperService.invalidate(forceReload = true)
                    Toast.makeText(
                        this,
                        getString(R.string.image_file_import_success, slot.name.lowercase(Locale.ROOT)),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    tmpFile.delete()
                    Toast.makeText(this, R.string.image_file_import_error, Toast.LENGTH_LONG).show()
                }
            }
        }, "saveExtraSlotFile").start()
    }

    private fun setupSlideshowControls() {
        binding.rowSlideshowHeader.setOnClickListener {
            beginSubtleTransition(binding.layoutRulesCardContent)
            binding.layoutSlideshowControls.isVisible = !binding.layoutSlideshowControls.isVisible
        }

        binding.switchSlideshowEnabled.isChecked = preferencesGlobal.slideshowEnabled
        binding.switchSlideshowEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            preferencesGlobal.slideshowEnabled = isChecked
            beginSubtleTransition(binding.layoutRulesCardContent)
            if (isChecked) {
                binding.layoutSlideshowControls.isVisible = true
            }
            updateSlideshowCounts()
            previewViewDay.file = currentDayFile()
            previewViewNight.file = currentNightFile()
            DarkWallpaperService.invalidate(forceReload = true)
        }

        ArrayAdapter.createFromResource(
            this, R.array.slideshow_interval_values, R.layout.item_spinner_editorial
        ).also { adapter ->
            adapter.setDropDownViewResource(R.layout.item_spinner_editorial_dropdown)
            binding.spinnerSlideshowInterval.adapter = adapter
            val currentIdx = SLIDESHOW_INTERVAL_MINUTES.indexOf(preferencesGlobal.slideshowIntervalMinutes)
                .takeIf { it >= 0 } ?: 0
            binding.spinnerSlideshowInterval.setSelection(currentIdx, false)
            binding.spinnerSlideshowInterval.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                    if (isSyncingUi) return
                    val minutes = SLIDESHOW_INTERVAL_MINUTES.getOrElse(pos) { 0 }
                    preferencesGlobal.slideshowIntervalMinutes = minutes
                    updateSlideshowCounts()
                }

                override fun onNothingSelected(parent: AdapterView<*>) {}
            }
        }

        binding.switchSlideshowRandom.isChecked = preferencesGlobal.slideshowRandomOrder
        binding.switchSlideshowRandom.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingUi) return@setOnCheckedChangeListener
            preferencesGlobal.slideshowRandomOrder = isChecked
        }

        binding.buttonSlideshowDayAdd.setOnClickListener {
            pendingSlideshowDayOrNight = DAY
            startForSlideshowMultiImages.launch(arrayOf("image/*"))
        }
        binding.buttonSlideshowDayFolder.setOnClickListener {
            pendingSlideshowDayOrNight = DAY
            startForSlideshowFolder.launch(null)
        }
        binding.buttonSlideshowDayClear.setOnClickListener {
            slideshowManager.clearSlot(DAY, isLockScreenActivity)
            updateSlideshowCounts()
            previewViewDay.file = currentDayFile()
            previewViewNight.file = currentNightFile()
            DarkWallpaperService.invalidate(forceReload = true)
        }

        binding.buttonSlideshowNightAdd.setOnClickListener {
            pendingSlideshowDayOrNight = NIGHT
            startForSlideshowMultiImages.launch(arrayOf("image/*"))
        }
        binding.buttonSlideshowNightFolder.setOnClickListener {
            pendingSlideshowDayOrNight = NIGHT
            startForSlideshowFolder.launch(null)
        }
        binding.buttonSlideshowNightClear.setOnClickListener {
            slideshowManager.clearSlot(NIGHT, isLockScreenActivity)
            updateSlideshowCounts()
            previewViewNight.file = currentNightFile()
            DarkWallpaperService.invalidate(forceReload = true)
        }

        binding.buttonSlideshowNextNow.setOnClickListener {
            val advanced = DarkWallpaperService.nextSlideshowWallpaper(this)
            if (advanced) {
                previewViewDay.file = currentDayFile()
                previewViewNight.file = currentNightFile()
            } else {
                Toast.makeText(this, R.string.slideshow_next_empty, Toast.LENGTH_SHORT).show()
            }
        }

        updateSlideshowCounts()
    }

    private fun updateSlideshowCounts() {
        val dayCount = slideshowManager.count(DAY, isLockScreenActivity)
        val nightCount = slideshowManager.count(NIGHT, isLockScreenActivity)
        binding.textSlideshowDayCount.text = getString(R.string.slideshow_day_count, dayCount)
        binding.textSlideshowNightCount.text = getString(R.string.slideshow_night_count, nightCount)
        val intervals = resources.getStringArray(R.array.slideshow_interval_values)
        val idx = SLIDESHOW_INTERVAL_MINUTES.indexOf(preferencesGlobal.slideshowIntervalMinutes)
            .takeIf { it in intervals.indices } ?: 0
        val intervalLabel = intervals[idx]
        binding.textSlideshowSummary.text = getString(
            R.string.editorial_slideshow_summary,
            intervalLabel,
            dayCount,
            nightCount
        )
    }

    private fun importSlideshowUris(uris: List<Uri>, dayOrNight: DayOrNight) {
        val wallpaperManager = WallpaperManager.getInstance(this)
        val desiredMax = max(wallpaperManager.desiredMinimumWidth, wallpaperManager.desiredMinimumHeight)
        val progressDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.image_file_import_loading_title)
            .setView(ProgressBar(this))
            .setCancelable(false)
            .show()
        Thread({
            val count = slideshowManager.addImagesFromUris(uris, dayOrNight, isLockScreenActivity, desiredMax)
            runOnUiThread {
                progressDialog.safeDismiss()
                if (count > 0) {
                    if (!preferencesGlobal.slideshowEnabled) {
                        preferencesGlobal.slideshowEnabled = true
                        isSyncingUi = true
                        binding.switchSlideshowEnabled.isChecked = true
                        isSyncingUi = false
                        binding.layoutSlideshowControls.isVisible = true
                    }
                    updateSlideshowCounts()
                    previewViewDay.file = currentDayFile()
                    previewViewNight.file = currentNightFile()
                    DarkWallpaperService.invalidate(forceReload = true)
                    Toast.makeText(this, getString(R.string.slideshow_imported_count, count), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.slideshow_import_empty, Toast.LENGTH_SHORT).show()
                }
            }
        }, "importSlideshowUris").start()
    }

    private fun importSlideshowFolder(treeUri: Uri, dayOrNight: DayOrNight) {
        val wallpaperManager = WallpaperManager.getInstance(this)
        val desiredMax = max(wallpaperManager.desiredMinimumWidth, wallpaperManager.desiredMinimumHeight)
        val progressDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.image_file_import_loading_title)
            .setView(ProgressBar(this))
            .setCancelable(false)
            .show()
        Thread({
            val count = slideshowManager.addImagesFromTreeUri(treeUri, dayOrNight, isLockScreenActivity, desiredMax)
            runOnUiThread {
                progressDialog.safeDismiss()
                if (count > 0) {
                    if (!preferencesGlobal.slideshowEnabled) {
                        preferencesGlobal.slideshowEnabled = true
                        isSyncingUi = true
                        binding.switchSlideshowEnabled.isChecked = true
                        isSyncingUi = false
                        binding.layoutSlideshowControls.isVisible = true
                    }
                    updateSlideshowCounts()
                    previewViewDay.file = currentDayFile()
                    previewViewNight.file = currentNightFile()
                    DarkWallpaperService.invalidate(forceReload = true)
                    Toast.makeText(this, getString(R.string.slideshow_imported_count, count), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.slideshow_import_empty, Toast.LENGTH_SHORT).show()
                }
            }
        }, "importSlideshowFolder").start()
    }

    private fun syncUiFromPreferences() {
        isSyncingUi = true
        try {
            binding.switchColorDay.isChecked = imageProvider.getUseColor(DAY, isLockScreenActivity)
            binding.switchColorNight.isChecked = imageProvider.getUseColor(NIGHT, isLockScreenActivity)
            val useNightWp = imageProvider.getUseNightWallpaper(isLockScreenActivity)
            binding.switchWallpaperReuseDay.isChecked = !useNightWp
            updateNightCardDependentRows()

            setColorSwatchDot(binding.imageButtonColorDay, imageProvider.getColor(DAY, isLockScreenActivity))
            setColorSwatchDot(binding.imageButtonColorNight, imageProvider.getColor(NIGHT, isLockScreenActivity))
            binding.switchZoomEnabled.isChecked = preferencesGlobal.zoomEnabled

            binding.spinnerNightModeTrigger.setSelection(preferencesGlobal.nightModeTrigger.ordinal, false)
            updateManualOverrideUi(animate = false)
            loadTimeRange()

            val cityIdx = SolarCalculator.PRESET_CITIES.indexOfFirst { it.id == preferencesGlobal.solarCityId }
                .takeIf { it >= 0 } ?: 0
            binding.spinnerSolarCity.setSelection(cityIdx, false)
            binding.layoutCustomCoords.isVisible = SolarCalculator.PRESET_CITIES[cityIdx].id == "custom"
            binding.editTextSolarLat.setText(String.format(Locale.US, "%.4f", preferencesGlobal.solarLatitude))
            binding.editTextSolarLon.setText(String.format(Locale.US, "%.4f", preferencesGlobal.solarLongitude))
            binding.switchFourSlotUseSolar.isChecked = preferencesGlobal.fourSlotUseSolar
            updateTriggerPanelsVisibility()

            binding.switchSlideshowEnabled.isChecked = preferencesGlobal.slideshowEnabled
            val intervalIdx = SLIDESHOW_INTERVAL_MINUTES.indexOf(preferencesGlobal.slideshowIntervalMinutes)
                .takeIf { it >= 0 } ?: 0
            binding.spinnerSlideshowInterval.setSelection(intervalIdx, false)
            binding.switchSlideshowRandom.isChecked = preferencesGlobal.slideshowRandomOrder
            updateSlideshowCounts()

            if (!isLockScreenActivity) {
                updateScrollingModeLabels()
            }

            if (activeAdvancedDayOrNight == null) {
                refreshPreviewsFromPreferences()
            }
        } finally {
            isSyncingUi = false
        }
    }

    private fun saveTimeRange() {
        preferencesGlobal.nightModeTimeRange =
            "${binding.textViewStartTime.text}-${binding.textViewEndTime.text}"
        updateTriggerSummaryRow()
        DarkWallpaperService.updateNightMode()
    }

    @SuppressLint("SetTextI18n")
    private fun loadTimeRange() {
        val parts = preferencesGlobal.nightModeTimeRange.split("-")
        if (parts.size > 1) {
            binding.textViewStartTime.text = parts[0]
            binding.textViewEndTime.text = parts[1]
        } else {
            binding.textViewStartTime.text = "20:00"
            binding.textViewEndTime.text = "08:00"
        }
    }

    private fun makeCardViewReceiveDragAndDrop(
        cardView: CardView, dayOrNight: DayOrNight, isLockScreen: Boolean
    ) {
        val cardBackgroundColorOriginal = cardView.cardBackgroundColor
        cardView.setOnDragListener { v, event ->
            return@setOnDragListener when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> {
                    if (event.clipDescription.mimeTypeCount > 0 &&
                        event.clipDescription.getMimeType(0).contains("image")
                    ) {
                        (v as? CardView)?.setCardBackgroundColor(
                            ContextCompat.getColor(this, R.color.editorial_surface_subtle)
                        )
                        true
                    } else {
                        false
                    }
                }
                DragEvent.ACTION_DRAG_ENTERED -> {
                    (v as? CardView)?.setCardBackgroundColor(
                        ContextCompat.getColor(this, R.color.editorial_border)
                    )
                    v.invalidate()
                    true
                }
                DragEvent.ACTION_DRAG_LOCATION -> true
                DragEvent.ACTION_DRAG_EXITED -> {
                    (v as? CardView)?.setCardBackgroundColor(
                        ContextCompat.getColor(this, R.color.editorial_surface_subtle)
                    )
                    v.invalidate()
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    (v as? CardView)?.setCardBackgroundColor(cardBackgroundColorOriginal)
                    v.invalidate()
                    true
                }
                ACTION_DROP -> {
                    val imageItem: ClipData.Item = event.clipData.getItemAt(0)
                    val dropPermissions = requestDragAndDropPermissions(event)
                    saveFileFromUri(imageItem.uri, dayOrNight, isLockScreen) {
                        dropPermissions.release()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun registerForActivityResult(
        dayOrNight: DayOrNight, isLockScreen: Boolean
    ): ActivityResultLauncher<Intent> {
        return registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult ->
            if (result.resultCode == RESULT_OK) {
                saveFileFromActivityResult(result, dayOrNight, isLockScreen)
            }
        }
    }

    private fun saveFileFromActivityResult(
        result: ActivityResult, dayOrNight: DayOrNight, isLockScreen: Boolean
    ) {
        return saveFileFromUri(result.data?.data, dayOrNight, isLockScreen)
    }

    private fun saveFileFromUri(
        uri: Uri?,
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        callback: ((success: Boolean) -> Unit)? = null
    ) {
        if (isLockScreen && isLockScreenActivity) {
            binding.switchSeparateLockScreen.isChecked = true
        }
        val wallpaperManager = WallpaperManager.getInstance(this)
        val desiredMax =
            max(wallpaperManager.desiredMinimumWidth, wallpaperManager.desiredMinimumHeight)
        var alert: AlertDialog? = null
        var progressBar: ProgressBar? = null
        val file =
            imageProvider.storeFileLocation(dayOrNight, isLockScreen, isAnimated = false).run {
                File(parent, "${nameWithoutExtension}.tmp")
            }
        importFileThread = object : Thread("saveFileFromUri") {
            override fun run() {
                var result: StoreFileResult? = null
                var success = false
                if (uri != null) {
                    try {
                        contentResolver.openInputStream(uri)?.let { ifs ->
                            result = storeFile(file, ifs, desiredMax)
                            success = result.success
                            Log.d(TAG, "Stored ${file.nameWithoutExtension} wallpaper in $file")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error storing file", e)
                    }
                }
                runOnUiThread {
                    callback?.invoke(success)
                    if (success) {
                        imageProvider.setNewFile(
                            dayOrNight, isLockScreen, result?.isAnimated == true, file
                        )
                        alert?.safeDismiss()
                        Toast.makeText(
                            this@MainActivity, getString(
                                R.string.image_file_import_success, file.name
                            ), Toast.LENGTH_SHORT
                        ).show()
                        previewViewDay.file = currentDayFile()
                        previewViewNight.file = currentNightFile()
                        DarkWallpaperService.invalidate(forceReload = true)
                    } else {
                        progressBar?.isVisible = false
                        alert?.getButton(AlertDialog.BUTTON_POSITIVE)?.isVisible = true
                        alert?.setMessage(getString(R.string.image_file_import_error))
                        Toast.makeText(
                            this@MainActivity, R.string.image_file_import_error, Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
        importFileThread?.start()
        progressBar = ProgressBar(this)
        alert = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.image_file_import_loading_title))
            .setMessage(
                getString(
                    R.string.image_file_import_loading_message,
                    uri?.toString(),
                    file.name
                )
            )
            .setView(progressBar)
            .setPositiveButton(android.R.string.ok) { dialog, _ ->
                try {
                    importFileThread?.join()
                } catch (e: InterruptedException) {
                    Log.e(TAG, "Error joining thread", e)
                }
                dialog.safeDismiss()
                file.delete()
                File(file.parent, "${file.name}.tmp").delete()
                previewViewDay.file = currentDayFile()
                previewViewNight.file = currentNightFile()
                DarkWallpaperService.invalidate(forceReload = true)
            }
            .show()
        alert.getButton(AlertDialog.BUTTON_POSITIVE)?.isVisible = false
    }

    private fun openAdvancedDialog(dayOrNight: DayOrNight) {
        if (activeAdvancedDayOrNight != null) return

        val dialogBinding = DialogAdvancedBinding.inflate(layoutInflater)
        val alert = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_advanced_title)
            .setView(dialogBinding.root)
            .create()

        dialogBinding.buttonPreview.setOnClickListener {
            alert.safeDismiss()
            var c = 1
            if (dayOrNight == NIGHT) c += 10
            if (isLockScreenActivity) c += 1
            applyLiveWallpaper(this@MainActivity, c) {
                Toast.makeText(
                    this@MainActivity, R.string.apply_wallpaper_unavailable, Toast.LENGTH_LONG
                ).show()
            }
        }
        dialogBinding.buttonAdvanced.setOnClickListener {
            alert.safeDismiss()
            if (dayOrNight == NIGHT) openAdvancedLayoutNight() else openAdvancedLayoutDay()
        }
        dialogBinding.buttonNewImage.setOnClickListener {
            alert.safeDismiss()
            imageProvider.setUseColorOnly(dayOrNight, isLockScreenActivity, false)
            if (dayOrNight == NIGHT) {
                imageProvider.setUseNightWallpaper(isLockScreenActivity, true)
                isSyncingUi = true
                binding.switchWallpaperReuseDay.isChecked = false
                isSyncingUi = false
                updateNightCardDependentRows()
            }
            val timeLabel = getString(
                if (dayOrNight == DAY) R.string.wallpaper_file_chooser_day_time
                else R.string.wallpaper_file_chooser_night_time
            )
            val screenLabel = getString(
                if (isLockScreenActivity) R.string.wallpaper_file_chooser_lock_screen
                else R.string.wallpaper_file_chooser_home_screen
            )
            val chooser = imageChooserIntent(
                this@MainActivity,
                getString(R.string.wallpaper_file_chooser_title, timeLabel, screenLabel)
            )
            when {
                isLockScreenActivity && dayOrNight == DAY -> startForPickDayLockScreenFile.launch(chooser)
                isLockScreenActivity && dayOrNight == NIGHT -> startForPickNightLockScreenFile.launch(chooser)
                dayOrNight == DAY -> startForPickDayHomeScreenFile.launch(chooser)
                else -> startForPickNightHomeScreenFile.launch(chooser)
            }
        }
        dialogBinding.buttonDeleteImage.setOnClickListener {
            alert.safeDismiss()
            imageProvider.storeFileLocation(
                dayOrNight = dayOrNight, isLockScreen = isLockScreenActivity
            ).delete()
            previewViewDay.file = currentDayFile()
            previewViewNight.file = currentNightFile()
            DarkWallpaperService.invalidate(forceReload = true)
        }
        alert.show()
    }

    private fun openAdvancedLayoutDay() {
        openAdvancedLayout(DAY, previewViewDay, binding.switchColorDay)
    }

    private fun openAdvancedLayoutNight() {
        openAdvancedLayout(NIGHT, previewViewNight, binding.switchColorNight)
    }

    private fun openAdvancedLayout(
        dayOrNight: DayOrNight,
        previewView: PreviewView,
        switchColor: SwitchMaterial
    ) {
        if (activeAdvancedDayOrNight != null) {
            revertAdvancedLayout()
        }
        activeAdvancedDayOrNight = dayOrNight

        val cardView = if (dayOrNight == DAY) binding.cardViewDay else binding.cardViewNight
        val otherCard = if (dayOrNight == DAY) binding.cardViewNight else binding.cardViewDay
        val cardBody = if (dayOrNight == DAY) binding.layoutCardDayBody else binding.layoutCardNightBody
        val previewFrame = if (dayOrNight == DAY) binding.framePreviewDay else binding.framePreviewNight

        binding.headerEditorial.isVisible = false
        binding.cardViewLockScreenSwitch.isVisible = false
        otherCard.isVisible = false
        binding.cardViewRulesGroup.isVisible = false
        binding.cardViewSecondaryTools.isVisible = false
        binding.bottomActionBar.isVisible = false
        cardBody.isVisible = false

        val advBinding = LayoutAdvancedBinding.inflate(layoutInflater, cardView, true)
        activeAdvancedBinding = advBinding
        advBinding.root.applySystemBarsPadding(applyTop = false, applyBottom = true)

        advBinding.textAdvancedHeading.setText(
            if (dayOrNight == DAY) R.string.editorial_day_wallpaper else R.string.editorial_night_wallpaper
        )
        advBinding.buttonDoneAdvanced.attachEditorialPressFeedback()
        advBinding.buttonDoneAdvanced.setOnClickListener { goBackFromAdvancedLayout() }

        // Reparent PreviewView into expanded Studio frame
        val placeholder = advBinding.placeHolderForPreviewView
        val advParent = placeholder.parent as LinearLayout
        val insertIdx = advParent.indexOfChild(placeholder)
        advParent.removeView(placeholder)
        previewFrame.removeView(previewView)
        val density = resources.displayMetrics.density
        previewView.layoutParams = LinearLayout.LayoutParams(
            (204 * density).roundToInt(),
            (296 * density).roundToInt()
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        advParent.addView(previewView, insertIdx)
        configureCardPreviewMetrics(previewView, expanded = true)
        previewView.blur = imageProvider.getBlur(dayOrNight, isLockScreenActivity) / previewScale
        previewView.interactiveFramingEnabled = true
        previewView.onCropChanged = { ox, oy, sc ->
            imageProvider.setCrop(dayOrNight, isLockScreenActivity, ox, oy, sc)
        }

        // Solid color-only toggle inside Studio
        advBinding.switchAdvancedColorOnly.isChecked =
            imageProvider.getUseColorOnly(dayOrNight, isLockScreenActivity)
        advBinding.switchAdvancedColorOnly.setOnCheckedChangeListener { _, isChecked ->
            imageProvider.setUseColorOnly(dayOrNight, isLockScreenActivity, isChecked)
            if (isChecked) {
                imageProvider.setUseColor(dayOrNight, isLockScreenActivity, true)
                isSyncingUi = true
                switchColor.isChecked = true
                isSyncingUi = false
            }
            previewView.file = if (dayOrNight == DAY) currentDayFile() else currentNightFile()
            previewView.invalidate()
            DarkWallpaperService.invalidate()
        }

        val initColor = imageProvider.getColor(dayOrNight, isLockScreenActivity)
        val initContrast = imageProvider.getContrast(dayOrNight, isLockScreenActivity)
        val initBrightness = imageProvider.getBrightness(dayOrNight, isLockScreenActivity)
        val initSaturation = imageProvider.getSaturation(dayOrNight, isLockScreenActivity)
        val initWarmth = imageProvider.getWarmth(dayOrNight, isLockScreenActivity)
        val initBlur = imageProvider.getBlur(dayOrNight, isLockScreenActivity)
        var shownHintBlurNotAvailable = false

        val onColorPick: (Int) -> Unit = { color ->
            imageProvider.setColor(dayOrNight, isLockScreenActivity, color)
            imageProvider.setUseColor(dayOrNight, isLockScreenActivity, true)
            isSyncingUi = true
            switchColor.isChecked = true
            isSyncingUi = false
            previewView.color = color
            DarkWallpaperService.invalidate()
        }

        advBinding.colorPickerAdvanced.apply {
            color = initColor
            showAlpha(true)
            showHex(false)
            addColorObserver { onColorPick(it.color) }
        }

        advBinding.seekBarContrast.apply {
            max = 1000
            progress = (342.0 * (exp(initContrast - 0.1) - 1.0)).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
                val v = 0.1f + log(1.0 + progress / 342.0, Math.E).toFloat()
                previewView.contrast = v
                imageProvider.setContrast(dayOrNight, isLockScreenActivity, v)
            })
        }

        advBinding.seekBarBrightness.apply {
            max = 1000
            progress = (1.97 * initBrightness + 500).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
                val v = (progress - 500f) / 1.97f
                previewView.brightness = v
                imageProvider.setBrightness(dayOrNight, isLockScreenActivity, v)
            })
        }

        advBinding.seekBarSaturation.apply {
            max = 1000
            progress = (initSaturation * 500f).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
                val v = progress / 500f
                previewView.saturation = v
                imageProvider.setSaturation(dayOrNight, isLockScreenActivity, v)
            })
        }

        advBinding.seekBarWarmth.apply {
            max = 1000
            progress = ((initWarmth + 1f) * 500f).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
                val v = progress / 500f - 1f
                previewView.warmth = v
                imageProvider.setWarmth(dayOrNight, isLockScreenActivity, v)
            })
        }

        advBinding.seekBarBlur.max = 1000
        advBinding.seekBarBlur.progress = if (initBlur <= 1f) {
            0
        } else {
            (1000f / 106f * (initBlur.coerceIn(0f, 100f) + 5f)).toInt().coerceIn(0, 1000)
        }
        advBinding.seekBarBlur.setOnSeekBarChangeListener(OnSeekBarProgress { progress ->
            val v = (progress * 106f / 1000f - 5f).coerceIn(0f, 100f)
            previewView.blur = v / previewScale
            imageProvider.setBlur(dayOrNight, isLockScreenActivity, v)
            if (!shownHintBlurNotAvailable && imageProvider.isAnimated(dayOrNight, isLockScreenActivity)) {
                shownHintBlurNotAvailable = true
                Toast.makeText(
                    this, getString(R.string.blur_unavailable_in_animations), Toast.LENGTH_LONG
                ).show()
            }
            advBinding.labelBlur.text = if (v <= 0.05f) {
                getString(R.string.seek_bar_blur)
            } else {
                String.format(Locale.getDefault(), "%.1f", v)
            }
        })

        fun applyPreset(preset: NightVisualPreset) {
            advBinding.seekBarBrightness.progress =
                (1.97 * preset.brightness + 500).toInt().coerceIn(0, 1000)
            advBinding.seekBarContrast.progress =
                (342.0 * (exp(preset.contrast - 0.1) - 1.0)).toInt().coerceIn(0, 1000)
            advBinding.seekBarSaturation.progress =
                (preset.saturation * 500f).toInt().coerceIn(0, 1000)
            advBinding.seekBarWarmth.progress =
                ((preset.warmth + 1f) * 500f).toInt().coerceIn(0, 1000)
            advBinding.seekBarBlur.progress = if (preset.blur <= 1f) {
                0
            } else {
                (1000f / 106f * (preset.blur.coerceIn(0f, 100f) + 5f)).toInt().coerceIn(0, 1000)
            }
            advBinding.colorPickerAdvanced.color = preset.overlayColor
            onColorPick(preset.overlayColor)
        }

        advBinding.buttonPresetSoftDim.setOnClickListener { applyPreset(NightVisualPresets.SOFT_DIM) }
        advBinding.buttonPresetDeepNight.setOnClickListener { applyPreset(NightVisualPresets.DEEP_NIGHT) }
        advBinding.buttonPresetFrosted.setOnClickListener { applyPreset(NightVisualPresets.FROSTED_GLASS) }
        advBinding.buttonPresetAmoled.setOnClickListener { applyPreset(NightVisualPresets.AMOLED_DARK) }

        advBinding.buttonResetAdvanced.setOnClickListener {
            advBinding.seekBarBrightness.progress = 500
            advBinding.seekBarContrast.progress = 500
            advBinding.seekBarSaturation.progress = 500
            advBinding.seekBarWarmth.progress = 500
            advBinding.seekBarBlur.progress = 0
            previewView.cropOffsetX = 0f
            previewView.cropOffsetY = 0f
            previewView.cropScale = 1f
            imageProvider.setCrop(dayOrNight, isLockScreenActivity, 0f, 0f, 1f)
        }

        advancedLayoutBackPressedCallback.isEnabled = true
        binding.scrollViewMain.scrollTo(0, 0)
    }

    private fun revertAdvancedLayout() {
        val dayOrNight = activeAdvancedDayOrNight ?: return
        val advBinding = activeAdvancedBinding

        val cardView = if (dayOrNight == DAY) binding.cardViewDay else binding.cardViewNight
        val otherCard = if (dayOrNight == DAY) binding.cardViewNight else binding.cardViewDay
        val cardBody = if (dayOrNight == DAY) binding.layoutCardDayBody else binding.layoutCardNightBody
        val previewFrame = if (dayOrNight == DAY) binding.framePreviewDay else binding.framePreviewNight
        val previewView = if (dayOrNight == DAY) previewViewDay else previewViewNight

        previewView.interactiveFramingEnabled = false
        previewView.onCropChanged = null
        (previewView.parent as? ViewGroup)?.removeView(previewView)
        if (advBinding != null) {
            cardView.removeView(advBinding.root)
        }
        previewView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        previewFrame.addView(previewView, 0)
        configureCardPreviewMetrics(previewView, expanded = false)
        previewView.blur = imageProvider.getBlur(dayOrNight, isLockScreenActivity) / previewScale

        cardBody.isVisible = true
        otherCard.isVisible = true
        binding.headerEditorial.isVisible = true
        binding.cardViewLockScreenSwitch.isVisible = isLockScreenActivity
        binding.cardViewRulesGroup.isVisible = true
        binding.cardViewSecondaryTools.isVisible = true
        binding.bottomActionBar.isVisible = true

        applyEditorialSystemBars()

        activeAdvancedDayOrNight = null
        activeAdvancedBinding = null
        advancedLayoutBackPressedCallback.isEnabled = false
    }

    private fun goBackFromAdvancedLayout() {
        revertAdvancedLayout()
        setColorSwatchDot(binding.imageButtonColorDay, imageProvider.getColor(DAY, isLockScreenActivity))
        setColorSwatchDot(binding.imageButtonColorNight, imageProvider.getColor(NIGHT, isLockScreenActivity))
        DarkWallpaperService.invalidate()
    }

    override fun onResume() {
        super.onResume()
        isPaused = false
        mainHandler.removeCallbacks(hideRootRunnable)
        mainHandler.removeCallbacks(statusUpdateRunnable)

        binding.layoutRoot.visibility = View.VISIBLE
        binding.buttonImportWallpaper.isVisible = !DarkWallpaperService.isRunning()
        syncUiFromPreferences()
        DarkWallpaperService.invalidate()
        updateStatusValues()

        if (!isLockScreenActivity) {
            HaokeUpdateChecker.checkQuietlyOnForeground(this) {
                !isPaused && activeAdvancedDayOrNight == null
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isPaused = true
        HaokeUpdateChecker.cancelForegroundWork()
        mainHandler.removeCallbacks(statusUpdateRunnable)
        mainHandler.removeCallbacks(hideRootRunnable)
        mainHandler.postDelayed(hideRootRunnable, 500)
    }

    override fun onDestroy() {
        HaokeUpdateChecker.cancelForegroundWork()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        AppLanguageHelper.applyToDefaultLocale()
        super.onConfigurationChanged(newConfig)
        applyEditorialSystemBars()
        updateActiveSlotLabel()
    }

    private fun updateActiveSlotLabel() {
        val slot = isActiveTimeSlot()
        val slotLabel = getString(
            when (slot) {
                TimeSlot.DAWN -> R.string.slot_dawn
                TimeSlot.DAY -> R.string.editorial_day_short
                TimeSlot.SUNSET -> R.string.slot_sunset
                TimeSlot.NIGHT -> R.string.editorial_night_short
            }
        )
        val overrideLabel = getString(
            when (preferencesGlobal.manualOverrideMode) {
                ManualOverrideMode.AUTO -> R.string.override_auto
                ManualOverrideMode.FORCE_DAY -> R.string.override_force_day
                ManualOverrideMode.FORCE_NIGHT -> R.string.override_force_night
            }
        )
        binding.textStatusDayOrNight.text =
            getString(R.string.status_mode_summary, slotLabel, overrideLabel)

        val dotColor = ContextCompat.getColor(
            this,
            if (slot == TimeSlot.NIGHT) R.color.editorial_accent_night else R.color.editorial_accent_day
        )
        val dotBg = binding.viewStatusDot.background.mutate()
        if (dotBg is GradientDrawable) {
            dotBg.setColor(dotColor)
            binding.viewStatusDot.background = dotBg
        }
    }

    private fun updateStatusValues() {
        if (isDestroyed || isFinishing || isPaused) return
        val delayMillis = 1500L
        val colors = DarkWallpaperService.statusWallpaperColors
        if (colors == null) {
            CoroutineScope(Dispatchers.Default).launch {
                val systemColors = WallpaperManager.getInstance(this@MainActivity)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                runOnUiThread {
                    if (!isDestroyed && !isFinishing && !isPaused) {
                        updateStatusValues(systemColors)
                        mainHandler.removeCallbacks(statusUpdateRunnable)
                        mainHandler.postDelayed(statusUpdateRunnable, delayMillis)
                    }
                }
            }
        } else {
            updateStatusValues(colors)
            mainHandler.removeCallbacks(statusUpdateRunnable)
            mainHandler.postDelayed(statusUpdateRunnable, delayMillis)
        }
    }

    private fun updateStatusValues(colors: WallpaperColors?) {
        val wallpaperManager = WallpaperManager.getInstance(this)
        val screenSize = getScreenSize()

        binding.apply {
            updateActiveSlotLabel()

            textStatusDesiredDimensions.text = getString(
                R.string.resolution_width_x_height,
                wallpaperManager.desiredMinimumWidth,
                wallpaperManager.desiredMinimumHeight
            )
            textStatusScreenDimensions.text = getString(
                R.string.resolution_width_x_height, screenSize.x, screenSize.y
            )
            textStatusCanvasDimensions.text = DarkWallpaperService.statusCanvasSize.toSizeString()
            textStatusImageSize.text = if (DarkWallpaperService.statusScaledImageSize.x > 0) {
                getString(
                    R.string.debug_scaled_to,
                    DarkWallpaperService.statusImageSize.toSizeString(),
                    DarkWallpaperService.statusScaledImageSize.toSizeString()
                )
            } else {
                DarkWallpaperService.statusImageSize.toSizeString()
            }
            textStatusRequestedSize.text = DarkWallpaperService.statusRequestedSize.toSizeString()
            textStatusScrolling.text = getString(
                if (DarkWallpaperService.statusScrolling) R.string.debug_yes else R.string.debug_no
            )
            textStatusZoom.text =
                String.format(Locale.getDefault(), "%.2f", DarkWallpaperService.statusZoom)
            textWallpaperColors.text =
                colors?.toPrettyString(this@MainActivity) ?: getString(R.string.debug_not_requested_yet)

            colors?.let {
                viewColorPrimary.setBackgroundColor(colors.primaryColor.toArgb())
                viewColorSecondary.setBackgroundColor(colors.secondaryColor?.toArgb() ?: Color.TRANSPARENT)
                viewColorTertiary.setBackgroundColor(colors.tertiaryColor?.toArgb() ?: Color.TRANSPARENT)
            } ?: viewColorPrimary.setBackgroundColor(Color.TRANSPARENT)
        }
    }

    private fun currentDayFile(): File? {
        if (imageProvider.getUseColorOnly(DAY, isLockScreenActivity)) return null
        if (preferencesGlobal.slideshowEnabled) {
            slideshowManager.getCurrentFile(DAY, isLockScreenActivity)?.let { return it }
        }
        return imageProvider.storeFileLocation(dayOrNight = DAY, isLockScreen = isLockScreenActivity)
    }

    private fun currentNightFile(): File? {
        if (imageProvider.getUseColorOnly(NIGHT, isLockScreenActivity)) return null
        val useNight = imageProvider.getUseNightWallpaper(isLockScreenActivity)
        if (preferencesGlobal.slideshowEnabled) {
            if (useNight) {
                slideshowManager.getCurrentFile(NIGHT, isLockScreenActivity)?.let { return it }
            }
            slideshowManager.getCurrentFile(DAY, isLockScreenActivity)?.let { return it }
        }
        val dayImageFile =
            imageProvider.storeFileLocation(dayOrNight = DAY, isLockScreen = isLockScreenActivity)
        val nightImageFile =
            imageProvider.storeFileLocation(dayOrNight = NIGHT, isLockScreen = isLockScreenActivity)
        return if (useNight && nightImageFile.exists()) nightImageFile else dayImageFile
    }

    private fun askToImport() {
        val builder = MaterialAlertDialogBuilder(this)
        builder.setTitle(R.string.wallpaper_import_dialog_title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setMessage(
                getString(R.string.wallpaper_import_android13_warning) + getString(
                    R.string.wallpaper_import_dialog_message
                )
            )
        } else {
            builder.setMessage(R.string.wallpaper_import_dialog_message)
        }
        builder.setPositiveButton(android.R.string.ok) { dialog, _ ->
            dialog.safeDismiss()
            if (checkSelfPermission(READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                startForStoragePermission.launch(READ_EXTERNAL_STORAGE)
            } else {
                askImportWhichWallpaper()
            }
        }
        builder.setNegativeButton(android.R.string.cancel, null)
        builder.show()
    }

    private fun askImportWhichWallpaper() {
        val builder = MaterialAlertDialogBuilder(this)
        builder.setTitle(R.string.wallpaper_import_dialog_title)
        val choices = arrayOf(
            "${getString(R.string.wallpaper_file_chooser_day_time)} / ${getString(R.string.wallpaper_file_chooser_home_screen)}",
            "${getString(R.string.wallpaper_file_chooser_night_time)} / ${getString(R.string.wallpaper_file_chooser_home_screen)}",
            "${getString(R.string.wallpaper_file_chooser_day_time)} / ${getString(R.string.wallpaper_file_chooser_lock_screen)}",
            "${getString(R.string.wallpaper_file_chooser_night_time)} / ${getString(R.string.wallpaper_file_chooser_lock_screen)}"
        )
        val selection = booleanArrayOf(true, false, false, false)
        builder.setMultiChoiceItems(choices, selection) { _: DialogInterface, which: Int, checked: Boolean ->
            selection[which] = checked
        }
        builder.setPositiveButton(android.R.string.ok) { dialog, _ ->
            dialog.safeDismiss()
            if (checkSelfPermission(READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                startForStoragePermission.launch(READ_EXTERNAL_STORAGE)
            } else {
                selection.forEachIndexed { index, checked ->
                    if (checked) {
                        val file = when (index) {
                            0 -> imageProvider.storeFileLocation(DAY, isLockScreen = false)
                            1 -> imageProvider.storeFileLocation(NIGHT, isLockScreen = false)
                            2 -> imageProvider.storeFileLocation(DAY, isLockScreen = true)
                            else -> imageProvider.storeFileLocation(NIGHT, isLockScreen = true)
                        }
                        importWallpaper(file)
                    }
                }
            }
        }
        builder.setNegativeButton(android.R.string.cancel, null)
        builder.show()
    }

    @SuppressLint("MissingPermission")
    private fun importWallpaper(file: File? = null) {
        val wallpaperManager = WallpaperManager.getInstance(this)
        val fileLocation = file ?: imageProvider.storeFileLocation(
            dayOrNight = DAY, isLockScreen = isLockScreenActivity
        )
        val alert: AlertDialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.image_file_import_loading_title))
            .setMessage(
                getString(
                    R.string.image_file_import_loading_message,
                    "WallpaperManager.getDrawable()",
                    fileLocation.name
                )
            )
            .setView(ProgressBar(this))
            .show()
        object : Thread("saveFileFromUri") {
            override fun run() {
                var success = false
                if (checkSelfPermission(READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                    wallpaperManager.drawable?.let {
                        success = storeFile(fileLocation, it)
                    }
                }
                runOnUiThread {
                    alert.safeDismiss()
                    if (success) {
                        Toast.makeText(
                            this@MainActivity, getString(
                                R.string.wallpaper_import_success, fileLocation.name
                            ), Toast.LENGTH_SHORT
                        ).show()
                        previewViewDay.file = currentDayFile()
                        previewViewNight.file = currentNightFile()
                        DarkWallpaperService.invalidate(forceReload = true)
                    } else {
                        Toast.makeText(
                            this@MainActivity, R.string.wallpaper_import_failed, Toast.LENGTH_LONG
                        ).show()
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        revokeSelfPermissionOnKill(READ_EXTERNAL_STORAGE)
                    }
                }
            }
        }.start()
    }

    private fun handleSendToAction(intent: Intent) {
        val dayOrNight = sendToActionIsDayOrNight()
        val data = intent.data ?: intent.clipData?.getItemAt(0)?.uri
        data?.let { uri ->
            saveFileFromUri(uri, dayOrNight, isLockScreenActivity)
        }
    }

    @Suppress("SameReturnValue")
    protected open fun sendToActionIsDayOrNight(): DayOrNight {
        imageProvider.setUseColorOnly(DAY, isLockScreenActivity, false)
        return DAY
    }

    private fun isActiveTimeSlot(): TimeSlot {
        return SolarCalculator.resolveActiveTimeSlot(this, preferencesGlobal)
    }

    private fun isDayOrNightMode(): DayOrNight {
        return isActiveTimeSlot().toDayOrNight()
    }

    private fun showWallpaperExportHint() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.wallpaper_import_dialog_title)
            .setMessage(R.string.wallpaper_import_denied)
            .setPositiveButton(android.R.string.ok) { dialog, _ ->
                dialog.safeDismiss()
                val wallpaperExportPackageName = getString(R.string.wallpaper_export_package_name)
                val wallpaperExportFDroidUrl = getString(R.string.wallpaper_export_fdroid_url)
                val intent = packageManager.getLaunchIntentForPackage(wallpaperExportPackageName)
                if (intent != null) {
                    intent.addFlags(FLAG_ACTIVITY_NEW_TASK)
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                        openExternalUrl(wallpaperExportFDroidUrl)
                    }
                } else {
                    openExternalUrl(wallpaperExportFDroidUrl)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
