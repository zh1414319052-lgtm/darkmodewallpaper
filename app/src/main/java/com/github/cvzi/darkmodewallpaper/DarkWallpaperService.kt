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

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.wallpaper.WallpaperDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Display
import android.view.SurfaceHolder
import androidx.core.graphics.component1
import androidx.core.graphics.component2
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.github.cvzi.darkmodewallpaper.activity.MainActivity
import com.github.cvzi.darkmodewallpaper.animation.BlendImages
import com.github.cvzi.darkmodewallpaper.animation.WaitAnimation
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.abs


class DarkWallpaperService : WallpaperService() {
    companion object {
        private const val TAG = "DarkWallpaperService"
        private var forceReload = false
        private val SERVICES: ArrayList<WeakReference<DarkWallpaperService>> = ArrayList()
        private val imageCache = ImageCache()
        private var loadFileThreadLock = ReentrantLock(false)
        private var loadFileThread = WeakReference<Thread>(null)

        val statusCanvasSize = Point(0, 0)
        val statusImageSize = Point(0, 0)
        val statusScaledImageSize = Point(0, 0)
        val statusRequestedSize = Point(0, 0)
        var statusScrolling = false
        var statusZoom = 0f
        var statusWallpaperColors: WallpaperColors? = null

        /**
         * Redraw or schedule redraw for all wallpapers that are currently running
         * forceReload=true reloads all images from disk
         */
        fun invalidate(forceReload: Boolean = false) {
            if (forceReload) {
                // Remove all images from memory
                imageCache.clear()
                this.forceReload = true
            }
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.let {
                        synchronized(it.engines) {
                            for (engine in it.engines) {
                                engine.get()?.update()
                            }
                        }
                    }
                }
            }
        }

        /**
         * Event for the "separate lock screen settings" switch
         */
        fun lockScreenSettingsChanged() {
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.let { mService ->
                        synchronized(mService.engines) {
                            for (engine in mService.engines) {
                                engine.get()?.lockScreenSettingsChanged()
                            }
                        }
                    }
                }
            }
        }

        /**
         * Event for the "custom wallpaper colors" switches in advanced settings
         */
        fun notifyColorsChanged() {
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.let { mService ->
                        synchronized(mService.engines) {
                            for (engine in mService.engines) {
                                engine.get()?.resetWallpaperColors()
                                engine.get()?.notifyColorsChanged()
                            }
                        }
                    }
                }
            }
        }

        /**
         * Event for the night mode trigger settings
         */
        fun updateNightMode() {
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.updateDayOrNightForAll()
                }
            }
        }

        /**
         * Returns true if any wallpaper is currently running, may be a real wallpaper or a preview.
         */
        fun isRunning(): Boolean {
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.let {
                        synchronized(it.engines) {
                            for (engine in it.engines) {
                                if (engine.get() != null) {
                                    return true
                                }
                            }
                        }
                    }
                }
                return false
            }
        }

        /**
         * Switch between caching of images as hard or soft references
         */
        fun enableSoftReferencesCache(useSoftReferences: Boolean) =
            imageCache.enableSoftReferences(useSoftReferences)

        fun setKeepLockScreenInMemory(keep: Boolean) {
            if (!keep) {
                imageCache.clearPinned()
            }
        }

        fun nextSlideshowWallpaper(context: Context): Boolean {
            val prefs = Preferences(context, R.string.pref_file)
            val activeSlot = SolarCalculator.resolveActiveTimeSlot(context, prefs)
            val manager = SlideshowManager(context)
            val dayOrNight = activeSlot.toDayOrNight()
            val homeTarget = if (dayOrNight == NIGHT && (!prefs.useNightWallpaper || manager.count(NIGHT, false) == 0)) {
                DAY
            } else {
                dayOrNight
            }
            var advanced = manager.advance(homeTarget, isLockScreen = false, randomOrder = prefs.slideshowRandomOrder) != null
            if (prefs.separateLockScreen) {
                val lockPrefs = Preferences(context, R.string.pref_file_lock_screen)
                val lockTarget = if (dayOrNight == NIGHT && (!lockPrefs.useNightWallpaper || manager.count(NIGHT, true) == 0)) {
                    DAY
                } else {
                    dayOrNight
                }
                if (manager.advance(lockTarget, isLockScreen = true, randomOrder = prefs.slideshowRandomOrder) != null) {
                    advanced = true
                }
            }
            if (advanced) {
                invalidate(forceReload = false)
            }
            return advanced
        }

        fun updateLuxThreshold() {
            synchronized(SERVICES) {
                for (service in SERVICES) {
                    service.get()?.updateLuxThreshold()
                }
            }
        }
    }

    private val self = WeakReference(this)
    private lateinit var preferencesGlobal: Preferences
    private lateinit var slideshowManager: SlideshowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val localizedResources = AppLanguageHelper.LocalizedResourcesCache()
    private val delayedInvalidateRunnable = Runnable { invalidate() }
    private var systemEventsReceiverRegistered = false

    private val systemEventsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    if (preferencesGlobal.powerSaveNightMode) {
                        updateDayOrNightForAll()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    if (preferencesGlobal.slideshowEnabled && preferencesGlobal.slideshowIntervalMinutes == 0) {
                        nextSlideshowWallpaper(this@DarkWallpaperService)
                    }
                }
            }
        }
    }

    private fun localizedString(resId: Int, vararg args: Any): String {
        val res = localizedResources.get(this, resources)
        return if (args.isEmpty()) res.getString(resId) else res.getString(resId, *args)
    }

    private var engines: ArrayList<WeakReference<WallpaperEngine>> =
        ArrayList()
    private lateinit var keyguardService: KeyguardManager

    private val overlayPaint = Paint().apply {
        isAntiAlias = false
    }

    // Keeps the last calculated value, so a new engine doesn't start with null
    private var lastWallpaperColors: WallpaperColors? = null
    private val lastWallpaperColorsMap: HashMap<String, WallpaperColors> = HashMap()

    var luxThreshold = 10
    private var lastLux = -1f
    private var lightSensorIsRegistered = false
    private var proximityClose = false
    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_LIGHT && event.values.isNotEmpty()) {
                if (!proximityClose) {
                    onLuxChange(event.values[0])
                }
            } else if (event.sensor.type == Sensor.TYPE_PROXIMITY && event.values.isNotEmpty()) {
                proximityClose = event.values[0] < event.sensor.maximumRange
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            // no-op
        }
    }

    fun updateLuxThreshold() {
        luxThreshold = preferencesGlobal.luxThreshold
        if (luxThreshold > 0 && isDayOrNightMode() == DAY) {
            registerLightSensor()
        } else {
            unRegisterLightSensor()
        }
    }

    fun onLuxChange(lux: Float) {
        lastLux = lux
        if (preferencesGlobal.manualOverrideMode != ManualOverrideMode.AUTO) {
            return
        }
        if (lux < luxThreshold) {
            updateDayOrNightForAll(TimeSlot.NIGHT, false)
        } else {
            updateDayOrNightForAll(isActiveTimeSlot(), false)
        }
    }

    init {
        overlayPaint.color = Color.argb(120, 0, 0, 0)
        overlayPaint.style = Paint.Style.FILL
    }

    override fun onCreate() {
        super.onCreate()
        synchronized(SERVICES) {
            SERVICES.add(self)
        }

        keyguardService = getSystemService(KEYGUARD_SERVICE) as KeyguardManager

        preferencesGlobal = Preferences(this, R.string.pref_file)
        slideshowManager = SlideshowManager(this)

        val filter = IntentFilter().apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemEventsReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @SuppressLint("UnspecifiedRegisterReceiverFlag")
            registerReceiver(systemEventsReceiver, filter)
        }
        systemEventsReceiverRegistered = true

        // Try moving preferences to device protected storage
        Preferences.movePreferencesToDeviceProtectedStorage(
            this,
            getString(R.string.pref_file)
        )
        Preferences.movePreferencesToDeviceProtectedStorage(
            this,
            getString(R.string.pref_file_lock_screen)
        )
        // Move lock screen images to device protected storage
        StaticDayAndNightProvider(this).moveFilesToDeviceProtectedStorage()

        enableSoftReferencesCache(preferencesGlobal.autoClearMemory)

        luxThreshold = preferencesGlobal.luxThreshold
        if (luxThreshold > 0 && isDayOrNightMode() == DAY) {
            registerLightSensor()
        }
    }

    override fun onDestroy() {
        synchronized(engines) {
            for (engine in engines) {
                engine.clear()
            }
            engines.clear()
        }
        synchronized(SERVICES) {
            SERVICES.remove(self)
            self.clear()
        }
        mainHandler.removeCallbacks(delayedInvalidateRunnable)
        unRegisterLightSensor()
        if (systemEventsReceiverRegistered) {
            try {
                unregisterReceiver(systemEventsReceiver)
            } catch (e: RuntimeException) {
                Log.w(TAG, "unregisterReceiver(systemEventsReceiver) failed", e)
            }
            systemEventsReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        Log.d(TAG, "onTrimMemory(level=$level)")
        if (level > TRIM_MEMORY_BACKGROUND && preferencesGlobal.autoClearMemory && imageCache.size > 4) {
            if (preferencesGlobal.keepLockScreenInMemory) {
                imageCache.clearNonPinned()
            } else {
                imageCache.clear()
            }
        }
        super.onTrimMemory(level)
    }

    override fun onCreateEngine(): Engine {
        return WallpaperEngine()
    }

    override fun onCreateEngine(description: WallpaperDescription): Engine {
        return WallpaperEngine()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (preferencesGlobal.nightModeTrigger == NightModeTrigger.SYSTEM &&
            preferencesGlobal.manualOverrideMode == ManualOverrideMode.AUTO
        ) {
            updateDayOrNightForAll()
        }
        // Update all wallpapers after 3 seconds
        mainHandler.removeCallbacks(delayedInvalidateRunnable)
        mainHandler.postDelayed(delayedInvalidateRunnable, 3000)
    }

    private fun updateDayOrNightForAll(newTimeSlot: TimeSlot? = null, update: Boolean = true) {
        val resolvedSlot = newTimeSlot ?: isActiveTimeSlot()
        synchronized(engines) {
            for (engine in engines) {
                engine.get()?.run {
                    if (!this.fixedConfig) {
                        if (newTimeSlot != null && newTimeSlot == this.timeSlot) {
                            return@run
                        }
                        this.timeSlot = resolvedSlot
                        this.dayOrNight = resolvedSlot.toDayOrNight()
                        if (update) {
                            this.update()
                        } else {
                            if (this.isVisible) {
                                this.invalidate()
                            }
                        }
                    }
                }
            }
        }
    }

    fun registerLightSensor() {
        if (lightSensorIsRegistered) {
            return
        }
        luxThreshold = preferencesGlobal.luxThreshold

        lightSensorIsRegistered = true
        if (lastLux >= 0) {
            onLuxChange(lastLux)
        }
        val sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { lightSensor ->
            Log.d(TAG, "SensorManager.registerListener() for TYPE_LIGHT")
            sensorManager.registerListener(
                sensorListener,
                lightSensor,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { proximitySensor ->
            Log.d(TAG, "SensorManager.registerListener() for TYPE_PROXIMITY")
            sensorManager.registerListener(
                sensorListener,
                proximitySensor,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    fun unRegisterLightSensor() {
        if (lightSensorIsRegistered) {
            val sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
            Log.d(TAG, "SensorManager.unregisterListener()")
            sensorManager.unregisterListener(sensorListener)
            lightSensorIsRegistered = false
        }
    }

    fun isActiveTimeSlot(): TimeSlot {
        return SolarCalculator.resolveActiveTimeSlot(this, preferencesGlobal)
    }

    fun isDayOrNightMode(): DayOrNight {
        return isActiveTimeSlot().toDayOrNight()
    }

    private data class LoadRequest(
        val imageFile: File,
        val targetWidth: Int,
        val targetHeight: Int,
        val desiredWidth: Int,
        val desiredHeight: Int,
        val orientation: Int,
        val brightness: Float?,
        val contrast: Float?,
        val blur: Float?,
        val saturation: Float?,
        val warmth: Float?,
        val scrollingMode: ScrollingMode?,
        val loadAnimated: Boolean,
        val pinInCache: Boolean,
        val cacheKey: String
    )

    private inner class WallpaperEngine : Engine() {
        var timeSlot: TimeSlot = TimeSlot.DAY
        var dayOrNight: DayOrNight = DAY
        var hasSeparateLockScreenSettings = false
        var isLockScreen = false
        var fixedConfig = false

        private var invalid = true
        private val self = WeakReference(this)
        private var imageProvider: ImageProvider =
            StaticDayAndNightProvider(this@DarkWallpaperService)

        private var wallpaperImage: WallpaperImage? = null
        private var isSecondaryDisplay = false
        private var width = 0
        private var height = 0
        private var visible = true
        private var currentImageFile: File? = null
        private var zoom = 0f
        private var hasZoom = true
        private var offsetX = 0.5f
        private var offsetY = 0.5f
        private var shouldScroll = true
        private var reverseScroll = false
        private var offsetXBeforeLock = 0f
        private var offsetYBeforeLock = 0f
        private var waitAnimation: WaitAnimation? = null
        private var blendImages: BlendImages? = null
        private var blendFromOffsetXPixel = 0f
        private var blendFromOffsetYPixel = 0f
        private var errorLoadingFile: String? = null
        private var errorLoadingFileTime: Long = 0L
        private var onUnLockBroadcastReceiver: OnUnLockBroadcastReceiver? = null
        private var wallpaperColors: WallpaperColors? = lastWallpaperColors
        private var calculateWallpaperColorsLastKey: String? = null
        private var calculateWallpaperColorsLastTime: Long = 0L
        private var calculateWallpaperColorsHelper: WallpaperColorsHelper? = null
        private var notifyColorsOnVisibilityChange = false
        private var isDestroyed = false
        private var lastRenderedCacheKey: String? = null
        private var lastRenderedOverlayColor: Int = 0
        private var inFlightCacheKey: String? = null
        private var pendingReload = false

        private val unlockCheckRunnable = Runnable {
            if (isDestroyed) return@Runnable
            // Check if the device was already unlocked before the broadcast receiver was ready
            if (isLockScreen && !keyguardService.isDeviceLocked) {
                isLockScreen = hasSeparateLockScreenSettings && keyguardService.isDeviceLocked
                onLockScreenStatusChanged()
            }
        }
        fun invalidate() {
            invalid = true
        }

        fun lockScreenSettingsChanged() {
            hasSeparateLockScreenSettings = preferencesGlobal.separateLockScreen
            isLockScreen = false
            invalidate()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)
            invalid = true
            synchronized(engines) {
                engines.add(self)
            }

            hasSeparateLockScreenSettings = preferencesGlobal.separateLockScreen
            var c = preferencesGlobal.previewMode
            if (isPreview && c > 0) {
                preferencesGlobal.previewMode = 0
                dayOrNight = if (c > 10) {
                    c -= 10
                    true
                } else {
                    false
                }
                timeSlot = TimeSlot.fromDayOrNight(dayOrNight)
                isLockScreen = c > 1
                fixedConfig = true
            } else {
                timeSlot = isActiveTimeSlot()
                dayOrNight = timeSlot.toDayOrNight()
            }
            imageProvider.get(timeSlot, isLockScreen) {
                wallpaperImage = it
            }
        }

        override fun onDestroy() {
            isDestroyed = true
            mainHandler.removeCallbacks(runnableUpdate)
            mainHandler.removeCallbacks(runnableComputeWallpaperColors)
            mainHandler.removeCallbacks(unlockCheckRunnable)
            synchronized(engines) {
                engines.remove(self)
            }
            unRegisterOnUnLock()
            super.onDestroy()
        }

        inner class OnUnLockBroadcastReceiver : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!fixedConfig) {
                    isLockScreen = false
                    onLockScreenStatusChanged()
                }
            }


            fun register() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(this, IntentFilter().apply {
                        addAction(Intent.ACTION_USER_PRESENT)
                    }, RECEIVER_NOT_EXPORTED)
                } else {
                    @SuppressLint("UnspecifiedRegisterReceiverFlag")
                    registerReceiver(this, IntentFilter().apply {
                        addAction(Intent.ACTION_USER_PRESENT)
                    })
                }
            }

            fun unregister() {
                try {
                    unregisterReceiver(this)
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "IllegalArgumentException 01: ${e.stackTraceToString()}")
                } catch (e: RuntimeException) {
                    Log.e(TAG, "RuntimeException 02: ${e.stackTraceToString()}")
                }
            }
        }

        private fun registerOnUnLock() {
            if (onUnLockBroadcastReceiver == null) {
                onUnLockBroadcastReceiver = OnUnLockBroadcastReceiver()
            }
            onUnLockBroadcastReceiver?.register()
            mainHandler.removeCallbacks(unlockCheckRunnable)
            mainHandler.postDelayed(unlockCheckRunnable, 150)
        }

        private fun unRegisterOnUnLock() {
            mainHandler.removeCallbacks(unlockCheckRunnable)
            onUnLockBroadcastReceiver?.unregister()
            onUnLockBroadcastReceiver = null
        }

        private fun onLockScreenStatusChanged() {
            if (fixedConfig || isDestroyed) return

            val previousWallpaperImage = wallpaperImage
            val previousCacheKey = lastRenderedCacheKey
            val previousOverlayColor = lastRenderedOverlayColor
            isLockScreen = hasSeparateLockScreenSettings && keyguardService.isDeviceLocked
            imageProvider.get(timeSlot, isLockScreen) { newWallpaperImage ->
                if (isDestroyed) return@get
                val actualLockScreen = hasSeparateLockScreenSettings && keyguardService.isDeviceLocked
                if (isLockScreen != actualLockScreen) {
                    // lock screen status has changed in the meantime -> wrong image was loaded
                    return@get onLockScreenStatusChanged()
                }

                wallpaperImage = newWallpaperImage
                if (isLockScreen) {
                    // Store current offsets
                    offsetXBeforeLock = offsetX
                    offsetYBeforeLock = offsetY
                    // Center wallpaper on lock screen
                    offsetX = 0.5f
                    registerOnUnLock()
                } else {
                    unRegisterOnUnLock()
                    blendImages = null
                    if (preferencesGlobal.animateFromLockScreen) {
                        val cachedPrevious = previousCacheKey?.let { imageCache[it] } ?: currentImageFile?.let { file ->
                            val (desiredWidth, desiredHeight) = desiredDimensions()
                            val fallbackKey = generateCacheKey(
                                width,
                                height,
                                desiredWidth,
                                desiredHeight,
                                previousWallpaperImage?.brightness,
                                previousWallpaperImage?.contrast,
                                previousWallpaperImage?.blur,
                                previousWallpaperImage?.saturation,
                                previousWallpaperImage?.warmth,
                                file.absolutePath
                            )
                            imageCache[fallbackKey]
                        }
                        val animDuration = preferencesGlobal.unlockAnimationDurationMs.toLong()
                        val animStyle = preferencesGlobal.unlockAnimationStyle
                        if (cachedPrevious?.isValid() == true) {
                            // Blend from bitmap/drawable
                            blendImages = BlendImages(
                                cachedPrevious.getBitmapOrDrawable(),
                                previousOverlayColor,
                                blendFromOffsetXPixel,
                                blendFromOffsetYPixel,
                                durationMs = animDuration,
                                style = animStyle
                            )
                        }

                        if (blendImages == null) {
                            // Blend from color-only
                            blendImages = BlendImages(
                                null,
                                previousOverlayColor,
                                blendFromOffsetXPixel,
                                blendFromOffsetYPixel,
                                durationMs = animDuration,
                                style = animStyle
                            )
                        }

                    }
                    // Restore offsets from before lock
                    offsetX = offsetXBeforeLock
                    offsetY = offsetYBeforeLock
                }

                invalid = true

                update()
            }

        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (!fixedConfig && hasSeparateLockScreenSettings && isLockScreen != keyguardService.isDeviceLocked) {
                isLockScreen = keyguardService.isDeviceLocked
                return onLockScreenStatusChanged()
            }
            if (!fixedConfig) {
                val newSlot = isActiveTimeSlot()
                if (newSlot != timeSlot) {
                    updateDayOrNightForAll(newSlot)
                }
                if (visible && preferencesGlobal.slideshowEnabled && preferencesGlobal.slideshowIntervalMinutes > 0) {
                    if (slideshowManager.advanceIfDue(
                            dayOrNight = timeSlot.toDayOrNight(),
                            isLockScreen = isLockScreen,
                            intervalMinutes = preferencesGlobal.slideshowIntervalMinutes,
                            randomOrder = preferencesGlobal.slideshowRandomOrder
                        )
                    ) {
                        invalid = true
                    }
                }
            }

            if (visible && invalid) {
                update()
            }

            if (!visible && notifyColorsOnVisibilityChange) {
                notifyColorsOnVisibilityChange = false
                notifyColorsChanged()
            }

            if (luxThreshold > 0) {
                if (visible && isDayOrNightMode() == DAY) {
                    registerLightSensor()
                } else {
                    unRegisterLightSensor()
                }
            }
        }


        override fun notifyColorsChanged() {
            if (isDestroyed) {
                return
            }
            if (isPreview && !isLockScreen && fixedConfig && MainActivity.originalDesiredWidth > 0) {
                Log.d(TAG, "notifyColorsChanged() blocked because: In-app preview")
            } else if (isPreview && (desiredMinimumWidth < width || desiredMinimumHeight < height)) {
                Log.d(TAG, "notifyColorsChanged() blocked because: Material you preview")
            } else if (preferencesGlobal.notifyColors || !isLockScreen) {
                Log.v(TAG, "notifyColorsChanged()")
                try {
                    super.notifyColorsChanged()
                } catch (e: RuntimeException) {
                    Log.e(TAG, "notifyColorsChanged() failed in wallpaper host", e)
                }
            }
        }

        fun desiredDimensions(): Point {
            val desiredWidth: Int
            val desiredHeight: Int
            if (isPreview && !isLockScreen && fixedConfig && MainActivity.originalDesiredWidth > 0) {
                // Home screen preview -> use original desired width because the preview screen has usually a wrong dimension
                desiredWidth = MainActivity.originalDesiredWidth
                desiredHeight = MainActivity.originalDesiredHeight
            } else if (isPreview && (desiredMinimumWidth < width || desiredMinimumHeight < height)) {
                // Material You preview in Android settings under "Wallpaper & style"
                desiredWidth = width
                desiredHeight = height
            } else if (isSecondaryDisplay) {
                desiredWidth = width
                desiredHeight = height
            } else {
                desiredWidth = desiredMinimumWidth
                desiredHeight = desiredMinimumHeight
            }
            return Point(desiredWidth, desiredHeight)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder?) {
            if (!fixedConfig && hasSeparateLockScreenSettings && isLockScreen != keyguardService.isDeviceLocked) {
                isLockScreen = keyguardService.isDeviceLocked
                return onLockScreenStatusChanged()
            }
            if (visible) {
                update()
            }
        }

        override fun onZoomChanged(newZoom: Float) {
            if (!preferencesGlobal.zoomEnabled) {
                zoom = 0f
                return
            }
            hasZoom = true
            if (visible && (abs(zoom - newZoom) > 0.04f || newZoom == 0f || newZoom == 1f)) {
                mainHandler.post {
                    if (!isDestroyed) {
                        updateCanvas()
                    }
                }
            }
            zoom = newZoom
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            if (fixedConfig) return
            // Scrolling on lock screen is uncommon, check whether its really still locked
            if (isLockScreen && !keyguardService.isDeviceLocked) {
                // Device was unlocked
                isLockScreen = hasSeparateLockScreenSettings && keyguardService.isDeviceLocked
                offsetX = xOffset
                offsetY = yOffset
                return onLockScreenStatusChanged()
            }
            // Scrolling detected -> redraw image
            if (offsetX != xOffset || offsetY != yOffset) {
                offsetX = if (isLockScreen) 0.5f else xOffset
                offsetY = yOffset
                if (visible && shouldScroll) {
                    update()
                }
            }
        }

        override fun onComputeColors(): WallpaperColors? {
            if (wallpaperColors == null && wallpaperImage?.customWallpaperColors != null) {
                // Only use custom wallpaper colors if the image is not loaded yet
                // otherwise the colors will be calculated from the image and mixed with the
                // custom wallpaper colors
                wallpaperColors = wallpaperImage?.customWallpaperColors
            }
            statusWallpaperColors = wallpaperColors
            return wallpaperColors
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder?, format: Int,
            width: Int, height: Int
        ) {
            if (this.width != width || this.height != height) {
                waitAnimation = null
                blendImages = null
            }
            this.width = width
            this.height = height
            invalid = true

            isSecondaryDisplay =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && displayContext?.display?.displayId != Display.DEFAULT_DISPLAY

            if (visible && width > 0 && height > 0) {
                update()
            }
        }

        override fun onDesiredSizeChanged(desiredWidth: Int, desiredHeight: Int) {
            invalid = true
            if (visible) {
                update()
            }
        }

        private fun wallpaperColorsKey(key: String): String {
            return "$key $currentImageFile ${overlayPaint.color} ${wallpaperImage?.brightness} ${wallpaperImage?.contrast} ${wallpaperImage?.blur} ${wallpaperImage?.saturation} ${wallpaperImage?.warmth}"
        }

        private fun wallpaperColorsShouldCalculate(wallpaperColorsKey: String): Boolean {
            return wallpaperColors == null || wallpaperColorsKey != calculateWallpaperColorsLastKey
        }

        fun resetWallpaperColors() {
            lastWallpaperColorsMap.clear()
            lastWallpaperColors = null
            calculateWallpaperColorsLastTime = 0L
            calculateWallpaperColorsLastKey = null
            wallpaperColors = null
            calculateWallpaperColorsHelper = null
            imageCache.clear()
        }

        private val runnableComputeWallpaperColors = Runnable {
            computeWallpaperColors()
        }
        private val runnableUpdate = Runnable {
            update()
        }

        private fun computeWallpaperColors() {
            if (isDestroyed) return
            val helper = calculateWallpaperColorsHelper ?: return
            if (System.nanoTime() - calculateWallpaperColorsLastTime > 1000000000L) {
                // notifyColorsChanged() should only be called every 1 second
                if (!helper.use()) return
                val customWallpaperColors = helper.customWallpaperColors
                if (customWallpaperColors != null &&
                    customWallpaperColors.primaryColor.toArgb() != Color.TRANSPARENT
                ) {
                    // Use custom wallpaper colors
                    wallpaperColors = customWallpaperColors
                    lastWallpaperColors = wallpaperColors
                } else {
                    if (width <= 0 || height <= 0) {
                        calculateWallpaperColorsHelper = null
                        return
                    }
                    if (helper.file != null && !helper.bitmapOrDrawable.isValid()) {
                        calculateWallpaperColorsHelper = null
                        return
                    }
                    // Render onto a small proportionally scaled bitmap (max 256px) to avoid
                    // multi-megabyte main-thread allocation; WallpaperColors.fromBitmap downscales anyway.
                    val scaleFactor = minOf(1f, 256f / maxOf(width, height).toFloat())
                    val sampleWidth = maxOf(1, (width * scaleFactor).toInt())
                    val sampleHeight = maxOf(1, (height * scaleFactor).toInt())
                    val bm = createBitmap(sampleWidth, sampleHeight)
                    try {
                        val canvas = Canvas(bm)
                        canvas.scale(sampleWidth.toFloat() / width.toFloat(), sampleHeight.toFloat() / height.toFloat())
                        drawOnCanvas(canvas, helper.bitmapOrDrawable, helper.file)
                        wallpaperColors = WallpaperColors.fromBitmap(bm)
                    } finally {
                        bm.recycle()
                    }
                    if (customWallpaperColors != null) {
                        // First color of customWallpaperColors is transparent,
                        // mix custom wallpaper colors with calculated colors
                        // this will preserve the custom dark text/theme settings
                        wallpaperColors = mix(customWallpaperColors, wallpaperColors)
                    }
                }
                lastWallpaperColors = wallpaperColors
                helper.key?.let {
                    wallpaperColors?.let {
                        if (lastWallpaperColorsMap.size > 3) {
                            lastWallpaperColorsMap.clear()
                        }
                        lastWallpaperColorsMap[helper.key] = it
                    }
                }
                calculateWallpaperColorsLastTime = System.nanoTime()
                calculateWallpaperColorsLastKey = helper.key
                calculateWallpaperColorsHelper = null
                if (isLockScreen || preferencesGlobal.notifyColorsImmediatelyAfterUnlock) {
                    notifyColorsChanged()
                } else {
                    // Don't notify on home screen, it will cause a flicker after the blending
                    // animation. Instead wait for the next app to open which will
                    // trigger an OnVisibilityChanged event
                    notifyColorsOnVisibilityChange = true
                }
            } else {
                Log.d(TAG, "computeWallpaperColors() deferred")
                mainHandler.removeCallbacks(runnableUpdate)
                mainHandler.postDelayed(runnableUpdate, 1000)
            }
        }

        private fun loadFile(request: LoadRequest) {
            if (request.targetWidth <= 0 || request.targetHeight <= 0) {
                return
            }
            if (loadFileThread.get()?.isAlive == true) {
                // Another load is running; remember to reload if parameters/orientation changed
                if (inFlightCacheKey != request.cacheKey) {
                    pendingReload = true
                }
                return
            }
            inFlightCacheKey = request.cacheKey
            pendingReload = false
            object : Thread("loadFile") {
                override fun run() {
                    var loadedBitmap: Bitmap? = null
                    var loadedDrawable: Drawable? = null
                    var isDesired = false
                    var errorMsg: String? = null
                    var executed = false
                    try {
                        if (loadFileThreadLock.tryLock(50, TimeUnit.MILLISECONDS)) {
                            executed = true
                            try {
                                if (request.loadAnimated) {
                                    val result = loadFileAnimated(request)
                                    loadedDrawable = result.first
                                    isDesired = result.second
                                    errorMsg = result.third
                                } else {
                                    val result = loadFileBitmap(request)
                                    loadedBitmap = result.first
                                    isDesired = result.second
                                    errorMsg = result.third
                                }
                            } finally {
                                loadFileThreadLock.unlock()
                            }
                        }
                    } catch (e: InterruptedException) {
                        Log.e(TAG, "loadFile() interrupted", e)
                    } finally {
                        mainHandler.post {
                            onLoadFinished(
                                request = request,
                                executed = executed,
                                loadedBitmap = loadedBitmap,
                                loadedDrawable = loadedDrawable,
                                isDesired = isDesired,
                                errorMsg = errorMsg
                            )
                        }
                    }
                }
            }.apply {
                start()
                loadFileThread = WeakReference(this)
            }
        }

        private fun onLoadFinished(
            request: LoadRequest,
            executed: Boolean,
            loadedBitmap: Bitmap?,
            loadedDrawable: Drawable?,
            isDesired: Boolean,
            errorMsg: String?
        ) {
            inFlightCacheKey = null
            if (isDestroyed) {
                return
            }
            if (!executed) {
                if (visible) {
                    mainHandler.removeCallbacks(runnableUpdate)
                    mainHandler.postDelayed(runnableUpdate, 100)
                }
                return
            }

            // Verify surface dimensions/orientation did not change mid-load (fixes #278 half-black screen)
            val currentFile = wallpaperImage?.imageFile
            val (curDesiredW, curDesiredH) = desiredDimensions()
            val expectedKey = currentFile?.let {
                generateCacheKey(
                    width,
                    height,
                    curDesiredW,
                    curDesiredH,
                    wallpaperImage?.brightness,
                    wallpaperImage?.contrast,
                    wallpaperImage?.blur,
                    wallpaperImage?.saturation,
                    wallpaperImage?.warmth,
                    it.absolutePath
                )
            }
            val stale = pendingReload ||
                width != request.targetWidth ||
                height != request.targetHeight ||
                resources.configuration.orientation != request.orientation ||
                (expectedKey != null && expectedKey != request.cacheKey)
            if (stale) {
                pendingReload = false
                invalid = true
                if (visible) {
                    update()
                }
                return
            }

            currentImageFile = request.imageFile
            shouldScroll = shouldScrollingBeEnabled(isDesired, request.scrollingMode)
            reverseScroll = request.scrollingMode == ScrollingMode.REVERSE

            if (errorMsg != null) {
                errorLoadingFile = errorMsg
                errorLoadingFileTime = System.currentTimeMillis()
                invalid = false
            } else {
                errorLoadingFile = null
            }

            update(BitmapOrDrawable(bitmap = loadedBitmap, drawable = loadedDrawable), isDesired)
        }

        private fun loadFileBitmap(request: LoadRequest): Triple<Bitmap?, Boolean, String?> {
            var currentBitmap: Bitmap? = null
            var isDesired = false
            val requestWidth = maxOf(request.desiredWidth, request.targetWidth)
            val requestHeight = maxOf(request.desiredHeight, request.targetHeight)
            statusRequestedSize.set(requestWidth, requestHeight)
            val originalBitmap = loadImageFile(
                request.imageFile,
                requestWidth,
                requestHeight
            )

            if (originalBitmap != null) {
                val (bm, isDesiredSize) = scaleAndAdjustBitmap(
                    originalBitmap,
                    request.targetWidth,
                    request.targetHeight,
                    request.desiredWidth,
                    request.desiredHeight,
                    request.brightness,
                    request.contrast,
                    request.blur,
                    request.saturation,
                    request.warmth
                )
                isDesired = isDesiredSize
                currentBitmap = bm
                if (currentBitmap != originalBitmap) {
                    originalBitmap.recycle()
                }
            } else {
                Log.e(TAG, "Failed to read image from file ${request.imageFile}")
            }

            if (currentBitmap == null) {
                imageCache.remove(request.cacheKey)
                val err = localizedString(R.string.wallpaper_load_failed, request.imageFile.name)
                return Triple(null, false, err)
            } else {
                val entry = ScaledBitmapOrDrawable(ScaledBitmap(currentBitmap, isDesired))
                if (request.pinInCache) {
                    imageCache.setPinned(request.cacheKey, entry)
                } else {
                    imageCache[request.cacheKey] = entry
                }
                return Triple(currentBitmap, isDesired, null)
            }
        }

        private fun loadFileAnimated(request: LoadRequest): Triple<Drawable?, Boolean, String?> {
            val requestWidth = maxOf(request.desiredWidth, request.targetWidth)
            val requestHeight = maxOf(request.desiredHeight, request.targetHeight)
            statusRequestedSize.set(requestWidth, requestHeight)
            val drawable = loadImageFile(request.imageFile)

            // Apply contrast, brightness, saturation and warmth
            val contrast = request.contrast ?: 1f
            val brightness = request.brightness ?: 0f
            val saturation = request.saturation ?: 1f
            val warmth = request.warmth ?: 0f
            if (abs(brightness) > 3f || abs(contrast - 1f) > 0.01f || abs(saturation - 1f) > 0.01f || abs(warmth) > 0.01f) {
                drawable?.colorFilter = createColorMatrix(brightness, contrast, saturation, warmth)
            } else {
                drawable?.clearColorFilter()
            }

            if (drawable is AnimatedImageDrawable) {
                drawable.start()
            }

            val isDesired = true
            if (drawable == null) {
                imageCache.remove(request.cacheKey)
                val err = localizedString(R.string.wallpaper_load_failed, request.imageFile.name)
                return Triple(null, isDesired, err)
            } else {
                val scaledBitmapOrDrawable = ScaledBitmapOrDrawable(drawable = drawable)
                scaledBitmapOrDrawable.isDesiredSize = isDesired
                if (request.pinInCache) {
                    imageCache.setPinned(request.cacheKey, scaledBitmapOrDrawable)
                } else {
                    imageCache[request.cacheKey] = scaledBitmapOrDrawable
                }
                return Triple(drawable, isDesired, null)
            }
        }


        /**
         * Update the wallpaper appearance.
         * Reloads all preferences and draws on the canvas
         */
        fun update(
            customBitmapOrDrawable: BitmapOrDrawable? = null,
            isDesiredSize: Boolean = false
        ) {
            imageProvider.get(timeSlot, isLockScreen) {
                wallpaperImage = it
                updateCanvas(customBitmapOrDrawable, isDesiredSize)
            }
        }

        /**
         * Draw on the canvas
         */
        fun updateCanvas(
            customBitmapOrDrawable: BitmapOrDrawable? = null,
            mIsDesiredSize: Boolean = false
        ) {
            if (isDestroyed) {
                return
            }
            if (width <= 0 || height <= 0) {
                val frame = surfaceHolder?.surfaceFrame
                if (frame != null && frame.width() > 0 && frame.height() > 0) {
                    width = frame.width()
                    height = frame.height()
                } else {
                    return
                }
            }
            overlayPaint.color = wallpaperImage?.color ?: 0

            val imageFile = wallpaperImage?.imageFile

            val (desiredWidth, desiredHeight) = desiredDimensions()
            val currentBitmapOrDrawable = BitmapOrDrawable()
            var isDesiredSize = false
            val key: String
            if (imageFile != null) {
                val currentOrientation = resources.configuration.orientation
                key = generateCacheKey(
                    width,
                    height,
                    desiredWidth,
                    desiredHeight,
                    wallpaperImage?.brightness,
                    wallpaperImage?.contrast,
                    wallpaperImage?.blur,
                    wallpaperImage?.saturation,
                    wallpaperImage?.warmth,
                    imageFile.absolutePath,
                    currentOrientation
                )
                if (customBitmapOrDrawable?.isValid() == true) {
                    currentBitmapOrDrawable.set(customBitmapOrDrawable)
                }
                if (currentBitmapOrDrawable.isNull()) {
                    val scaledBitmapOrDrawable = imageCache[key]
                    if (scaledBitmapOrDrawable?.isValid() == true) {
                        currentBitmapOrDrawable.set(scaledBitmapOrDrawable)
                        isDesiredSize = scaledBitmapOrDrawable.isDesiredSize
                    }
                } else {
                    isDesiredSize = mIsDesiredSize
                }

                if (forceReload || !currentBitmapOrDrawable.isValid()) {
                    if (forceReload) {
                        errorLoadingFile = null
                        forceReload = false
                    }
                    if (imageFile.exists() && imageFile.canRead()) {
                        if (!((currentImageFile?.name?.contains("lock") == true).xor("lock" in imageFile.name))) {
                            // Do not recycle unlocked/locked version of an image
                            currentBitmapOrDrawable.recycle()
                        }
                        if (!errorLoadingFile.isNullOrEmpty() && System.currentTimeMillis() - errorLoadingFileTime > 5000L) {
                            // Try to reload image every 5 seconds. This happens after reboot, if the sd card is not accessible yet
                            errorLoadingFile = null
                        }
                        if (errorLoadingFile.isNullOrEmpty()) {
                            loadFile(
                                LoadRequest(
                                    imageFile = imageFile,
                                    targetWidth = width,
                                    targetHeight = height,
                                    desiredWidth = desiredWidth,
                                    desiredHeight = desiredHeight,
                                    orientation = currentOrientation,
                                    brightness = wallpaperImage?.brightness,
                                    contrast = wallpaperImage?.contrast,
                                    blur = wallpaperImage?.blur,
                                    saturation = wallpaperImage?.saturation,
                                    warmth = wallpaperImage?.warmth,
                                    scrollingMode = wallpaperImage?.scrollingMode,
                                    loadAnimated = wallpaperImage?.animated == true,
                                    pinInCache = isLockScreen && preferencesGlobal.keepLockScreenInMemory,
                                    cacheKey = key
                                )
                            )
                        }
                    } else {
                        errorLoadingFile = localizedString(R.string.wallpaper_no_image_file)
                    }
                }
                shouldScroll =
                    shouldScrollingBeEnabled(isDesiredSize, wallpaperImage?.scrollingMode)
                reverseScroll =
                    wallpaperImage?.scrollingMode == ScrollingMode.REVERSE
            } else {
                key = generateSolidColorKey()
                shouldScroll = false
                reverseScroll = false
            }

            // Draw on canvas
            var canvas: Canvas? = null
            var status: WallpaperStatus? = null
            var dimensionsChanged = false
            try {
                if (surfaceHolder?.surface?.isValid == true) {
                    canvas = surfaceHolder?.lockHardwareCanvas()
                }
                if (canvas != null) {
                    statusCanvasSize.set(canvas.width, canvas.height)
                    if (canvas.width > 0 && canvas.height > 0 && (canvas.width != width || canvas.height != height)) {
                        width = canvas.width
                        height = canvas.height
                        waitAnimation = null
                        blendImages = null
                        invalid = true
                        dimensionsChanged = true
                    } else {
                        status = drawOnCanvas(canvas, currentBitmapOrDrawable, imageFile)
                    }
                }
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "lockCanvas():", e)
            } catch (e: IllegalStateException) {
                Log.e(TAG, "lockCanvas():", e)
            } finally {
                if (canvas != null) {
                    try {
                        surfaceHolder?.unlockCanvasAndPost(canvas)
                    } catch (e: IllegalArgumentException) {
                        Log.e(TAG, "unlockCanvasAndPost():", e)
                    } catch (e: IllegalStateException) {
                        Log.e(TAG, "unlockCanvasAndPost():", e)
                    }
                }
            }

            if (dimensionsChanged) {
                mainHandler.removeCallbacks(runnableUpdate)
                mainHandler.post(runnableUpdate)
                return
            }

            if (status is WallpaperStatusLoadedImage || status is WallpaperStatusLoadedSolid) {
                invalid = false
                lastRenderedCacheKey = key
                lastRenderedOverlayColor = overlayPaint.color
            }

            // Calculate the wallpaper colors and notify Android system about new colors
            val colorKey = wallpaperColorsKey(key)
            if (status is WallpaperStatusLoaded
                && status !is WallpaperStatusLoadedBlending
                && wallpaperColorsShouldCalculate(colorKey)
            ) {
                if (colorKey in lastWallpaperColorsMap) {
                    wallpaperColors = lastWallpaperColorsMap[colorKey]
                    lastWallpaperColors = wallpaperColors
                    calculateWallpaperColorsLastKey = colorKey
                    if (isLockScreen || preferencesGlobal.notifyColorsImmediatelyAfterUnlock) {
                        notifyColorsChanged()
                    } else {
                        notifyColorsOnVisibilityChange = true
                    }
                } else {
                    calculateWallpaperColorsHelper =
                        WallpaperColorsHelper(
                            currentBitmapOrDrawable,
                            colorKey,
                            imageFile,
                            wallpaperImage?.customWallpaperColors
                        )
                    mainHandler.removeCallbacks(runnableComputeWallpaperColors)
                    mainHandler.postDelayed(runnableComputeWallpaperColors, 200)
                }
            }
        }

        private fun drawOnCanvas(
            canvas: Canvas,
            bitmapOrDrawable: BitmapOrDrawable,
            imageFile: File?
        ): WallpaperStatus {
            val bm = bitmapOrDrawable.bitmap
            val drawable = bitmapOrDrawable.drawable

            if (imageFile != null && bitmapOrDrawable.isValid()) {
                statusScrolling = shouldScroll
                waitAnimation = null

                if (blendImages != null) {
                    // Blend from lock screen to home screen
                    val oX: Float
                    val oY: Float
                    if (shouldScroll) {
                        oX = offsetX
                        oY = offsetY
                    } else {
                        oX = 0.5f
                        oY = 0.5f
                    }
                    if (blendImages?.draw(
                            canvas,
                            bitmapOrDrawable,
                            overlayPaint.color,
                            oX,
                            oY,
                            reverseScroll,
                            width,
                            height
                        ) != true
                    ) {
                        blendImages = null
                    }
                    mainHandler.removeCallbacks(runnableUpdate)
                    mainHandler.postDelayed(runnableUpdate, 16)
                    return WallpaperStatusLoadedBlending()
                } else if (bm != null) {
                    return drawOnCanvasBitmap(canvas, bm)
                } else if (drawable != null) {
                    return drawOnCanvasDrawable(canvas, drawable)
                }
            } else if (imageFile == null) {
                // Color only
                if (blendImages != null) {
                    // Blend from lock screen to home screen
                    val oX: Float
                    val oY: Float
                    if (shouldScroll) {
                        oX = offsetX
                        oY = offsetY
                    } else {
                        oX = 0.5f
                        oY = 0.5f
                    }
                    if (blendImages?.draw(
                            canvas,
                            null,
                            overlayPaint.color or 0xFF000000.toInt(), // make the color fully opaque
                            oX,
                            oY,
                            reverseScroll,
                            width,
                            height
                        ) != true
                    ) {
                        blendImages = null
                    }
                    mainHandler.removeCallbacks(runnableUpdate)
                    mainHandler.postDelayed(runnableUpdate, 16)
                    return WallpaperStatusLoadedBlending()
                } else {
                    // No animation, just color
                    overlayPaint.color =
                        overlayPaint.color or 0xFF000000.toInt() // make the color fully opaque
                    canvas.drawPaint(overlayPaint)
                    return WallpaperStatusLoadedSolid()
                }
            } else {
                // No image or image is loading -> show animation
                waitAnimation = waitAnimation ?: WaitAnimation(
                    width,
                    height,
                    localizedString(R.string.wallpaper_is_loading)
                )
                waitAnimation?.draw(canvas, errorLoadingFile)
                mainHandler.removeCallbacks(runnableUpdate)
                mainHandler.postDelayed(runnableUpdate, 200)
                return WallpaperStatusLoading()
            }
            return WallpaperStatusLoading()
        }

        private fun drawOnCanvasBitmap(
            canvas: Canvas,
            bitmap: Bitmap
        ): WallpaperStatus {
            if (bitmap.isRecycled) {
                return WallpaperStatusLoading()
            }
            statusImageSize.set(bitmap.width, bitmap.height)
            statusScaledImageSize.set(0, 0)
            blendImages = null
            val cropScale = (wallpaperImage?.cropScale ?: 1f).coerceIn(1f, 3f)
            val cropOffsetX = (wallpaperImage?.cropOffsetX ?: 0f).coerceIn(-1f, 1f)
            val cropOffsetY = (wallpaperImage?.cropOffsetY ?: 0f).coerceIn(-1f, 1f)
            val scaledW = bitmap.width * cropScale
            val scaledH = bitmap.height * cropScale
            val slackX = maxOf(0f, (scaledW - width) * 0.5f)
            val slackY = maxOf(0f, (scaledH - height) * 0.5f)

            // Store current offset, in case of blending two bitmaps we will need the last offset
            if (shouldScroll && !isSecondaryDisplay) {
                blendFromOffsetXPixel = if (reverseScroll) {
                    -(1f - offsetX) * (bitmap.width - width)
                } else {
                    -offsetX * (bitmap.width - width)
                }
                blendFromOffsetYPixel = -offsetY * (bitmap.height - height)
            } else {
                blendFromOffsetXPixel = -0.5f * (bitmap.width - width)
                blendFromOffsetYPixel = -0.5f * (bitmap.height - height)
            }
            if (isPreview) {
                // Preview always set it offsetY=0.0
                blendFromOffsetYPixel = -0.5f * (bitmap.height - height)
            }

            val panX = if (!shouldScroll || isSecondaryDisplay) cropOffsetX * slackX else 0f
            val panY = cropOffsetY * slackY

            val totalZoomScale = (if (hasZoom) 1.0f + 0.05f * zoom else 1.0f) * cropScale
            statusZoom = if (hasZoom) zoom else 0f

            canvas.withSave {
                if (panX != 0f || panY != 0f) {
                    translate(panX, panY)
                }
                if (totalZoomScale != 1.0f) {
                    scale(totalZoomScale, totalZoomScale, 0.5f * width, 0.5f * height)
                }

                // Draw bitmap
                try {
                    drawBitmap(
                        bitmap,
                        blendFromOffsetXPixel,
                        blendFromOffsetYPixel,
                        null
                    )
                } catch (e: RuntimeException) {
                    Log.e(
                        TAG,
                        "canvas.drawBitmap() Bitmap: ${bitmap.width}x${bitmap.height} ${bitmap.byteCount}bytes",
                        e
                    )
                }

                //  and color
                if (overlayPaint.color != 0) {
                    drawPaint(overlayPaint)
                }
            }

            // Turn off zoom if it reached zero
            if (hasZoom && zoom == 0f) {
                hasZoom = false
            }
            return WallpaperStatusLoadedImage()
        }

        private fun drawOnCanvasDrawable(
            canvas: Canvas,
            drawable: Drawable
        ): WallpaperStatus {
            statusImageSize.set(drawable.intrinsicWidth, drawable.intrinsicHeight)
            blendImages = null

            val (scale, imageWidth, imageHeight) = scaleDrawableToCanvas(drawable, width, height)
            statusScaledImageSize.set(imageWidth, imageHeight)

            val cropScale = (wallpaperImage?.cropScale ?: 1f).coerceIn(1f, 3f)
            val cropOffsetX = (wallpaperImage?.cropOffsetX ?: 0f).coerceIn(-1f, 1f)
            val cropOffsetY = (wallpaperImage?.cropOffsetY ?: 0f).coerceIn(-1f, 1f)
            val slackX = maxOf(0f, (imageWidth * cropScale - width) * 0.5f)
            val slackY = maxOf(0f, (imageHeight * cropScale - height) * 0.5f)

            // Store current offset, in case of blending two images we will need the last offset
            if (shouldScroll && !isSecondaryDisplay) {
                blendFromOffsetXPixel = if (reverseScroll) {
                    -(1f - offsetX) * (imageWidth - width)
                } else {
                    -offsetX * (imageWidth - width)
                }
                blendFromOffsetYPixel = -offsetY * (imageHeight - height)
            } else {
                blendFromOffsetXPixel = -0.5f * (imageWidth - width)
                blendFromOffsetYPixel = -0.5f * (imageHeight - height)
            }
            if (isPreview) {
                // Preview always set it offsetY=0.0
                blendFromOffsetYPixel = -0.5f * (imageHeight - height)
            }

            val panX = if (!shouldScroll || isSecondaryDisplay) cropOffsetX * slackX else 0f
            val panY = cropOffsetY * slackY

            canvas.withSave {
                if (panX != 0f || panY != 0f) {
                    translate(panX, panY)
                }

                // Zoom in (e.g. in task view) + crop scale
                val totalZoomScale = (if (hasZoom) 1.0f + 0.05f * zoom else 1.0f) * cropScale
                statusZoom = if (hasZoom) zoom else 0f
                if (totalZoomScale != 1.0f) {
                    scale(totalZoomScale, totalZoomScale, 0.5f * width, 0.5f * height)
                }

                // Apply offset/Scrolling
                translate(blendFromOffsetXPixel, blendFromOffsetYPixel)

                // Enlarge small images
                if (scale != 1f) {
                    scale(scale, scale)
                }

                // Draw animation
                drawable.draw(this)

                //  and color
                if (overlayPaint.color != 0) {
                    drawPaint(overlayPaint)
                }

            }

            // Turn off zoom if it reached zero
            if (hasZoom && zoom == 0f) {
                hasZoom = false
            }
            return WallpaperStatusLoadedImage()
        }
    }

    @Suppress("SameReturnValue")
    private fun generateSolidColorKey(): String {
        return "solidColor"
    }

    private fun generateCacheKey(
        width: Int,
        height: Int,
        desiredWidth: Int,
        desiredHeight: Int,
        brightness: Float?,
        contrast: Float?,
        blur: Float?,
        saturation: Float?,
        warmth: Float?,
        absolutePath: String,
        orientation: Int = resources.configuration.orientation
    ): String {
        // Intentionally omit $desiredWidth because Lawnchair mutates desiredWidth while scrolling
        return "$orientation $width $height desiredWidth $desiredHeight $brightness $contrast $blur $saturation $warmth $absolutePath"
    }
}
